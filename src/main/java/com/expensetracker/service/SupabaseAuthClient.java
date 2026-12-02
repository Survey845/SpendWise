package com.expensetracker.service;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.Map;

/**
 * Delegates signup, email OTP verification, resend, and password sign-in to Supabase Auth
 * when SUPABASE_URL and SUPABASE_ANON_KEY are configured.
 */
@Service
public class SupabaseAuthClient {

    private static final Logger log = LoggerFactory.getLogger(SupabaseAuthClient.class);

    private final String baseUrl;
    private final String anonKey;
    private final ObjectMapper mapper;
    private final HttpClient httpClient = HttpClient.newBuilder()
            .connectTimeout(Duration.ofSeconds(10))
            .build();

    public SupabaseAuthClient(@Value("${app.supabase.url:}") String supabaseUrl,
                              @Value("${app.supabase.anon-key:}") String anonKey,
                              ObjectMapper mapper) {
        this.baseUrl = supabaseUrl == null ? "" : supabaseUrl.trim().replaceAll("/+$", "");
        this.anonKey = anonKey == null ? "" : anonKey.trim();
        this.mapper = mapper;
    }

    public boolean isEnabled() {
        return !baseUrl.isEmpty() && !anonKey.isEmpty();
    }

    public void signUp(String email, String password) {
        JsonNode res = post("/auth/v1/signup", Map.of("email", email, "password", password));
        JsonNode identities = res.has("user") ? res.path("user").path("identities") : res.path("identities");
        if (identities.isArray() && identities.isEmpty()) {
            throw new IllegalArgumentException("An account with this email already exists");
        }
    }

    public void verifySignupOtp(String email, String otp) {
        post("/auth/v1/verify", Map.of("type", "signup", "email", email, "token", otp));
    }

    public void resendSignupOtp(String email) {
        post("/auth/v1/resend", Map.of("type", "signup", "email", email));
    }

    public void signInWithPassword(String email, String password) {
        post("/auth/v1/token?grant_type=password", Map.of("email", email, "password", password));
    }

    private JsonNode post(String path, Map<String, String> body) {
        try {
            String json = mapper.writeValueAsString(body);
            HttpRequest request = HttpRequest.newBuilder(URI.create(baseUrl + path))
                    .timeout(Duration.ofSeconds(10))
                    .header("apikey", anonKey)
                    .header("Authorization", "Bearer " + anonKey)
                    .header("Content-Type", "application/json")
                    .POST(HttpRequest.BodyPublishers.ofString(json))
                    .build();

            HttpResponse<String> response = httpClient.send(request, HttpResponse.BodyHandlers.ofString());
            JsonNode node = response.body() == null || response.body().isBlank()
                    ? mapper.createObjectNode()
                    : mapper.readTree(response.body());

            if (response.statusCode() >= 200 && response.statusCode() < 300) {
                return node;
            }

            String errorCode = node.path("error_code").asText("");
            String msg = firstNonBlank(
                    node.path("msg").asText(""),
                    node.path("error_description").asText(""),
                    node.path("message").asText(""),
                    node.path("error").asText(""),
                    "Authentication request failed (" + response.statusCode() + ")"
            );

            if ("email_not_confirmed".equals(errorCode) || msg.toLowerCase().contains("email not confirmed")) {
                throw new IllegalStateException("Please verify your email with the OTP code first");
            }
            throw new IllegalArgumentException(msg);
        } catch (IllegalArgumentException | IllegalStateException e) {
            throw e;
        } catch (Exception e) {
            log.error("Supabase Auth request to {} failed: {}", path, e.getMessage());
            throw new IllegalArgumentException("Could not reach Supabase Auth: " + e.getMessage());
        }
    }

    private String firstNonBlank(String... values) {
        for (String v : values) {
            if (v != null && !v.isBlank()) return v;
        }
        return "";
    }
}

