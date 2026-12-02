package com.expensetracker;

import com.expensetracker.service.EmailService;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.assertj.MockMvcTester;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.atLeastOnce;
import static org.mockito.Mockito.verify;

/** End-to-end tests for auth, email OTP verification, per-user isolation, and expense endpoints. */
@SpringBootTest
@AutoConfigureMockMvc
class ExpenseTrackerApplicationTests {

    @Autowired
    private MockMvcTester mvc;

    @MockitoBean
    private EmailService emailService;

    @Test
    void categoriesEndpointIsPublicAndReturnsAllCategories() {
        assertThat(mvc.get().uri("/api/categories"))
                .hasStatusOk()
                .bodyJson().extractingPath("$.length()").isEqualTo(7);
    }

    @Test
    void unauthenticatedDashboardReturns401() {
        assertThat(mvc.get().uri("/api/dashboard"))
                .hasStatus(401);
    }

    @Test
    void registerVerifyOtpAndIsolateUserData() {
        MockHttpSession aliceSession = registerAndVerify("alice@example.com", "secret123");
        MockHttpSession bobSession = registerAndVerify("bob@example.com", "secret456");

        String expenseBody = """
                {"description":"Test item","amount":"42.50","category":"OTHER","spentOn":"2026-01-15"}
                """;
        assertThat(mvc.post().uri("/api/expenses")
                .session(aliceSession)
                .contentType(MediaType.APPLICATION_JSON)
                .content(expenseBody))
                .hasStatusOk()
                .bodyJson().extractingPath("$.spentOn").isEqualTo("2026-01-15");

        assertThat(mvc.get().uri("/api/expenses").session(aliceSession))
                .hasStatusOk()
                .bodyJson().extractingPath("$.length()").isEqualTo(1);

        assertThat(mvc.get().uri("/api/expenses").session(bobSession))
                .hasStatusOk()
                .bodyJson().extractingPath("$.length()").isEqualTo(0);
    }

    private MockHttpSession registerAndVerify(String email, String password) {
        String registerBody = """
                {"email":"%s","password":"%s"}
                """.formatted(email, password);
        assertThat(mvc.post().uri("/api/auth/register")
                .contentType(MediaType.APPLICATION_JSON)
                .content(registerBody))
                .hasStatusOk();

        ArgumentCaptor<String> otpCaptor = ArgumentCaptor.forClass(String.class);
        verify(emailService, atLeastOnce()).sendOtp(eq(email), otpCaptor.capture());
        String otp = otpCaptor.getValue();

        String verifyBody = """
                {"email":"%s","otp":"%s"}
                """.formatted(email, otp);
        var result = mvc.post().uri("/api/auth/verify-otp")
                .contentType(MediaType.APPLICATION_JSON)
                .content(verifyBody)
                .exchange();
        assertThat(result).hasStatusOk();
        MockHttpSession session = (MockHttpSession) result.getRequest().getSession(false);
        assertThat(session).isNotNull();
        return session;
    }
}
