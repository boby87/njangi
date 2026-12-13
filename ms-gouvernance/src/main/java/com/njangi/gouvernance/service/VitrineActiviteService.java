package com.njangi.gouvernance.service;

import com.njangi.gouvernance.dto.VitrineDtos.*;
import com.njangi.gouvernance.entity.*;
import com.njangi.gouvernance.exception.BusinessException;
import com.njangi.gouvernance.exception.ForbiddenException;
import com.njangi.gouvernance.exception.NotFoundException;
import com.njangi.gouvernance.repository.ActiviteGroupeRepository;
import com.njangi.gouvernance.repository.GroupeMembreRepository;
import com.njangi.gouvernance.repository.GroupeRepository;
import com.njangi.gouvernance.repository.MediaActiviteRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.UUID;

@Service
public class VitrineActiviteService {

    private static final Logger log = LoggerFactory.getLogger(VitrineActiviteService.class);

    private final GroupeRepository groupeRepository;
    private final GroupeMembreRepository groupeMembreRepository;
    private final ActiviteGroupeRepository activiteRepository;
    private final MediaActiviteRepository mediaRepository;
    private final ActiviteMediaStorageService mediaStorageService;
    private final RbacGouvernanceService rbacService;

    public VitrineActiviteService(
            GroupeRepository groupeRepository,
            GroupeMembreRepository groupeMembreRepository,
            ActiviteGroupeRepository activiteRepository,
            MediaActiviteRepository mediaRepository,
            ActiviteMediaStorageService mediaStorageService,
            RbacGouvernanceService rbacService
    ) {
        this.groupeRepository = groupeRepository;
        this.groupeMembreRepository = groupeMembreRepository;
        this.activiteRepository = activiteRepository;
        this.mediaRepository = mediaRepository;
        this.mediaStorageService = mediaStorageService;
        this.rbacService = rbacService;
    }

    @Transactional(readOnly = true)
    public VitrineGroupeDto obtenirVitrine(String slugOuCode, UUID lecteurId) {
        String key = slugOuCode != null ? slugOuCode.trim() : "";
        if (key.isEmpty()) {
            throw new NotFoundException("Tontine introuvable.");
        }

        Groupe groupe = groupeRepository.findBySlugIgnoreCase(key)
                .or(() -> groupeRepository.findByCodeInvitation(key.toUpperCase(Locale.ROOT)))
                .orElseThrow(() -> new NotFoundException("Page vitrine introuvable pour : " + key));

        boolean estMembre = false;
        boolean peutPublier = false;
        if (lecteurId != null) {
            Optional<GroupeMembre> gmOpt = groupeMembreRepository.findByGroupeIdAndMembreId(groupe.getId(), lecteurId);
            if (gmOpt.isPresent() && gmOpt.get().getStatut() == StatutMembreGroupe.ACTIF) {
                estMembre = true;
                RoleMembre role = gmOpt.get().getRole();
                peutPublier = role == RoleMembre.PRESIDENT
                        || role == RoleMembre.CREATEUR
                        || role == RoleMembre.SECRETAIRE;
            }
        }

        List<ActiviteGroupe> activites = estMembre
                ? activiteRepository.findByGroupeIdOrderByDateEvenementDescCreatedAtDesc(groupe.getId())
                : activiteRepository.findByGroupeIdAndVisibiliteOrderByDateEvenementDescCreatedAtDesc(
                        groupe.getId(), VisibiliteActivite.PUBLIC);

        long membresActifs = groupeMembreRepository.countByGroupeIdAndStatut(groupe.getId(), StatutMembreGroupe.ACTIF);

        return new VitrineGroupeDto(
                groupe.getId(),
                groupe.getSlug(),
                groupe.getNom(),
                groupe.getDescription(),
                groupe.getLogoUrl(),
                groupe.getTypeSiege() != null ? groupe.getTypeSiege().name() : "ROTATIF",
                groupe.getFrequenceReunion(),
                groupe.getCodeInvitation(),
                membresActifs,
                estMembre,
                peutPublier,
                activites.stream().map(this::toActiviteDto).toList()
        );
    }

    @Transactional
    public ActiviteGroupeDto creerActivite(UUID groupeId, CreerActiviteRequest req, UUID acteurId) {
        if (!groupeRepository.existsById(groupeId)) {
            throw new NotFoundException("Groupe", groupeId);
        }
        rbacService.verifierRole(groupeId, acteurId, RoleMembre.PRESIDENT, RoleMembre.CREATEUR, RoleMembre.SECRETAIRE);

        String videoUrl = cleanVideoUrl(req.videoExterneUrl());

        ActiviteGroupe activite = new ActiviteGroupe();
        activite.setGroupeId(groupeId);
        activite.setTitre(req.titre().trim());
        activite.setDescription(trimOrNull(req.description()));
        activite.setCategorie(parseCategorie(req.categorie()));
        activite.setDateEvenement(req.dateEvenement() != null ? req.dateEvenement() : LocalDate.now());
        activite.setLieu(trimOrNull(req.lieu()));
        activite.setVisibilite(parseVisibilite(req.visibilite()));
        activite.setVideoExterneUrl(videoUrl);
        activite.setAuteurId(acteurId);
        activite.setAuteurNom(req.auteurNom() != null && !req.auteurNom().isBlank()
                ? req.auteurNom().trim() : "Bureau exécutif");

        ActiviteGroupe saved = activiteRepository.save(activite);
        log.info("[VITRINE] Activité créée : id={}, groupe={}, titre='{}'", saved.getId(), groupeId, saved.getTitre());
        return toActiviteDto(saved);
    }

    @Transactional
    public MediaActiviteDto ajouterMedia(
            UUID activiteId,
            String nomFichierOriginal,
            byte[] contenu,
            String legende,
            UUID acteurId
    ) {
        ActiviteGroupe activite = activiteRepository.findById(activiteId)
                .orElseThrow(() -> new NotFoundException("Activité", activiteId));

        rbacService.verifierRole(activite.getGroupeId(), acteurId, RoleMembre.PRESIDENT, RoleMembre.CREATEUR, RoleMembre.SECRETAIRE);

        ActiviteMediaStorageService.MediaEnregistre stored = mediaStorageService.enregistrer(
                activite.getGroupeId(), activiteId, contenu
        );

        MediaActivite media = new MediaActivite();
        media.setActiviteId(activiteId);
        media.setTypeMedia(stored.typeMedia());
        media.setNomFichier(sanitizeFilename(nomFichierOriginal, stored.typeMedia()));
        media.setContentType(stored.contentType());
        media.setTailleOctets(stored.tailleOctets());
        media.setCheminRelatif(stored.cheminRelatif());
        media.setLegende(trimOrNull(legende));

        MediaActivite saved = mediaRepository.save(media);
        log.info("[VITRINE] Média ajouté : id={}, activite={}, type={}, taille={} o",
                saved.getId(), activiteId, saved.getTypeMedia(), saved.getTailleOctets());
        return toMediaDto(saved);
    }

    @Transactional(readOnly = true)
    public UUID trouverGroupeIdParActivite(UUID activiteId) {
        return activiteRepository.findById(activiteId)
                .map(ActiviteGroupe::getGroupeId)
                .orElseThrow(() -> new NotFoundException("Activité", activiteId));
    }

    @Transactional
    public void supprimerActivite(UUID activiteId, UUID acteurId) {
        ActiviteGroupe activite = activiteRepository.findById(activiteId)
                .orElseThrow(() -> new NotFoundException("Activité", activiteId));

        rbacService.verifierRole(activite.getGroupeId(), acteurId, RoleMembre.PRESIDENT, RoleMembre.CREATEUR, RoleMembre.SECRETAIRE);

        List<MediaActivite> medias = mediaRepository.findByActiviteIdOrderByCreatedAtAsc(activiteId);
        for (MediaActivite m : medias) {
            mediaStorageService.supprimerSilencieusement(m.getCheminRelatif());
        }
        activiteRepository.delete(activite);
        log.info("[VITRINE] Activité supprimée : id={}, {} média(s) nettoyés", activiteId, medias.size());
    }

    @Transactional(readOnly = true)
    public ActiviteMediaStorageService.MediaCharge chargerMedia(UUID mediaId, UUID lecteurId) {
        MediaActivite media = mediaRepository.findById(mediaId)
                .orElseThrow(() -> new NotFoundException("Média", mediaId));
        ActiviteGroupe activite = activiteRepository.findById(media.getActiviteId())
                .orElseThrow(() -> new NotFoundException("Activité", media.getActiviteId()));

        if (activite.getVisibilite() == VisibiliteActivite.MEMBRES) {
            if (lecteurId == null) {
                throw new ForbiddenException("Ce média est réservé aux membres de la tontine.");
            }
            boolean membreActif = groupeMembreRepository
                    .findByGroupeIdAndMembreId(activite.getGroupeId(), lecteurId)
                    .map(gm -> gm.getStatut() == StatutMembreGroupe.ACTIF)
                    .orElse(false);
            if (!membreActif) {
                throw new ForbiddenException("Accès refusé : média réservé aux membres actifs de cette tontine.");
            }
        }

        return mediaStorageService.charger(media.getCheminRelatif(), media.getContentType(), media.getNomFichier());
    }

    private ActiviteGroupeDto toActiviteDto(ActiviteGroupe a) {
        List<MediaActiviteDto> medias = mediaRepository.findByActiviteIdOrderByCreatedAtAsc(a.getId())
                .stream()
                .map(this::toMediaDto)
                .toList();
        return new ActiviteGroupeDto(
                a.getId(),
                a.getGroupeId(),
                a.getTitre(),
                a.getDescription(),
                a.getCategorie().name(),
                a.getDateEvenement(),
                a.getLieu(),
                a.getVisibilite().name(),
                a.getVideoExterneUrl(),
                a.getAuteurNom(),
                a.getCreatedAt(),
                medias
        );
    }

    private MediaActiviteDto toMediaDto(MediaActivite m) {
        return new MediaActiviteDto(
                m.getId(),
                m.getActiviteId(),
                m.getTypeMedia().name(),
                m.getNomFichier(),
                m.getContentType(),
                m.getTailleOctets(),
                "/api/v1/groupes/vitrine/medias/" + m.getId(),
                m.getLegende(),
                m.getCreatedAt()
        );
    }

    private static CategorieActivite parseCategorie(String val) {
        if (val == null || val.isBlank()) {
            return CategorieActivite.SEANCE;
        }
        try {
            return CategorieActivite.valueOf(val.trim().toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException e) {
            return CategorieActivite.SEANCE;
        }
    }

    private static VisibiliteActivite parseVisibilite(String val) {
        if (val == null || val.isBlank()) {
            return VisibiliteActivite.PUBLIC;
        }
        try {
            return VisibiliteActivite.valueOf(val.trim().toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException e) {
            return VisibiliteActivite.PUBLIC;
        }
    }

    private static String cleanVideoUrl(String raw) {
        String trimmed = trimOrNull(raw);
        if (trimmed == null) {
            return null;
        }
        if (!trimmed.startsWith("https://") && !trimmed.startsWith("http://")) {
            throw new BusinessException("Le lien vidéo externe doit commencer par https:// (ex. YouTube).");
        }
        return trimmed;
    }

    private static String sanitizeFilename(String original, TypeMediaActivite type) {
        if (original == null || original.isBlank()) {
            return type == TypeMediaActivite.PHOTO ? "photo-activite.jpg" : "video-activite.mp4";
        }
        String base = original.replaceAll("[^a-zA-Z0-9._-]", "_");
        return base.length() > 120 ? base.substring(0, 120) : base;
    }

    private static String trimOrNull(String val) {
        return val != null && !val.isBlank() ? val.trim() : null;
    }
}
