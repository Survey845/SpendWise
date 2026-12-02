package com.expensetracker.service;

import com.expensetracker.model.EmailOtp;
import com.expensetracker.model.User;
import com.expensetracker.repository.EmailOtpRepository;
import com.expensetracker.repository.UserRepository;
import org.springframework.security.core.Authentication;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.security.SecureRandom;
import java.time.LocalDateTime;
import java.util.Locale;
import java.util.regex.Pattern;

@Service
public class AuthService {

    private static final Pattern EMAIL_PATTERN = Pattern.compile("^[^@\\s]+@[^@\\s]+\\.[^@\\s]+$");
    private static final int OTP_TTL_MINUTES = 10;
    private static final int MAX_OTP_ATTEMPTS = 5;

    private final UserRepository userRepo;
    private final EmailOtpRepository otpRepo;
    private final PasswordEncoder passwordEncoder;
    private final EmailService emailService;
    private final SupabaseAuthClient supabaseAuth;
    private final SecureRandom random = new SecureRandom();

    public AuthService(UserRepository userRepo, EmailOtpRepository otpRepo,
                       PasswordEncoder passwordEncoder, EmailService emailService,
                       SupabaseAuthClient supabaseAuth) {
        this.userRepo = userRepo;
        this.otpRepo = otpRepo;
        this.passwordEncoder = passwordEncoder;
        this.emailService = emailService;
        this.supabaseAuth = supabaseAuth;
    }

    @Transactional
    public String register(String rawEmail, String rawPassword) {
        String email = normalizeEmail(rawEmail);
        if (rawPassword == null || rawPassword.length() < 6) {
            throw new IllegalArgumentException("Password must be at least 6 characters");
        }

        if (supabaseAuth.isEnabled()) {
            supabaseAuth.signUp(email, rawPassword);
            ensureLocalUser(email, rawPassword, false);
            return email;
        }

        User user = userRepo.findByEmailIgnoreCase(email).orElse(null);
        if (user != null && user.isVerified()) {
            throw new IllegalArgumentException("An account with this email already exists");
        }

        String hash = passwordEncoder.encode(rawPassword);
        if (user == null) {
            user = new User(email, hash);
        } else {
            user.setPasswordHash(hash);
        }
        userRepo.save(user);

        issueOtp(email);
        return email;
    }

    @Transactional
    public User verifyOtp(String rawEmail, String rawOtp) {
        String email = normalizeEmail(rawEmail);
        if (rawOtp == null || rawOtp.isBlank()) {
            throw new IllegalArgumentException("Verification code is required");
        }

        if (supabaseAuth.isEnabled()) {
            supabaseAuth.verifySignupOtp(email, rawOtp.trim());
            return ensureLocalUser(email, "", true);
        }

        User user = userRepo.findByEmailIgnoreCase(email)
                .orElseThrow(() -> new IllegalArgumentException("Account not found"));
        EmailOtp record = otpRepo.findByEmailIgnoreCase(email)
                .orElseThrow(() -> new IllegalArgumentException("No active verification code. Please request a new one."));

        if (LocalDateTime.now().isAfter(record.getExpiresAt())) {
            otpRepo.delete(record);
            throw new IllegalArgumentException("Verification code expired. Please request a new one.");
        }
        if (record.getAttempts() >= MAX_OTP_ATTEMPTS) {
            otpRepo.delete(record);
            throw new IllegalArgumentException("Too many failed attempts. Please request a new code.");
        }

        if (!passwordEncoder.matches(rawOtp.trim(), record.getOtpHash())) {
            record.setAttempts(record.getAttempts() + 1);
            otpRepo.save(record);
            throw new IllegalArgumentException("Invalid verification code");
        }

        user.setVerified(true);
        userRepo.save(user);
        otpRepo.delete(record);
        return user;
    }

    @Transactional
    public String resendOtp(String rawEmail) {
        String email = normalizeEmail(rawEmail);
        if (supabaseAuth.isEnabled()) {
            supabaseAuth.resendSignupOtp(email);
            return email;
        }

        User user = userRepo.findByEmailIgnoreCase(email)
                .orElseThrow(() -> new IllegalArgumentException("Account not found"));
        if (user.isVerified()) {
            throw new IllegalArgumentException("Email is already verified. Please sign in.");
        }
        issueOtp(email);
        return email;
    }

    @Transactional
    public User authenticate(String rawEmail, String rawPassword) {
        String email = normalizeEmail(rawEmail);
        if (rawPassword == null || rawPassword.isEmpty()) {
            throw new IllegalArgumentException("Password is required");
        }

        if (supabaseAuth.isEnabled()) {
            supabaseAuth.signInWithPassword(email, rawPassword);
            return ensureLocalUser(email, rawPassword, true);
        }

        User user = userRepo.findByEmailIgnoreCase(email)
                .orElseThrow(() -> new IllegalArgumentException("Invalid email or password"));
        if (!passwordEncoder.matches(rawPassword, user.getPasswordHash())) {
            throw new IllegalArgumentException("Invalid email or password");
        }
        if (!user.isVerified()) {
            throw new IllegalStateException("Please verify your email with the OTP code first");
        }
        return user;
    }

    public User requireCurrentUser(Authentication auth) {
        if (auth == null || !auth.isAuthenticated()) {
            throw new IllegalArgumentException("Authentication required");
        }
        return userRepo.findByEmailIgnoreCase(auth.getName())
                .orElseThrow(() -> new IllegalArgumentException("User not found"));
    }

    private User ensureLocalUser(String email, String rawPassword, boolean verified) {
        User user = userRepo.findByEmailIgnoreCase(email).orElse(null);
        if (user == null) {
            user = new User(email, passwordEncoder.encode(rawPassword == null ? "" : rawPassword));
        }
        if (verified && !user.isVerified()) {
            user.setVerified(true);
        }
        return userRepo.save(user);
    }

    private void issueOtp(String email) {
        String code = String.format("%06d", random.nextInt(1_000_000));
        String otpHash = passwordEncoder.encode(code);
        LocalDateTime expiresAt = LocalDateTime.now().plusMinutes(OTP_TTL_MINUTES);

        EmailOtp record = otpRepo.findByEmailIgnoreCase(email)
                .orElseGet(() -> new EmailOtp(email, otpHash, expiresAt));
        record.setOtpHash(otpHash);
        record.setExpiresAt(expiresAt);
        record.setAttempts(0);
        otpRepo.save(record);

        emailService.sendOtp(email, code);
    }

    private String normalizeEmail(String raw) {
        if (raw == null || raw.isBlank()) {
            throw new IllegalArgumentException("Email is required");
        }
        String email = raw.trim().toLowerCase(Locale.ROOT);
        if (!EMAIL_PATTERN.matcher(email).matches()) {
            throw new IllegalArgumentException("Enter a valid email address");
        }
        return email;
    }
}
