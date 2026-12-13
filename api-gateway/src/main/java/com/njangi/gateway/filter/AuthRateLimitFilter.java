package com.njangi.gateway.filter;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Filtre anti-abus (Rate Limiting par fenêtre glissante) sur les routes sensibles d'authentification et d'OTP.
 * Protège les coûts WhatsApp/SMTP et bloque les attaques par force brute sur login et codes OTP.
 */
@Component
@Order(Ordered.HIGHEST_PRECEDENCE + 10)
public class AuthRateLimitFilter extends OncePerRequestFilter {

    private static final Logger log = LoggerFactory.getLogger(AuthRateLimitFilter.class);
    private static final int MAX_TRACKED_KEYS = 10_000;

    private static final Set<String> OTP_SEND_PATHS = Set.of(
            "/api/v1/auth/otp/demander",
            "/api/v1/auth/mot-de-passe/oublie",
            "/api/v1/auth/2fa/demander"
    );

    private static final Set<String> AUTH_ATTEMPT_PATHS = Set.of(
            "/api/v1/auth/login",
            "/api/v1/auth/connexion",
            "/api/v1/auth/inscrire",
            "/api/v1/auth/otp/verifier",
            "/api/v1/auth/mot-de-passe/reinitialiser"
    );

    private final boolean enabled;
    private final int otpMaxRequests;
    private final int authMaxRequests;
    private final long windowMillis;
    private final ConcurrentHashMap<String, Deque<Long>> buckets = new ConcurrentHashMap<>();

    @Autowired
    public AuthRateLimitFilter(
            @Value("${njangi.rate-limit.enabled:true}") boolean enabled,
            @Value("${njangi.rate-limit.otp-max-requests:5}") int otpMaxRequests,
            @Value("${njangi.rate-limit.auth-max-requests:15}") int authMaxRequests,
            @Value("${njangi.rate-limit.window-seconds:300}") long windowSeconds
    ) {
        this.enabled = enabled;
        this.otpMaxRequests = Math.max(1, otpMaxRequests);
        this.authMaxRequests = Math.max(1, authMaxRequests);
        this.windowMillis = Math.max(10L, windowSeconds) * 1000L;
    }

    @Override
    protected void doFilterInternal(
            HttpServletRequest request,
            HttpServletResponse response,
            FilterChain filterChain
    ) throws ServletException, IOException {
        if (!enabled || !"POST".equalsIgnoreCase(request.getMethod())) {
            filterChain.doFilter(request, response);
            return;
        }

        String path = normaliserChemin(request.getRequestURI());
        BucketRule rule = resolveRule(path);
        if (rule == null) {
            filterChain.doFilter(request, response);
            return;
        }

        String clientIp = extraireIpClient(request);
        String key = rule.bucketName() + ":" + clientIp;
        long now = System.currentTimeMillis();

        if (buckets.size() > MAX_TRACKED_KEYS) {
            nettoyerAnciensBuckets(now);
        }

        long retryAfterSeconds = verifierEtEnregistrer(key, rule.maxRequests(), now);
        if (retryAfterSeconds > 0) {
            log.warn("[RATE-LIMIT] Requête bloquée (429) : bucket={}, ip={}, path={}, retryAfter={}s",
                    rule.bucketName(), clientIp, path, retryAfterSeconds);
            ecrireReponse429(response, retryAfterSeconds);
            return;
        }

        filterChain.doFilter(request, response);
    }

    private BucketRule resolveRule(String path) {
        if (OTP_SEND_PATHS.contains(path)) {
            return new BucketRule("OTP_SEND", otpMaxRequests);
        }
        if (AUTH_ATTEMPT_PATHS.contains(path)) {
            return new BucketRule("AUTH_ATTEMPT", authMaxRequests);
        }
        return null;
    }

    private long verifierEtEnregistrer(String key, int maxRequests, long now) {
        Deque<Long> timestamps = buckets.computeIfAbsent(key, k -> new ArrayDeque<>());
        synchronized (timestamps) {
            long cutoff = now - windowMillis;
            while (!timestamps.isEmpty() && timestamps.peekFirst() <= cutoff) {
                timestamps.pollFirst();
            }
            if (timestamps.size() >= maxRequests) {
                Long oldest = timestamps.peekFirst();
                long waitMs = oldest != null ? Math.max(1000L, (oldest + windowMillis) - now) : windowMillis;
                return (waitMs + 999L) / 1000L;
            }
            timestamps.addLast(now);
            return 0L;
        }
    }

    private void nettoyerAnciensBuckets(long now) {
        long cutoff = now - windowMillis;
        buckets.entrySet().removeIf(entry -> {
            Deque<Long> deque = entry.getValue();
            synchronized (deque) {
                while (!deque.isEmpty() && deque.peekFirst() <= cutoff) {
                    deque.pollFirst();
                }
                return deque.isEmpty();
            }
        });
    }

    static String extraireIpClient(HttpServletRequest request) {
        // Priorité à X-Real-IP injecté par Caddy ({remote_host}) afin d'empêcher tout spoofing via X-Forwarded-For (F-23e)
        String realIp = request.getHeader("X-Real-IP");
        if (realIp != null && !realIp.isBlank()) {
            return realIp.trim();
        }
        String forwarded = request.getHeader("X-Forwarded-For");
        if (forwarded != null && !forwarded.isBlank()) {
            String first = forwarded.split(",", 2)[0].trim();
            if (!first.isBlank()) {
                return first;
            }
        }
        String remote = request.getRemoteAddr();
        return remote != null && !remote.isBlank() ? remote : "unknown";
    }

    private static String normaliserChemin(String uri) {
        if (uri == null || uri.isBlank()) {
            return "";
        }
        return uri.endsWith("/") && uri.length() > 1 ? uri.substring(0, uri.length() - 1) : uri;
    }

    private void ecrireReponse429(HttpServletResponse response, long retryAfterSeconds) throws IOException {
        response.setStatus(HttpStatus.TOO_MANY_REQUESTS.value());
        response.setHeader("Retry-After", String.valueOf(retryAfterSeconds));
        response.setCharacterEncoding(StandardCharsets.UTF_8.name());
        response.setContentType("application/problem+json;charset=UTF-8");
        String detail = "Trop de tentatives. Veuillez patienter " + retryAfterSeconds + " secondes avant de réessayer.";
        String json = "{\"type\":\"https://api.njangi.cm/errors/too-many-requests\","
                + "\"title\":\"Trop de requêtes\","
                + "\"status\":429,"
                + "\"detail\":\"" + detail + "\","
                + "\"retryAfterSeconds\":" + retryAfterSeconds + ","
                + "\"timestamp\":\"" + Instant.now() + "\"}";
        response.getOutputStream().write(json.getBytes(StandardCharsets.UTF_8));
    }

    private record BucketRule(String bucketName, int maxRequests) {
    }
}
