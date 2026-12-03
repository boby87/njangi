package com.njangi.finances.security;

import com.njangi.finances.exception.BusinessException;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;

import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.*;
import static org.springframework.test.web.client.response.MockRestResponseCreators.*;

class FinancesTwoFactorServiceTest {

    @Test
    @DisplayName("Bloque le décaissement si codeOtp2fa est absent quand la 2FA est activée")
    void testBloqueSiCodeAbsent() {
        RestClient.Builder builder = RestClient.builder();
        MockRestServiceServer.bindTo(builder).build();
        FinancesTwoFactorService service = new FinancesTwoFactorService(builder.build(), true, "http://ms-identite");

        assertThrows(BusinessException.class,
                () -> service.verifierOtpDecaissement(UUID.randomUUID(), "Bearer tok", ""));
    }

    @Test
    @DisplayName("Autorise le décaissement si ms-identite confirme le code OTP 2FA")
    void testAutoriseSiCodeValide() {
        RestClient.Builder builder = RestClient.builder();
        MockRestServiceServer server = MockRestServiceServer.bindTo(builder).build();
        FinancesTwoFactorService service = new FinancesTwoFactorService(builder.build(), true, "http://ms-identite");

        server.expect(requestTo("http://ms-identite/api/v1/auth/2fa/verifier"))
                .andExpect(header("Authorization", "Bearer jwt-test"))
                .andRespond(withSuccess("{\"success\":true,\"data\":true}", MediaType.APPLICATION_JSON));

        assertDoesNotThrow(() -> service.verifierOtpDecaissement(UUID.randomUUID(), "Bearer jwt-test", "482910"));
        server.verify();
    }

    @Test
    @DisplayName("Rejette le décaissement si ms-identite répond HTTP 400 (code incorrect)")
    void testRejetteSiCodeIncorrect() {
        RestClient.Builder builder = RestClient.builder();
        MockRestServiceServer server = MockRestServiceServer.bindTo(builder).build();
        FinancesTwoFactorService service = new FinancesTwoFactorService(builder.build(), true, "http://ms-identite");

        server.expect(requestTo("http://ms-identite/api/v1/auth/2fa/verifier"))
                .andRespond(withBadRequest().body("{\"detail\":\"Code OTP incorrect\"}"));

        assertThrows(BusinessException.class,
                () -> service.verifierOtpDecaissement(UUID.randomUUID(), "Bearer jwt-test", "000000"));
        server.verify();
    }
}
