package com.njangi.identite.application.service;

import com.njangi.identite.application.dto.AdhesionGroupeDto;
import com.njangi.identite.application.dto.ConsentementRgpdRequest;
import com.njangi.identite.application.dto.RgpdExportDto;
import com.njangi.identite.application.dto.UtilisateurDto;
import com.njangi.identite.domain.exception.BusinessException;
import com.njangi.identite.domain.exception.NotFoundException;
import com.njangi.identite.domain.model.StatutUtilisateur;
import com.njangi.identite.domain.model.Utilisateur;
import com.njangi.identite.domain.port.out.AdhesionRepositoryPort;
import com.njangi.identite.domain.port.out.UtilisateurRepositoryPort;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;

/**
 * Conformité RGPD (F-24) :
 * - Portabilité & droit d'accès (Art. 15 & 20) : export JSON structuré des données personnelles (sans hash mot de passe)
 * - Consentement CGU / Politique de confidentialité horodaté
 * - Droit à l'effacement (Art. 17) : anonymisation complète des PII + révocation immédiate de tous les Refresh Tokens
 */
@Service
public class RgpdService {

    private static final Logger log = LoggerFactory.getLogger(RgpdService.class);

    private final UtilisateurRepositoryPort utilisateurRepository;
    private final AdhesionRepositoryPort adhesionRepository;
    private final RefreshTokenService refreshTokenService;

    public RgpdService(
            UtilisateurRepositoryPort utilisateurRepository,
            AdhesionRepositoryPort adhesionRepository,
            RefreshTokenService refreshTokenService
    ) {
        this.utilisateurRepository = utilisateurRepository;
        this.adhesionRepository = adhesionRepository;
        this.refreshTokenService = refreshTokenService;
    }

    @Transactional(readOnly = true)
    public RgpdExportDto exporterDonneesPersonnelles(UUID userId) {
        Utilisateur u = utilisateurRepository.trouverParId(userId)
                .orElseThrow(() -> new NotFoundException("Utilisateur introuvable avec l'ID : " + userId));

        List<AdhesionGroupeDto> adhesions = adhesionRepository.trouverParUtilisateurId(userId).stream()
                .map(a -> new AdhesionGroupeDto(
                        a.getId(),
                        a.getUtilisateurId(),
                        a.getGroupeId(),
                        a.getRole(),
                        a.getStatut(),
                        a.getRejointLe(),
                        a.getModifieLe()
                ))
                .toList();

        UtilisateurDto profil = new UtilisateurDto(
                u.getId(),
                u.getTelephone(),
                u.getEmail(),
                u.getNom(),
                u.getPrenom(),
                u.getPhotoUrl(),
                u.getVille(),
                u.getPays(),
                u.getStatut() != null ? u.getStatut().name() : StatutUtilisateur.ACTIF.name(),
                u.getCreeLe()
        );

        log.info("Export RGPD des données personnelles généré pour utilisateur={}", userId);
        return new RgpdExportDto(
                "NJANGI-RGPD-PORTABILITY-V1",
                LocalDateTime.now(),
                profil,
                u.getProviderAuth(),
                u.getCguAccepteesLe(),
                u.getVersionCgu() != null ? u.getVersionCgu() : "2026.1",
                adhesions,
                "Exécution du contrat de gestion de tontine communautaire et consentement explicite (RGPD Art. 6.1.a & 6.1.b)",
                "admin@kopsdev.com"
        );
    }

    @Transactional
    public UtilisateurDto enregistrerConsentement(UUID userId, ConsentementRgpdRequest request) {
        if (request == null || !request.cguAcceptees()) {
            throw new BusinessException("Le consentement explicite aux CGU est requis.");
        }
        Utilisateur u = utilisateurRepository.trouverParId(userId)
                .orElseThrow(() -> new NotFoundException("Utilisateur introuvable avec l'ID : " + userId));

        u.setCguAccepteesLe(LocalDateTime.now());
        u.setVersionCgu(
                request.versionCgu() != null && !request.versionCgu().isBlank() ? request.versionCgu().trim() : "2026.1"
        );
        Utilisateur saved = utilisateurRepository.sauvegarder(u);
        log.info("Consentement RGPD/CGU v{} enregistré pour utilisateur={}", saved.getVersionCgu(), userId);

        return new UtilisateurDto(
                saved.getId(), saved.getTelephone(), saved.getEmail(),
                saved.getNom(), saved.getPrenom(), saved.getPhotoUrl(),
                saved.getVille(), saved.getPays(),
                saved.getStatut() != null ? saved.getStatut().name() : StatutUtilisateur.ACTIF.name(),
                saved.getCreeLe()
        );
    }

    @Transactional
    public void anonymiserCompte(UUID userId) {
        Utilisateur u = utilisateurRepository.trouverParId(userId)
                .orElseThrow(() -> new NotFoundException("Utilisateur introuvable avec l'ID : " + userId));

        if (u.getAnonymiseLe() != null) {
            throw new BusinessException("Ce compte a déjà été anonymisé.");
        }

        u.anonymiserPourRgpd();
        utilisateurRepository.sauvegarder(u);
        refreshTokenService.revoquerTous(userId);
        log.info("Compte utilisateur={} anonymisé conformément au RGPD (Art. 17) et sessions révoquées", userId);
    }
}
