package com.njangi.identite.application.service;

import com.njangi.identite.domain.model.TokenOtp;
import com.njangi.identite.domain.port.out.IdentiteEventPublisherPort;
import com.njangi.identite.domain.port.out.TokenOtpRepositoryPort;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.security.SecureRandom;
import java.time.LocalDateTime;

@Service
public class OtpService {

    private static final Logger log = LoggerFactory.getLogger(OtpService.class);
    private final SecureRandom secureRandom = new SecureRandom();

    private final TokenOtpRepositoryPort tokenOtpRepository;
    private final IdentiteEventPublisherPort eventPublisher;
    private final int expirationMinutes;
    private final boolean allowDevCode;

    public OtpService(
            TokenOtpRepositoryPort tokenOtpRepository,
            IdentiteEventPublisherPort eventPublisher,
            @Value("${njangi.otp.expiration-minutes:5}") int expirationMinutes,
            @Value("${njangi.otp.allow-dev-code:false}") boolean allowDevCode
    ) {
        this.tokenOtpRepository = tokenOtpRepository;
        this.eventPublisher = eventPublisher;
        this.expirationMinutes = expirationMinutes;
        this.allowDevCode = allowDevCode;
    }

    @Transactional
    public String genererEtEnvoyer(String identifiant) {
        return genererEtEnvoyer(identifiant, "CONNEXION");
    }

    @Transactional
    public String genererEtEnvoyer(String identifiant, String motif) {
        String cleanId = identifiant.trim();

        String code = String.format("%06d", secureRandom.nextInt(1_000_000));
        LocalDateTime expireLe = LocalDateTime.now().plusMinutes(expirationMinutes);

        TokenOtp tokenOtp = new TokenOtp(cleanId, code, expireLe);
        tokenOtpRepository.sauvegarder(tokenOtp);

        log.info("Code OTP ({}) généré pour {} (valide jusqu'à {})", motif, cleanId, expireLe);

        eventPublisher.publishOtpDemande(cleanId, code, motif);

        return code;
    }

    @Transactional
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
            throw new IllegalArgumentException("Le code OTP a expiré. Veuillez en demander un nouveau.");
        }

        if (!tokenOtp.getCode().equals(cleanCode)) {
            throw new IllegalArgumentException("Code OTP incorrect");
        }

        tokenOtp.marquerUtilise();
        tokenOtpRepository.sauvegarder(tokenOtp);
        log.info("Code OTP vérifié avec succès pour {}", cleanId);

        return true;
    }

    public int getExpirationMinutes() {
        return expirationMinutes;
    }
}
