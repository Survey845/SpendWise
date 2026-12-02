package com.expensetracker.service;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

/**
 * Local dev/test OTP logger used when Supabase Auth is not configured.
 */
@Service
public class EmailService {

    private static final Logger log = LoggerFactory.getLogger(EmailService.class);

    public void sendOtp(String toEmail, String otp) {
        log.info("[DEV OTP] Verification code for {} is: {} (valid for 10 minutes)", toEmail, otp);
    }
}
