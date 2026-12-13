package com.njangi.gouvernance.service;

import com.njangi.gouvernance.dto.EnregistrerPresenceRequest;
import com.njangi.gouvernance.dto.PresenceDto;
import com.njangi.gouvernance.dto.QrEmargementDtos.QrEmargementTokenDto;
import com.njangi.gouvernance.entity.GroupeMembre;
import com.njangi.gouvernance.entity.Reunion;
import com.njangi.gouvernance.entity.StatutMembreGroupe;
import com.njangi.gouvernance.entity.StatutPresence;
import com.njangi.gouvernance.entity.StatutReunion;
import com.njangi.gouvernance.exception.BusinessException;
import com.njangi.gouvernance.exception.ForbiddenException;
import com.njangi.gouvernance.exception.NotFoundException;
import com.njangi.gouvernance.repository.GroupeMembreRepository;
import com.njangi.gouvernance.repository.ReunionRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.MessageDigest;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.Base64;
import java.util.UUID;

/**
 * Émargement express par QR Code signé HMAC-SHA256 en séance (F-37).
 * Le Bureau génère un QR Code temporaire ; chaque membre actif qui le scanne
 * est automatiquement émargé PRESENT avec horodatage exact.
 */
@Service
@Transactional(readOnly = true)
public class QrEmargementService {

    private static final Logger log = LoggerFactory.getLogger(QrEmargementService.class);
    private static final String HMAC_ALGO = "HmacSHA256";
    private static final int DEFAULT_TTL_MINUTES = 240;

    private final ReunionRepository reunionRepository;
    private final GroupeMembreRepository groupeMembreRepository;
    private final PresenceService presenceService;
    private final byte[] secretBytes;

    @Autowired
    public QrEmargementService(
            ReunionRepository reunionRepository,
            GroupeMembreRepository groupeMembreRepository,
            PresenceService presenceService,
            @Value("${njangi.qr.secret:${njangi.jwt.secret:njangi-qr-emargement-secret-2026-default-32b}}") String secret
    ) {
        this.reunionRepository = reunionRepository;
        this.groupeMembreRepository = groupeMembreRepository;
        this.presenceService = presenceService;
        String effective = (secret != null && !secret.isBlank())
                ? secret.trim()
                : "njangi-qr-emargement-secret-2026-default-32b";
        this.secretBytes = effective.getBytes(StandardCharsets.UTF_8);
    }

    public QrEmargementTokenDto genererToken(UUID reunionId, Integer dureeMinutesOpt) {
        Reunion reunion = reunionRepository.findById(reunionId)
                .orElseThrow(() -> new NotFoundException("Reunion", reunionId));

        if (reunion.getStatut() == StatutReunion.TERMINEE || reunion.getStatut() == StatutReunion.ANNULEE) {
            throw new BusinessException("Impossible de générer un QR Code d'émargement pour une séance clôturée ou annulée.");
        }

        int ttlMinutes = (dureeMinutesOpt != null && dureeMinutesOpt >= 10 && dureeMinutesOpt <= 720)
                ? dureeMinutesOpt
                : DEFAULT_TTL_MINUTES;

        Instant expireInstant = Instant.now().plusSeconds(ttlMinutes * 60L);
        long expEpoch = expireInstant.getEpochSecond();

        String payloadRaw = reunionId + "|" + expEpoch;
        String payloadB64 = Base64.getUrlEncoder().withoutPadding()
                .encodeToString(payloadRaw.getBytes(StandardCharsets.UTF_8));
        String signatureB64 = signerHmac(payloadB64);
        String token = payloadB64 + "." + signatureB64;

        LocalDateTime expireLe = LocalDateTime.ofInstant(expireInstant, ZoneOffset.UTC);
        String urlRelative = "/reunions/emarger/" + reunionId + "?token=" + token;

        log.info("[QR-EMARGEMENT] Jeton généré pour reunionId={}, expireLe={}Z", reunionId, expireLe);
        return new QrEmargementTokenDto(reunionId, token, expireLe, urlRelative);
    }

    @Transactional
    public PresenceDto validerEmargement(UUID reunionId, UUID membreId, String token) {
        if (membreId == null) {
            throw new ForbiddenException("Vous devez être connecté pour valider votre présence par QR Code.");
        }
        if (token == null || token.isBlank() || !token.contains(".")) {
            throw new BusinessException("QR Code d'émargement invalide ou incomplet.");
        }

        String[] parts = token.trim().split("\\.", 2);
        String payloadB64 = parts[0];
        String signatureRecue = parts[1];
        String signatureAttendue = signerHmac(payloadB64);

        if (!MessageDigest.isEqual(
                signatureAttendue.getBytes(StandardCharsets.UTF_8),
                signatureRecue.getBytes(StandardCharsets.UTF_8))) {
            throw new BusinessException("Signature du QR Code d'émargement invalide.");
        }

        String payloadRaw;
        try {
            payloadRaw = new String(Base64.getUrlDecoder().decode(payloadB64), StandardCharsets.UTF_8);
        } catch (IllegalArgumentException ex) {
            throw new BusinessException("Format du jeton QR Code invalide.");
        }

        String[] fields = payloadRaw.split("\\|", 2);
        if (fields.length != 2) {
            throw new BusinessException("Contenu du jeton QR Code invalide.");
        }

        UUID tokenReunionId;
        long expEpoch;
        try {
            tokenReunionId = UUID.fromString(fields[0]);
            expEpoch = Long.parseLong(fields[1]);
        } catch (IllegalArgumentException ex) {
            throw new BusinessException("Données du jeton QR Code corrompues.");
        }

        if (!reunionId.equals(tokenReunionId)) {
            throw new BusinessException("Ce QR Code ne correspond pas à cette séance.");
        }
        if (Instant.now().getEpochSecond() > expEpoch) {
            throw new BusinessException("Ce QR Code d'émargement a expiré. Demandez au Secrétaire de le rafraîchir.");
        }

        Reunion reunion = reunionRepository.findById(reunionId)
                .orElseThrow(() -> new NotFoundException("Reunion", reunionId));

        if (reunion.getStatut() == StatutReunion.TERMINEE || reunion.getStatut() == StatutReunion.ANNULEE) {
            throw new BusinessException("La séance est déjà clôturée ou annulée : l'émargement n'est plus possible.");
        }

        GroupeMembre adhesion = groupeMembreRepository.findByGroupeIdAndMembreId(reunion.getGroupeId(), membreId)
                .orElseThrow(() -> new ForbiddenException(
                        "Accès refusé : vous n'êtes pas membre de cette tontine."));
        if (adhesion.getStatut() != StatutMembreGroupe.ACTIF) {
            throw new ForbiddenException(
                    "Accès refusé : votre statut dans cette tontine est " + adhesion.getStatut() + ".");
        }

        EnregistrerPresenceRequest req = new EnregistrerPresenceRequest(
                membreId,
                StatutPresence.PRESENT,
                LocalDateTime.now(),
                "Émargement express QR Code",
                false,
                null
        );
        PresenceDto saved = presenceService.enregistrerPresence(reunionId, req);
        log.info("[QR-EMARGEMENT] Présence validée : reunionId={}, membreId={}", reunionId, membreId);
        return saved;
    }

    private String signerHmac(String data) {
        try {
            Mac mac = Mac.getInstance(HMAC_ALGO);
            mac.init(new SecretKeySpec(secretBytes, HMAC_ALGO));
            byte[] raw = mac.doFinal(data.getBytes(StandardCharsets.UTF_8));
            return Base64.getUrlEncoder().withoutPadding().encodeToString(raw);
        } catch (GeneralSecurityException ex) {
            throw new IllegalStateException("Erreur cryptographique HMAC-SHA256", ex);
        }
    }
}
