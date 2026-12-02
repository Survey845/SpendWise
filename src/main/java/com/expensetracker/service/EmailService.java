package com.expensetracker.service;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.stereotype.Service;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;

@Service
public class EmailService {

    private static final Logger log = LoggerFactory.getLogger(EmailService.class);
    private static final URI BREVO_ENDPOINT = URI.create("https://api.brevo.com/v3/smtp/email");
    private static final URI RESEND_ENDPOINT = URI.create("https://api.resend.com/emails");

    private final ObjectProvider<JavaMailSender> mailSenderProvider;
    private final String mailHost;
    private final String mailPassword;
    private final String brevoApiKey;
    private final String resendApiKey;
    private final String fromAddress;
    private final HttpClient httpClient = HttpClient.newBuilder()
            .connectTimeout(Duration.ofSeconds(10))
            .build();

    public EmailService(ObjectProvider<JavaMailSender> mailSenderProvider,
                        @Value("${spring.mail.host:}") String mailHost,
                        @Value("${spring.mail.password:}") String mailPassword,
                        @Value("${app.brevo.api-key:}") String brevoApiKey,
                        @Value("${app.resend.api-key:}") String resendApiKey,
                        @Value("${app.mail.from:no-reply@spendwise.app}") String fromAddress) {
        this.mailSenderProvider = mailSenderProvider;
        this.mailHost = mailHost;
        this.mailPassword = mailPassword;
        this.brevoApiKey = brevoApiKey;
        this.resendApiKey = resendApiKey;
        this.fromAddress = fromAddress;
    }

    /**
     * Sends the 6-digit OTP via Brevo HTTPS API, Resend HTTPS API, SMTP, or local dev console log.
     */
    public void sendOtp(String toEmail, String otp) {
        String effectiveBrevoKey = resolveKey(brevoApiKey, "xkeysib-");
        if (effectiveBrevoKey != null) {
            sendViaBrevoApi(effectiveBrevoKey, toEmail, otp);
            return;
        }

        String effectiveResendKey = resolveKey(resendApiKey, "re_");
        if (effectiveResendKey != null) {
            sendViaResendApi(effectiveResendKey, toEmail, otp);
            return;
        }

        JavaMailSender sender = mailSenderProvider.getIfAvailable();
        if (mailHost != null && !mailHost.isBlank() && sender != null) {
            try {
                SimpleMailMessage msg = new SimpleMailMessage();
                msg.setFrom(fromAddress);
                msg.setTo(toEmail);
                msg.setSubject("Your Spendwise verification code: " + otp);
                msg.setText("Your Spendwise verification code is: " + otp + "\n\nIt expires in 10 minutes.");
                sender.send(msg);
                log.info("Sent OTP email via SMTP to {}", toEmail);
            } catch (Exception e) {
                log.error("SMTP send failed for {}: {}", toEmail, e.getMessage());
                throw new IllegalArgumentException("Could not send verification email: " + e.getMessage());
            }
        } else {
            log.info("[DEV OTP] Verification code for {} is: {} (valid for 10 minutes)", toEmail, otp);
        }
    }

    private String resolveKey(String explicitKey, String passwordPrefix) {
        if (explicitKey != null && !explicitKey.isBlank()) {
            return explicitKey.trim();
        }
        if (mailPassword != null && mailPassword.trim().startsWith(passwordPrefix)) {
            return mailPassword.trim();
        }
        return null;
    }

    private void sendViaBrevoApi(String apiKey, String toEmail, String otp) {
        String senderEmail = extractEmail(fromAddress);
        String payload = """
                {"sender":{"name":"Spendwise","email":"%s"},"to":[{"email":"%s"}],"subject":"Your Spendwise verification code: %s","textContent":"Your Spendwise verification code is: %s\\n\\nIt expires in 10 minutes."}
                """.formatted(escapeJson(senderEmail), escapeJson(toEmail), otp, otp);

        HttpRequest request = HttpRequest.newBuilder(BREVO_ENDPOINT)
                .timeout(Duration.ofSeconds(10))
                .header("api-key", apiKey)
                .header("Content-Type", "application/json")
                .header("Accept", "application/json")
                .POST(HttpRequest.BodyPublishers.ofString(payload))
                .build();

        sendHttpEmail("Brevo", request, toEmail);
    }

    private void sendViaResendApi(String apiKey, String toEmail, String otp) {
        String payload = """
                {"from":"%s","to":["%s"],"subject":"Your Spendwise verification code: %s","text":"Your Spendwise verification code is: %s\\n\\nIt expires in 10 minutes."}
                """.formatted(escapeJson(fromAddress), escapeJson(toEmail), otp, otp);

        HttpRequest request = HttpRequest.newBuilder(RESEND_ENDPOINT)
                .timeout(Duration.ofSeconds(10))
                .header("Authorization", "Bearer " + apiKey)
                .header("Content-Type", "application/json")
                .POST(HttpRequest.BodyPublishers.ofString(payload))
                .build();

        sendHttpEmail("Resend", request, toEmail);
    }

    private void sendHttpEmail(String provider, HttpRequest request, String toEmail) {
        try {
            HttpResponse<String> response = httpClient.send(request, HttpResponse.BodyHandlers.ofString());
            if (response.statusCode() >= 200 && response.statusCode() < 300) {
                log.info("Sent OTP email via {} API to {}", provider, toEmail);
                return;
            }
            log.error("{} API error ({}): {}", provider, response.statusCode(), response.body());
            throw new IllegalArgumentException(provider + " email error (" + response.statusCode() + "): " + response.body());
        } catch (IllegalArgumentException e) {
            throw e;
        } catch (Exception e) {
            log.error("{} API request failed for {}: {}", provider, toEmail, e.getMessage());
            throw new IllegalArgumentException("Could not reach " + provider + " email service: " + e.getMessage());
        }
    }

    private String extractEmail(String raw) {
        int lt = raw.indexOf('<');
        int gt = raw.indexOf('>');
        if (lt >= 0 && gt > lt) {
            return raw.substring(lt + 1, gt).trim();
        }
        return raw.trim();
    }

    private String escapeJson(String s) {
        return s.replace("\\", "\\\\").replace("\"", "\\\"");
    }
}
