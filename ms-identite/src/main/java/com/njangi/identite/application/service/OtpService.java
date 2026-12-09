package com.njangi.identite.application.service;

import com.njangi.identite.domain.exception.TooManyRequestsException;
import com.njangi.identite.domain.model.TokenOtp;
import com.njangi.identite.domain.port.out.IdentiteEventPublisherPort;
import com.njangi.identite.domain.port.out.TokenOtpRepositoryPort;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.security.SecureRandom;
import java.time.LocalDateTime;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.Locale;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicInteger;

@Service
public class OtpService {

    private static final Logger log = LoggerFactory.getLogger(OtpService.class);
    private static final int MAX_TRACKED_KEYS = 10_000;

    private final SecureRandom secureRandom = new SecureRandom();
    private final TokenOtpRepositoryPort tokenOtpRepository;
    private final IdentiteEventPublisherPort eventPublisher;
    private final int expirationMinutes;
    private final boolean allowDevCode;
    private final long minResendMillis;
    private final int maxRequestsPerWindow;
    private final long requestWindowMillis;
    private final int maxVerifyAttempts;

    private final ConcurrentHashMap<String, Deque<Long>> demandesParIdentifiant = new ConcurrentHashMap<>();
    private final ConcurrentHashMap<String, AtomicInteger> echecsVerificationParOtp = new ConcurrentHashMap<>();

    @Autowired
    public OtpService(
            TokenOtpRepositoryPort tokenOtpRepository,
            IdentiteEventPublisherPort eventPublisher,
            @Value("${njangi.otp.expiration-minutes:5}") int expirationMinutes,
            @Value("${njangi.otp.allow-dev-code:false}") boolean allowDevCode,
            @Value("${njangi.otp.min-resend-seconds:30}") long minResendSeconds,
            @Value("${njangi.otp.max-requests-per-window:4}") int maxRequestsPerWindow,
            @Value("${njangi.otp.window-minutes:10}") long windowMinutes,
            @Value("${njangi.otp.max-verify-attempts:5}") int maxVerifyAttempts
    ) {
        this.tokenOtpRepository = tokenOtpRepository;
        this.eventPublisher = eventPublisher;
        this.expirationMinutes = expirationMinutes;
        this.allowDevCode = allowDevCode;
        this.minResendMillis = Math.max(0L, minResendSeconds) * 1000L;
        this.maxRequestsPerWindow = Math.max(1, maxRequestsPerWindow);
        this.requestWindowMillis = Math.max(1L, windowMinutes) * 60_000L;
        this.maxVerifyAttempts = Math.max(1, maxVerifyAttempts);
    }

    public OtpService(
            TokenOtpRepositoryPort tokenOtpRepository,
            IdentiteEventPublisherPort eventPublisher,
            int expirationMinutes,
            boolean allowDevCode
    ) {
        this(tokenOtpRepository, eventPublisher, expirationMinutes, allowDevCode, 30L, 4, 10L, 5);
    }

    @Transactional
    public String genererEtEnvoyer(String identifiant) {
        return genererEtEnvoyer(identifiant, "CONNEXION");
    }

    @Transactional
    public String genererEtEnvoyer(String identifiant, String motif) {
        String cleanId = identifiant.trim();
        verifierQuotaDemandeOtp(cleanId);

        String code = String.format("%06d", secureRandom.nextInt(1_000_000));
        LocalDateTime expireLe = LocalDateTime.now().plusMinutes(expirationMinutes);

        TokenOtp tokenOtp = new TokenOtp(cleanId, code, expireLe);
        tokenOtpRepository.sauvegarder(tokenOtp);

        log.info("Code OTP ({}) généré pour {} (valide jusqu'à {})", motif, cleanId, expireLe);

        eventPublisher.publishOtpDemande(cleanId, code, motif);

        return code;
    }

    @Transactional(noRollbackFor = TooManyRequestsException.class)
    public boolean verifierOtp(String identifiant, String code) {
        String cleanId = identifiant.trim();
        String cleanCode = code.trim();

        // Code de test activable uniquement en environnement de développement
        if (allowDevCode && "123456".equals(cleanCode)) {
            log.warn("Code OTP de développement (123456) utilisé pour {} (njangi.otp.allow-dev-code=true)", cleanId);
            return true;
        }

        TokenOtp tokenOtp = tokenOtpRepository.trouverDernierNonUtiliseParIdentifiant(cleanId)
                .orElseThrow(() -> new IllegalArgumentException("Aucun code OTP actif trouvé pour cet identifiant"));

        if (tokenOtp.isExpire()) {
            echecsVerificationParOtp.remove(cleTentativesOtp(cleanId, tokenOtp));
            throw new IllegalArgumentException("Le code OTP a expiré. Veuillez en demander un nouveau.");
        }

        String attemptKey = cleTentativesOtp(cleanId, tokenOtp);
        if (!tokenOtp.getCode().equals(cleanCode)) {
            if (echecsVerificationParOtp.size() > MAX_TRACKED_KEYS) {
                echecsVerificationParOtp.clear();
            }
            int echecs = echecsVerificationParOtp
                    .computeIfAbsent(attemptKey, k -> new AtomicInteger(0))
                    .incrementAndGet();

            if (echecs >= maxVerifyAttempts) {
                tokenOtp.marquerUtilise();
                tokenOtpRepository.sauvegarder(tokenOtp);
                echecsVerificationParOtp.remove(attemptKey);
                log.warn("[OTP-BRUTEFORCE] Code OTP invalidé après {} tentatives incorrectes pour {}", echecs, cleanId);
                throw new TooManyRequestsException(
                        "Trop de tentatives incorrectes. Ce code OTP a été invalidé, veuillez en demander un nouveau.",
                        Math.max(30L, minResendMillis / 1000L)
                );
            }

            int restants = maxVerifyAttempts - echecs;
            throw new IllegalArgumentException(
                    "Code OTP incorrect (" + restants + " tentative" + (restants > 1 ? "s" : "") + " restante" + (restants > 1 ? "s" : "") + ")"
            );
        }

        tokenOtp.marquerUtilise();
        tokenOtpRepository.sauvegarder(tokenOtp);
        echecsVerificationParOtp.remove(attemptKey);
        log.info("Code OTP vérifié avec succès pour {}", cleanId);

        return true;
    }

    private void verifierQuotaDemandeOtp(String cleanId) {
        String key = cleanId.toLowerCase(Locale.ROOT);
        long now = System.currentTimeMillis();

        if (demandesParIdentifiant.size() > MAX_TRACKED_KEYS) {
            long cutoffGlobal = now - requestWindowMillis;
            demandesParIdentifiant.entrySet().removeIf(entry -> {
                Deque<Long> deque = entry.getValue();
                synchronized (deque) {
                    while (!deque.isEmpty() && deque.peekFirst() <= cutoffGlobal) {
                        deque.pollFirst();
                    }
                    return deque.isEmpty();
                }
            });
        }

        Deque<Long> timestamps = demandesParIdentifiant.computeIfAbsent(key, k -> new ArrayDeque<>());
        synchronized (timestamps) {
            long cutoff = now - requestWindowMillis;
            while (!timestamps.isEmpty() && timestamps.peekFirst() <= cutoff) {
                timestamps.pollFirst();
            }

            if (minResendMillis > 0 && !timestamps.isEmpty()) {
                long elapsed = now - timestamps.peekLast();
                if (elapsed < minResendMillis) {
                    long retrySec = (minResendMillis - elapsed + 999L) / 1000L;
                    log.warn("[OTP-COOLDOWN] Demande OTP trop rapprochée pour {} (retry={}s)", cleanId, retrySec);
                    throw new TooManyRequestsException(
                            "Un code OTP vient déjà d'être envoyé. Patientez " + retrySec + " secondes avant d'en demander un nouveau.",
                            retrySec
                    );
                }
            }

            if (timestamps.size() >= maxRequestsPerWindow) {
                Long oldest = timestamps.peekFirst();
                long waitMs = oldest != null ? Math.max(1000L, (oldest + requestWindowMillis) - now) : requestWindowMillis;
                long retrySec = (waitMs + 999L) / 1000L;
                log.warn("[OTP-QUOTA] Quota OTP atteint ({}/{}) pour {} (retry={}s)",
                        timestamps.size(), maxRequestsPerWindow, cleanId, retrySec);
                throw new TooManyRequestsException(
                        "Trop de demandes de code OTP pour ce contact. Réessayez dans " + retrySec + " secondes.",
                        retrySec
                );
            }

            timestamps.addLast(now);
        }
    }

    private static String cleTentativesOtp(String cleanId, TokenOtp tokenOtp) {
        return tokenOtp.getId() != null
                ? tokenOtp.getId().toString()
                : cleanId.toLowerCase(Locale.ROOT) + ":" + tokenOtp.getCode();
    }

    public int getExpirationMinutes() {
        return expirationMinutes;
    }
}
