package com.expensetracker.service;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.stereotype.Service;

@Service
public class EmailService {

    private static final Logger log = LoggerFactory.getLogger(EmailService.class);

    private final ObjectProvider<JavaMailSender> mailSenderProvider;
    private final String mailHost;
    private final String fromAddress;

    public EmailService(ObjectProvider<JavaMailSender> mailSenderProvider,
                        @Value("${spring.mail.host:}") String mailHost,
                        @Value("${app.mail.from:no-reply@spendwise.app}") String fromAddress) {
        this.mailSenderProvider = mailSenderProvider;
        this.mailHost = mailHost;
        this.fromAddress = fromAddress;
    }

    /** Sends the 6-digit OTP via SMTP when configured, or logs it in local dev mode. */
    public void sendOtp(String toEmail, String otp) {
        JavaMailSender sender = mailSenderProvider.getIfAvailable();
        if (mailHost != null && !mailHost.isBlank() && sender != null) {
            SimpleMailMessage msg = new SimpleMailMessage();
            msg.setFrom(fromAddress);
            msg.setTo(toEmail);
            msg.setSubject("Your Spendwise verification code: " + otp);
            msg.setText("Your Spendwise verification code is: " + otp + "\n\nIt expires in 10 minutes.");
            sender.send(msg);
            log.info("Sent OTP email to {}", toEmail);
        } else {
            log.info("[DEV OTP] Verification code for {} is: {} (valid for 10 minutes)", toEmail, otp);
        }
    }
}

