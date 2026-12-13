package com.njangi.gateway.filter;

import jakarta.servlet.FilterChain;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class AuthRateLimitFilterTest {

    @Test
    @DisplayName("Bloque avec HTTP 429 et Retry-After au-delà du quota OTP par IP")
    void bloqueSpamOtpAvec429() throws Exception {
        AuthRateLimitFilter filter = new AuthRateLimitFilter(true, 2, 10, 300);
        FilterChain chain = mock(FilterChain.class);

        for (int i = 0; i < 2; i++) {
            MockHttpServletRequest req = new MockHttpServletRequest("POST", "/api/v1/auth/otp/demander");
            req.addHeader("X-Forwarded-For", "41.202.219.10, 10.0.0.1");
            MockHttpServletResponse res = new MockHttpServletResponse();
            filter.doFilter(req, res, chain);
            assertEquals(200, res.getStatus());
        }

        MockHttpServletRequest blockedReq = new MockHttpServletRequest("POST", "/api/v1/auth/otp/demander");
        blockedReq.addHeader("X-Forwarded-For", "41.202.219.10");
        MockHttpServletResponse blockedRes = new MockHttpServletResponse();
        filter.doFilter(blockedReq, blockedRes, chain);

        assertEquals(429, blockedRes.getStatus());
        assertNotNull(blockedRes.getHeader("Retry-After"));
        assertTrue(blockedRes.getContentAsString().contains("too-many-requests"));
        verify(chain, times(2)).doFilter(any(), any());
    }

    @Test
    @DisplayName("N'impacte pas une autre adresse IP ni les routes GET non soumises au quota")
    void isoleParIpEtMethode() throws Exception {
        AuthRateLimitFilter filter = new AuthRateLimitFilter(true, 1, 2, 300);
        FilterChain chain = mock(FilterChain.class);

        MockHttpServletRequest ip1 = new MockHttpServletRequest("POST", "/api/v1/auth/otp/demander");
        ip1.setRemoteAddr("197.159.10.1");
        filter.doFilter(ip1, new MockHttpServletResponse(), chain);

        MockHttpServletRequest ip2 = new MockHttpServletRequest("POST", "/api/v1/auth/otp/demander");
        ip2.setRemoteAddr("197.159.10.2");
        MockHttpServletResponse res2 = new MockHttpServletResponse();
        filter.doFilter(ip2, res2, chain);
        assertEquals(200, res2.getStatus());

        MockHttpServletRequest getReq = new MockHttpServletRequest("GET", "/api/v1/auth/social/config");
        getReq.setRemoteAddr("197.159.10.1");
        MockHttpServletResponse getRes = new MockHttpServletResponse();
        filter.doFilter(getReq, getRes, chain);
        assertEquals(200, getRes.getStatus());

        verify(chain, times(3)).doFilter(any(), any());
    }

    @Test
    @DisplayName("Priorise X-Real-IP (Caddy) pour empêcher le contournement par spoofing X-Forwarded-For (F-23e)")
    void prioriseXRealIpContreSpoofingXForwardedFor() throws Exception {
        AuthRateLimitFilter filter = new AuthRateLimitFilter(true, 1, 5, 300);
        FilterChain chain = mock(FilterChain.class);

        MockHttpServletRequest req1 = new MockHttpServletRequest("POST", "/api/v1/auth/otp/demander");
        req1.addHeader("X-Real-IP", "41.202.219.99");
        req1.addHeader("X-Forwarded-For", "1.1.1.1");
        MockHttpServletResponse res1 = new MockHttpServletResponse();
        filter.doFilter(req1, res1, chain);
        assertEquals(200, res1.getStatus());

        // Tentative de contournement avec un X-Forwarded-For forgé différent, mais même X-Real-IP Caddy
        MockHttpServletRequest req2 = new MockHttpServletRequest("POST", "/api/v1/auth/otp/demander");
        req2.addHeader("X-Real-IP", "41.202.219.99");
        req2.addHeader("X-Forwarded-For", "8.8.8.8");
        MockHttpServletResponse res2 = new MockHttpServletResponse();
        filter.doFilter(req2, res2, chain);
        assertEquals(429, res2.getStatus());
    }
}
