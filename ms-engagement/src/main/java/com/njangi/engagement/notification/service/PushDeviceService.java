package com.njangi.engagement.notification.service;

import com.njangi.engagement.exception.BusinessException;
import com.njangi.engagement.notification.dto.AppareilPushDto;
import com.njangi.engagement.notification.dto.EnregistrerAppareilPushRequest;
import com.njangi.engagement.notification.entity.AppareilPush;
import com.njangi.engagement.notification.entity.PlateformePush;
import com.njangi.engagement.notification.repository.AppareilPushRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Registre d'appareils Push (Web Push / Android / iOS) et diffusion Firebase FCM (F-15).
 */
@Service
public class PushDeviceService {

    private static final Logger log = LoggerFactory.getLogger(PushDeviceService.class);

    private final AppareilPushRepository appareilRepository;
    private final FirebaseMessagingService firebaseMessagingService;

    public PushDeviceService(
            AppareilPushRepository appareilRepository,
            FirebaseMessagingService firebaseMessagingService
    ) {
        this.appareilRepository = appareilRepository;
        this.firebaseMessagingService = firebaseMessagingService;
    }

    public boolean isFcmActif() {
        return firebaseMessagingService.isActif();
    }

    @Transactional
    public AppareilPushDto enregistrer(UUID utilisateurId, EnregistrerAppareilPushRequest request) {
        if (utilisateurId == null) {
            throw new BusinessException("Identifiant utilisateur requis pour enregistrer un appareil Push.");
        }
        String token = request.tokenFcm().trim();
        PlateformePush plateforme = request.plateforme() != null ? request.plateforme() : PlateformePush.WEB;

        AppareilPush entity = appareilRepository.findByUtilisateurIdAndTokenFcm(utilisateurId, token)
                .orElseGet(AppareilPush::new);

        entity.setUtilisateurId(utilisateurId);
        entity.setTokenFcm(token);
        entity.setPlateforme(plateforme);
        entity.setUserAgent(request.userAgent() != null ? request.userAgent().trim() : null);
        entity.setActif(true);
        entity.setDernierUsageLe(LocalDateTime.now());

        AppareilPush saved = appareilRepository.save(entity);
        log.info("Appareil Push enregistré utilisateur={} plateforme={}", utilisateurId, plateforme);
        return AppareilPushDto.from(saved);
    }

    @Transactional(readOnly = true)
    public List<AppareilPushDto> listerActifs(UUID utilisateurId) {
        return appareilRepository.findByUtilisateurIdAndActifTrueOrderByDernierUsageLeDesc(utilisateurId)
                .stream()
                .map(AppareilPushDto::from)
                .toList();
    }

    @Transactional
    public void desactiver(UUID appareilId, UUID utilisateurId) {
        appareilRepository.findById(appareilId).ifPresent(app -> {
            if (utilisateurId == null || utilisateurId.equals(app.getUtilisateurId())) {
                app.setActif(false);
                appareilRepository.save(app);
            }
        });
    }

    @Transactional
    public int diffuserAuxAppareils(UUID utilisateurId, String titre, String corps, Map<String, String> data) {
        List<AppareilPush> appareils = appareilRepository.findByUtilisateurIdAndActifTrueOrderByDernierUsageLeDesc(utilisateurId);
        if (appareils.isEmpty()) {
            return 0;
        }
        int envoyes = 0;
        LocalDateTime now = LocalDateTime.now();
        for (AppareilPush app : appareils) {
            boolean ok = firebaseMessagingService.envoyerPush(app.getTokenFcm(), titre, corps, data);
            if (ok) {
                app.setDernierUsageLe(now);
                appareilRepository.save(app);
                envoyes++;
            }
        }
        return envoyes;
    }
}
