package com.expensetracker.web;

import com.expensetracker.model.User;
import com.expensetracker.service.AuthService;
import com.expensetracker.service.SupabaseAuthClient;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.servlet.http.HttpSession;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContext;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.web.context.SecurityContextRepository;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/auth")
public class AuthController {

    private final AuthService authService;
    private final SecurityContextRepository securityContextRepository;
    private final SupabaseAuthClient supabaseAuth;

    public AuthController(AuthService authService, SecurityContextRepository securityContextRepository,
                          SupabaseAuthClient supabaseAuth) {
        this.authService = authService;
        this.securityContextRepository = securityContextRepository;
        this.supabaseAuth = supabaseAuth;
    }

    public record AuthRequest(String email, String password) { }
    public record VerifyOtpRequest(String email, String otp) { }
    public record ResendOtpRequest(String email) { }

    @PostMapping("/register")
    public Map<String, Object> register(@RequestBody AuthRequest req) {
        String email = authService.register(req.email(), req.password());
        String verificationType = supabaseAuth.isEnabled() ? "link" : "otp";
        String msg = supabaseAuth.isEnabled()
                ? "Confirmation link sent to " + email
                : "Verification code sent to " + email;
        return Map.of("email", email, "verificationType", verificationType, "message", msg);
    }

    @PostMapping("/verify-otp")
    public Map<String, Object> verifyOtp(@RequestBody VerifyOtpRequest req,
                                         HttpServletRequest request, HttpServletResponse response) {
        User user = authService.verifyOtp(req.email(), req.otp());
        establishSession(user, request, response);
        return Map.of("authenticated", true, "email", user.getEmail());
    }

    @PostMapping("/resend-otp")
    public Map<String, Object> resendOtp(@RequestBody ResendOtpRequest req) {
        String email = authService.resendOtp(req.email());
        return Map.of("email", email, "message", "A new verification code was sent to " + email);
    }

    @PostMapping("/login")
    public Map<String, Object> login(@RequestBody AuthRequest req,
                                     HttpServletRequest request, HttpServletResponse response) {
        User user = authService.authenticate(req.email(), req.password());
        establishSession(user, request, response);
        return Map.of("authenticated", true, "email", user.getEmail());
    }

    @PostMapping("/logout")
    public Map<String, Object> logout(HttpServletRequest request) {
        SecurityContextHolder.clearContext();
        HttpSession session = request.getSession(false);
        if (session != null) {
            session.invalidate();
        }
        return Map.of("authenticated", false);
    }

    @GetMapping("/me")
    public ResponseEntity<Map<String, Object>> me(Authentication auth) {
        if (auth == null || !auth.isAuthenticated()) {
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED).body(Map.of("authenticated", false));
        }
        return ResponseEntity.ok(Map.of("authenticated", true, "email", auth.getName()));
    }

    @ExceptionHandler(IllegalArgumentException.class)
    public ResponseEntity<Map<String, String>> handleBadRequest(IllegalArgumentException e) {
        return ResponseEntity.badRequest().body(Map.of("error", e.getMessage()));
    }

    @ExceptionHandler(IllegalStateException.class)
    public ResponseEntity<Map<String, Object>> handleUnverified(IllegalStateException e) {
        String verificationType = supabaseAuth.isEnabled() ? "link" : "otp";
        return ResponseEntity.status(HttpStatus.FORBIDDEN)
                .body(Map.of("error", e.getMessage(), "needsVerification", true, "verificationType", verificationType));
    }

    private void establishSession(User user, HttpServletRequest request, HttpServletResponse response) {
        var authToken = new UsernamePasswordAuthenticationToken(
                user.getEmail(), null, List.of(new SimpleGrantedAuthority("ROLE_USER")));
        SecurityContext context = SecurityContextHolder.createEmptyContext();
        context.setAuthentication(authToken);
        SecurityContextHolder.setContext(context);
        securityContextRepository.saveContext(context, request, response);
    }
}

