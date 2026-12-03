package com.njangi.identite.application.service;

import com.njangi.identite.application.dto.DecisionKycRequest;
import com.njangi.identite.application.dto.DossierKycDto;
import com.njangi.identite.domain.exception.BusinessException;
import com.njangi.identite.domain.exception.NotFoundException;
import com.njangi.identite.domain.model.DossierKyc;
import com.njangi.identite.domain.model.RoleMembre;
import com.njangi.identite.domain.model.StatutKyc;
import com.njangi.identite.domain.model.StatutUtilisateur;
import com.njangi.identite.domain.model.TypeDocumentKyc;
import com.njangi.identite.domain.model.Utilisateur;
import com.njangi.identite.domain.port.out.AdhesionRepositoryPort;
import com.njangi.identite.domain.port.out.DossierKycRepositoryPort;
import com.njangi.identite.domain.port.out.KycStoragePort;
import com.njangi.identite.domain.port.out.UtilisateurRepositoryPort;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.LocalDateTime;
import java.util.HexFormat;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

/**
 * Cas d'usage KYC (F-01b) :
 * - Soumission sécurisée d'une pièce d'identité (CNI / Passeport / Permis de séjour) avec validation magic-bytes et SHA-256
 * - Workflow d'approbation / rejet par un responsable de bureau habilité
 */
@Service
public class KycService {

    private static final Logger log = LoggerFactory.getLogger(KycService.class);
    private static final long MAX_SIZE_BYTES = 5L * 1024L * 1024L; // 5 Mo

    private static final Set<RoleMembre> ROLES_VERIFICATEURS = Set.of(
            RoleMembre.PRESIDENT,
            RoleMembre.TRESORIER,
            RoleMembre.CREATEUR,
            RoleMembre.SECRETAIRE,
            RoleMembre.AUDITEUR
    );

    private final DossierKycRepositoryPort kycRepository;
    private final KycStoragePort storagePort;
    private final UtilisateurRepositoryPort utilisateurRepository;
    private final AdhesionRepositoryPort adhesionRepository;

    public KycService(
            DossierKycRepositoryPort kycRepository,
            KycStoragePort storagePort,
            UtilisateurRepositoryPort utilisateurRepository,
            AdhesionRepositoryPort adhesionRepository
    ) {
        this.kycRepository = kycRepository;
        this.storagePort = storagePort;
        this.utilisateurRepository = utilisateurRepository;
        this.adhesionRepository = adhesionRepository;
    }

    public record DocumentTelecharge(byte[] contenu, String contentType, String nomFichier) {
        public DocumentTelecharge {
            contenu = contenu != null ? contenu.clone() : new byte[0];
        }

        @Override
        public byte[] contenu() {
            return contenu.clone();
        }
    }

    @Transactional
    public DossierKycDto soumettreDocument(
            UUID utilisateurId,
            TypeDocumentKyc typeDocument,
            String numeroDocument,
            String nomFichierOriginal,
            byte[] contenu
    ) {
        if (utilisateurId == null) {
            throw new BusinessException("Identifiant utilisateur requis.");
        }
        if (typeDocument == null) {
            throw new BusinessException("Le type de pièce d'identité (CNI, PASSEPORT, PERMIS_SEJOUR) est obligatoire.");
        }
        if (contenu == null || contenu.length == 0) {
            throw new BusinessException("Le fichier justificatif est vide.");
        }
        if (contenu.length > MAX_SIZE_BYTES) {
            throw new BusinessException("La taille maximale autorisée pour une pièce KYC est de 5 Mo.");
        }

        utilisateurRepository.trouverParId(utilisateurId)
                .orElseThrow(() -> new NotFoundException("Utilisateur introuvable : " + utilisateurId));

        DetectedFormat format = detecterFormatParMagicBytes(contenu);
        String sha256 = sha256Hex(contenu);
        String chemin = storagePort.stocker(utilisateurId, contenu, format.extension());

        DossierKyc dossier = new DossierKyc();
        dossier.setUtilisateurId(utilisateurId);
        dossier.setTypeDocument(typeDocument);
        dossier.setNumeroDocumentMasque(DossierKyc.masquerNumeroDocument(numeroDocument));
        dossier.setNomFichier(sanitiserNomFichier(nomFichierOriginal, format.extension()));
        dossier.setCheminStockage(chemin);
        dossier.setContentType(format.contentType());
        dossier.setTailleOctets(contenu.length);
        dossier.setEmpreinteSha256(sha256);
        dossier.setStatut(StatutKyc.EN_ATTENTE);
        dossier.setSoumisLe(LocalDateTime.now());

        DossierKyc saved = kycRepository.sauvegarder(dossier);
        log.info("Dossier KYC soumis id={} utilisateur={} type={} sha256={}...",
                saved.getId(), utilisateurId, typeDocument, sha256.substring(0, 12));
        return DossierKycDto.fromDomain(saved);
    }

    @Transactional(readOnly = true)
    public Optional<DossierKycDto> obtenirMonDossier(UUID utilisateurId) {
        return kycRepository.trouverDernierParUtilisateurId(utilisateurId)
                .map(DossierKycDto::fromDomain);
    }

    @Transactional(readOnly = true)
    public List<DossierKycDto> listerEnAttente(UUID verificateurId) {
        verifierRoleBureau(verificateurId);
        return kycRepository.trouverParStatut(StatutKyc.EN_ATTENTE)
                .stream()
                .map(DossierKycDto::fromDomain)
                .toList();
    }

    @Transactional
    public DossierKycDto decider(UUID dossierId, UUID verificateurId, DecisionKycRequest request) {
        verifierRoleBureau(verificateurId);
        if (request == null) {
            throw new BusinessException("Décision KYC invalide.");
        }

        DossierKyc dossier = kycRepository.trouverParId(dossierId)
                .orElseThrow(() -> new NotFoundException("Dossier KYC introuvable : " + dossierId));

        if (verificateurId != null && verificateurId.equals(dossier.getUtilisateurId())) {
            throw new BusinessException("Un membre ne peut pas auto-valider son propre dossier KYC.");
        }

        if (request.approuve()) {
            dossier.approuver(verificateurId);
            utilisateurRepository.trouverParId(dossier.getUtilisateurId()).ifPresent(u -> {
                if (u.getStatut() == StatutUtilisateur.EN_ATTENTE_VERIFICATION) {
                    u.setStatut(StatutUtilisateur.ACTIF);
                    utilisateurRepository.sauvegarder(u);
                }
            });
        } else {
            dossier.rejeter(verificateurId, request.motifRejet());
        }

        DossierKyc updated = kycRepository.sauvegarder(dossier);
        log.info("Décision KYC dossier={} statut={} par={}", dossierId, updated.getStatut(), verificateurId);
        return DossierKycDto.fromDomain(updated);
    }

    @Transactional(readOnly = true)
    public DocumentTelecharge telechargerDocument(UUID dossierId, UUID acteurId) {
        DossierKyc dossier = kycRepository.trouverParId(dossierId)
                .orElseThrow(() -> new NotFoundException("Dossier KYC introuvable : " + dossierId));

        boolean estProprietaire = acteurId != null && acteurId.equals(dossier.getUtilisateurId());
        if (!estProprietaire) {
            verifierRoleBureau(acteurId);
        }

        byte[] data = storagePort.lire(dossier.getCheminStockage());
        return new DocumentTelecharge(data, dossier.getContentType(), dossier.getNomFichier());
    }

    private void verifierRoleBureau(UUID acteurId) {
        if (acteurId == null) {
            throw new BusinessException("Authentification requise pour la vérification KYC.");
        }
        boolean autorise = adhesionRepository.trouverParUtilisateurId(acteurId).stream()
                .anyMatch(a -> ROLES_VERIFICATEURS.contains(a.getRole()));
        if (!autorise) {
            throw new BusinessException("Accès refusé : la vérification KYC est réservée aux responsables de bureau.");
        }
    }

    private record DetectedFormat(String extension, String contentType) {
    }

    static DetectedFormat detecterFormatParMagicBytes(byte[] data) {
        if (data.length >= 3
                && (data[0] & 0xFF) == 0xFF
                && (data[1] & 0xFF) == 0xD8
                && (data[2] & 0xFF) == 0xFF) {
            return new DetectedFormat("jpg", "image/jpeg");
        }
        if (data.length >= 4
                && (data[0] & 0xFF) == 0x89
                && data[1] == 0x50
                && data[2] == 0x4E
                && data[3] == 0x47) {
            return new DetectedFormat("png", "image/png");
        }
        if (data.length >= 4
                && data[0] == 0x25
                && data[1] == 0x50
                && data[2] == 0x44
                && data[3] == 0x46) {
            return new DetectedFormat("pdf", "application/pdf");
        }
        throw new BusinessException("Format de fichier non supporté. Formats acceptés : JPEG, PNG ou PDF.");
    }

    private String sanitiserNomFichier(String nomOriginal, String ext) {
        if (nomOriginal == null || nomOriginal.isBlank()) {
            return "kyc-document." + ext;
        }
        String clean = nomOriginal.replaceAll("[^a-zA-Z0-9._-]", "_");
        return clean.length() > 120 ? clean.substring(0, 120) : clean;
    }

    private String sha256Hex(byte[] data) {
        try {
            MessageDigest md = MessageDigest.getInstance("SHA-256");
            return HexFormat.of().formatHex(md.digest(data));
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("Algorithme SHA-256 indisponible", e);
        }
    }
}
