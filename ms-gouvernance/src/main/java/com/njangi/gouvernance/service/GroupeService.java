package com.njangi.gouvernance.service;

import com.njangi.gouvernance.dto.*;
import com.njangi.gouvernance.entity.*;
import com.njangi.gouvernance.event.GouvernanceEventPublisher;
import com.njangi.gouvernance.exception.BusinessException;
import com.njangi.gouvernance.exception.NotFoundException;
import com.njangi.gouvernance.repository.GroupeMembreRepository;
import com.njangi.gouvernance.repository.GroupeRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;

@Service
@Transactional(readOnly = true)
public class GroupeService {

    private static final Logger log = LoggerFactory.getLogger(GroupeService.class);

    private final GroupeRepository groupeRepository;
    private final GroupeMembreRepository groupeMembreRepository;
    private final GouvernanceEventPublisher eventPublisher;

    public GroupeService(GroupeRepository groupeRepository,
                         GroupeMembreRepository groupeMembreRepository,
                         GouvernanceEventPublisher eventPublisher) {
        this.groupeRepository = groupeRepository;
        this.groupeMembreRepository = groupeMembreRepository;
        this.eventPublisher = eventPublisher;
    }

    public List<GroupeDto> findAll() {
        return groupeRepository.findAll().stream().map(this::toDto).toList();
    }

    public List<GroupeDto> findByMembre(UUID membreId) {
        if (membreId == null) {
            return List.of();
        }
        Set<UUID> groupeIds = new LinkedHashSet<>();
        groupeMembreRepository.findByMembreId(membreId).stream()
                .filter(gm -> gm.getStatut() == null || gm.getStatut() == StatutMembreGroupe.ACTIF)
                .map(GroupeMembre::getGroupeId)
                .forEach(groupeIds::add);
        groupeRepository.findByCreateurMembreId(membreId).stream()
                .map(Groupe::getId)
                .forEach(groupeIds::add);

        if (groupeIds.isEmpty()) {
            return List.of();
        }
        return groupeRepository.findAllById(groupeIds).stream().map(this::toDto).toList();
    }

    public GroupeDto findById(UUID id) {
        return groupeRepository.findById(id)
                .map(this::toDto)
                .orElseThrow(() -> new NotFoundException("Groupe", id));
    }

    public GroupeDto findByCodeInvitation(String code) {
        return groupeRepository.findByCodeInvitation(code)
                .map(this::toDto)
                .orElseThrow(() -> new NotFoundException("Groupe avec le code d'invitation " + code + " introuvable"));
    }

    public List<GroupeDto> findByCreateur(UUID createurId) {
        return groupeRepository.findByCreateurMembreId(createurId).stream().map(this::toDto).toList();
    }

    public long compterMembresActifs(UUID groupeId) {
        return groupeMembreRepository.countByGroupeIdAndStatut(groupeId, StatutMembreGroupe.ACTIF);
    }

    @Transactional
    public GroupeDto create(CreerGroupeRequest request) {
        String code = genererCodeInvitation(request.nom());

        Groupe groupe = new Groupe();
        groupe.setNom(request.nom());
        groupe.setDescription(request.description());
        groupe.setCreateurMembreId(request.createurMembreId());
        groupe.setTypeSiege(request.typeSiege() != null ? request.typeSiege() : TypeSiege.FIXE);
        groupe.setAdresseSiege(request.adresseSiege());
        groupe.setMontantCotisationPrincipale(request.montantCotisationPrincipale());
        groupe.setFrequenceReunion(request.frequenceReunion());
        groupe.setNombreMembresMax(request.nombreMembresMax());
        groupe.setCodeInvitation(code);
        groupe.setSlug(genererSlugUnique(request.nom()));
        groupe.setReglementInterieur(request.reglementInterieur());
        groupe.setStatutsTexte(request.statutsTexte());
        groupe.setApprobationManuelle(Boolean.TRUE.equals(request.approbationManuelle()));
        groupe.setStatut(StatutGroupe.ACTIF);

        Groupe saved = groupeRepository.save(groupe);

        // Attribution automatique du créateur comme premier membre avec le rôle technique CREATEUR
        GroupeMembre createurAdhesion = new GroupeMembre();
        createurAdhesion.setGroupeId(saved.getId());
        createurAdhesion.setMembreId(request.createurMembreId());
        createurAdhesion.setRole(RoleMembre.CREATEUR);
        createurAdhesion.setStatut(StatutMembreGroupe.ACTIF);
        createurAdhesion.setDateAdhesion(LocalDateTime.now());
        groupeMembreRepository.save(createurAdhesion);

        log.info("Groupe créé avec succès : id={}, nom='{}', code='{}'", saved.getId(), saved.getNom(), code);
        eventPublisher.publierGroupeCree(saved.getId(), saved.getNom(), saved.getCreateurMembreId(), saved.getTypeSiege().name());

        return toDto(saved);
    }

    @Transactional
    public GroupeDto update(UUID id, ModifierGroupeRequest request) {
        Groupe groupe = groupeRepository.findById(id)
                .orElseThrow(() -> new NotFoundException("Groupe", id));

        if (groupe.getStatut() == StatutGroupe.CLOTURE) {
            throw new BusinessException("Impossible de modifier un groupe clôturé");
        }

        groupe.setNom(request.nom());
        groupe.setDescription(request.description());
        groupe.setTypeSiege(request.typeSiege());
        groupe.setAdresseSiege(request.adresseSiege());
        groupe.setMontantCotisationPrincipale(request.montantCotisationPrincipale());
        groupe.setFrequenceReunion(request.frequenceReunion());
        groupe.setNombreMembresMax(request.nombreMembresMax());
        groupe.setReglementInterieur(request.reglementInterieur());
        if (request.statutsTexte() != null) {
            groupe.setStatutsTexte(request.statutsTexte());
        }
        if (request.approbationManuelle() != null) {
            groupe.setApprobationManuelle(request.approbationManuelle());
        }

        Groupe updated = groupeRepository.save(groupe);
        log.info("Groupe mis à jour : id={}", id);
        return toDto(updated);
    }

    @Transactional
    public GroupeMembreDto ajouterMembre(UUID groupeId, AjouterMembreRequest request) {
        Groupe groupe = groupeRepository.findById(groupeId)
                .orElseThrow(() -> new NotFoundException("Groupe", groupeId));

        if (groupe.getStatut() != StatutGroupe.ACTIF) {
            throw new BusinessException("Ce groupe n'est pas actif");
        }

        if (groupeMembreRepository.existsByGroupeIdAndMembreId(groupeId, request.membreId())) {
            throw new BusinessException("Le membre fait déjà partie de ce groupe");
        }

        if (groupe.getNombreMembresMax() != null) {
            long effectifActuel = groupeMembreRepository.countByGroupeIdAndStatut(groupeId, StatutMembreGroupe.ACTIF);
            if (effectifActuel >= groupe.getNombreMembresMax()) {
                throw new BusinessException("Le quota maximal de membres pour ce groupe est atteint (" + groupe.getNombreMembresMax() + ")");
            }
        }

        GroupeMembre gm = new GroupeMembre();
        gm.setGroupeId(groupeId);
        gm.setMembreId(request.membreId());
        gm.setRole(request.role() != null ? request.role() : RoleMembre.MEMBRE);
        gm.setStatut(StatutMembreGroupe.ACTIF);
        gm.setDateAdhesion(LocalDateTime.now());

        GroupeMembre saved = groupeMembreRepository.save(gm);
        log.info("Membre {} ajouté au groupe {} avec le rôle {}", request.membreId(), groupeId, saved.getRole());

        eventPublisher.publierMembreAjoute(groupeId, request.membreId(), saved.getRole().name());
        return toMembreDto(saved);
    }

    @Transactional
    public ImportMembresGroupeResponse importerMembresBatch(
            UUID groupeId,
            List<ImportMembresGroupeRequest.LigneMembreGroupe> lignes
    ) {
        Groupe groupe = groupeRepository.findById(groupeId)
                .orElseThrow(() -> new NotFoundException("Groupe", groupeId));

        if (lignes == null || lignes.isEmpty()) {
            return new ImportMembresGroupeResponse(0, 0, 0, 0);
        }

        int ajoutes = 0;
        int misAJour = 0;
        int ignores = 0;

        for (ImportMembresGroupeRequest.LigneMembreGroupe item : lignes) {
            if (item == null || item.membreId() == null) {
                ignores++;
                continue;
            }
            RoleMembre roleCible = item.role() != null ? item.role() : RoleMembre.MEMBRE;
            if (roleCible == RoleMembre.CREATEUR) {
                roleCible = RoleMembre.MEMBRE;
            }

            var existantOpt = groupeMembreRepository.findByGroupeIdAndMembreId(groupeId, item.membreId());
            if (existantOpt.isPresent()) {
                GroupeMembre existant = existantOpt.get();
                boolean modifie = false;
                if (existant.getStatut() != StatutMembreGroupe.ACTIF) {
                    existant.setStatut(StatutMembreGroupe.ACTIF);
                    existant.setDateFin(null);
                    modifie = true;
                }
                if (existant.getRole() != roleCible
                        && existant.getRole() != RoleMembre.CREATEUR
                        && existant.getRole() != RoleMembre.PRESIDENT) {
                    existant.setRole(roleCible);
                    modifie = true;
                }
                if (modifie) {
                    groupeMembreRepository.save(existant);
                    misAJour++;
                } else {
                    ignores++;
                }
            } else {
                GroupeMembre nouveau = new GroupeMembre();
                nouveau.setGroupeId(groupe.getId());
                nouveau.setMembreId(item.membreId());
                nouveau.setRole(roleCible);
                nouveau.setStatut(StatutMembreGroupe.ACTIF);
                nouveau.setDateAdhesion(LocalDateTime.now());
                groupeMembreRepository.save(nouveau);
                eventPublisher.publierMembreAjoute(groupeId, item.membreId(), roleCible.name());
                ajoutes++;
            }
        }

        // Mettre à jour nombreMembresMax si la tontine importée dépasse le plafond initial
        long effectifTotal = groupeMembreRepository.countByGroupeIdAndStatut(groupeId, StatutMembreGroupe.ACTIF);
        if (groupe.getNombreMembresMax() != null && effectifTotal > groupe.getNombreMembresMax()) {
            groupe.setNombreMembresMax((int) effectifTotal);
            groupeRepository.save(groupe);
        }

        log.info("[IMPORT-EXCEL-GOUVERNANCE] Groupe {} : total={}, ajoutes={}, misAJour={}, ignores={}",
                groupeId, lignes.size(), ajoutes, misAJour, ignores);
        return new ImportMembresGroupeResponse(lignes.size(), ajoutes, misAJour, ignores);
    }

    @Transactional
    public GroupeMembreDto rejoindreParCode(String codeInvitation, UUID membreId) {
        Groupe groupe = groupeRepository.findByCodeInvitation(codeInvitation)
                .orElseThrow(() -> new NotFoundException("Groupe avec le code d'invitation " + codeInvitation + " introuvable"));

        if (groupe.getStatut() != StatutGroupe.ACTIF) {
            throw new BusinessException("Ce groupe n'est pas actif");
        }
        if (groupeMembreRepository.existsByGroupeIdAndMembreId(groupe.getId(), membreId)) {
            throw new BusinessException("Vous faites déjà partie de ce groupe ou avez déjà une demande en attente");
        }

        if (!groupe.isApprobationManuelle()) {
            return ajouterMembre(groupe.getId(), new AjouterMembreRequest(membreId, RoleMembre.MEMBRE));
        }

        GroupeMembre demande = new GroupeMembre();
        demande.setGroupeId(groupe.getId());
        demande.setMembreId(membreId);
        demande.setRole(RoleMembre.MEMBRE);
        demande.setStatut(StatutMembreGroupe.EN_ATTENTE);
        demande.setDateAdhesion(LocalDateTime.now());

        GroupeMembre saved = groupeMembreRepository.save(demande);
        log.info("Demande d'adhésion EN_ATTENTE enregistrée pour membre={} dans groupe={}", membreId, groupe.getId());
        return toMembreDto(saved);
    }

    public List<GroupeMembreDto> getDemandesEnAttente(UUID groupeId) {
        if (!groupeRepository.existsById(groupeId)) {
            throw new NotFoundException("Groupe", groupeId);
        }
        return groupeMembreRepository.findByGroupeId(groupeId).stream()
                .filter(gm -> gm.getStatut() == StatutMembreGroupe.EN_ATTENTE)
                .map(this::toMembreDto)
                .toList();
    }

    @Transactional
    public GroupeMembreDto traiterDemandeAdhesion(UUID groupeId, UUID membreId, boolean approuve) {
        Groupe groupe = groupeRepository.findById(groupeId)
                .orElseThrow(() -> new NotFoundException("Groupe", groupeId));

        GroupeMembre demande = groupeMembreRepository.findByGroupeIdAndMembreId(groupeId, membreId)
                .orElseThrow(() -> new NotFoundException("Demande d'adhésion", membreId));

        if (demande.getStatut() != StatutMembreGroupe.EN_ATTENTE) {
            throw new BusinessException("Cette adhésion n'est pas en attente d'approbation.");
        }

        if (approuve) {
            if (groupe.getNombreMembresMax() != null) {
                long effectifActuel = groupeMembreRepository.countByGroupeIdAndStatut(groupeId, StatutMembreGroupe.ACTIF);
                if (effectifActuel >= groupe.getNombreMembresMax()) {
                    throw new BusinessException("Le quota maximal de membres pour ce groupe est atteint (" + groupe.getNombreMembresMax() + ")");
                }
            }
            demande.setStatut(StatutMembreGroupe.ACTIF);
            demande.setDateAdhesion(LocalDateTime.now());
            GroupeMembre saved = groupeMembreRepository.save(demande);
            eventPublisher.publierMembreAjoute(groupeId, membreId, saved.getRole().name());
            log.info("Demande d'adhésion APPROUVEE pour membre={} dans groupe={}", membreId, groupeId);
            return toMembreDto(saved);
        } else {
            demande.setStatut(StatutMembreGroupe.RADIE);
            demande.setDateFin(LocalDateTime.now());
            GroupeMembre saved = groupeMembreRepository.save(demande);
            log.info("Demande d'adhésion REFUSEE pour membre={} dans groupe={}", membreId, groupeId);
            return toMembreDto(saved);
        }
    }

    @Transactional
    public GroupeDto mettreAJourLogoUrl(UUID groupeId, String logoUrl) {
        Groupe groupe = groupeRepository.findById(groupeId)
                .orElseThrow(() -> new NotFoundException("Groupe", groupeId));
        groupe.setLogoUrl(logoUrl);
        return toDto(groupeRepository.save(groupe));
    }

    @Transactional
    public GroupeDto mettreAJourDocumentPdfUrl(UUID groupeId, String typeDocument, String pdfUrl) {
        Groupe groupe = groupeRepository.findById(groupeId)
                .orElseThrow(() -> new NotFoundException("Groupe", groupeId));
        if (GroupeDocumentStorageService.TYPE_STATUTS.equals(typeDocument)) {
            groupe.setStatutsPdfUrl(pdfUrl);
        } else {
            groupe.setReglementPdfUrl(pdfUrl);
        }
        return toDto(groupeRepository.save(groupe));
    }

    @Transactional
    public GroupeDto mettreAJourDocumentsTexte(UUID groupeId, ModifierDocumentsTexteRequest request) {
        Groupe groupe = groupeRepository.findById(groupeId)
                .orElseThrow(() -> new NotFoundException("Groupe", groupeId));
        if (request.statutsTexte() != null) {
            String clean = request.statutsTexte().trim();
            groupe.setStatutsTexte(clean.isEmpty() ? null : clean);
        }
        if (request.reglementInterieur() != null) {
            String clean = request.reglementInterieur().trim();
            groupe.setReglementInterieur(clean.isEmpty() ? null : clean);
        }
        return toDto(groupeRepository.save(groupe));
    }

    public List<GroupeMembreDto> getMembres(UUID groupeId) {
        if (!groupeRepository.existsById(groupeId)) {
            throw new NotFoundException("Groupe", groupeId);
        }
        return groupeMembreRepository.findByGroupeId(groupeId).stream()
                .filter(gm -> gm.getStatut() != StatutMembreGroupe.RADIE && gm.getStatut() != StatutMembreGroupe.DEMISSIONNAIRE)
                .map(this::toMembreDto)
                .toList();
    }

    @Transactional
    public GroupeMembreDto modifierRoleMembre(UUID groupeId, UUID membreId, RoleMembre nouveauRole, UUID acteurId) {
        if (!groupeRepository.existsById(groupeId)) {
            throw new NotFoundException("Groupe", groupeId);
        }
        verifierAutoriteGestionMembres(groupeId, acteurId);

        GroupeMembre cible = groupeMembreRepository.findByGroupeIdAndMembreId(groupeId, membreId)
                .orElseThrow(() -> new NotFoundException("Membre du groupe", membreId));

        if (cible.getStatut() == StatutMembreGroupe.RADIE) {
            throw new BusinessException("Impossible de modifier le rôle d'un membre radié");
        }

        cible.setRole(nouveauRole);
        GroupeMembre saved = groupeMembreRepository.save(cible);
        log.info("Rôle du membre {} dans le groupe {} mis à jour -> {}", membreId, groupeId, nouveauRole);
        return toMembreDto(saved);
    }

    @Transactional
    public void retirerMembre(UUID groupeId, UUID membreId, UUID acteurId) {
        if (!groupeRepository.existsById(groupeId)) {
            throw new NotFoundException("Groupe", groupeId);
        }
        verifierAutoriteGestionMembres(groupeId, acteurId);

        if (acteurId != null && acteurId.equals(membreId)) {
            throw new BusinessException("Vous ne pouvez pas vous retirer vous-même de la tontine");
        }

        GroupeMembre cible = groupeMembreRepository.findByGroupeIdAndMembreId(groupeId, membreId)
                .orElseThrow(() -> new NotFoundException("Membre du groupe", membreId));

        cible.setStatut(StatutMembreGroupe.RADIE);
        cible.setDateFin(LocalDateTime.now());
        groupeMembreRepository.save(cible);
        log.info("Membre {} retiré (RADIE) du groupe {} par {}", membreId, groupeId, acteurId);
    }

    private void verifierAutoriteGestionMembres(UUID groupeId, UUID acteurId) {
        if (acteurId == null) {
            return;
        }
        GroupeMembre acteur = groupeMembreRepository.findByGroupeIdAndMembreId(groupeId, acteurId)
                .orElseThrow(() -> new com.njangi.gouvernance.exception.ForbiddenException(
                        "Accès refusé : vous n'êtes pas membre de cette tontine"));
        if (acteur.getRole() != RoleMembre.PRESIDENT && acteur.getRole() != RoleMembre.CREATEUR) {
            throw new com.njangi.gouvernance.exception.ForbiddenException(
                    "Accès refusé : seul le Président ou le Créateur du groupe peut gérer les rôles et les membres");
        }
    }

    private String genererCodeInvitation(String nom) {
        String base = nom.replaceAll("[^a-zA-Z0-9]", "").toUpperCase(java.util.Locale.ROOT);
        if (base.length() > 6) {
            base = base.substring(0, 6);
        }
        String suffix = UUID.randomUUID().toString().substring(0, 4).toUpperCase(java.util.Locale.ROOT);
        return "NJG-" + base + "-" + suffix;
    }

    private String genererSlugUnique(String nom) {
        String normalized = java.text.Normalizer.normalize(nom == null ? "tontine" : nom, java.text.Normalizer.Form.NFD)
                .replaceAll("\\p{InCombiningDiacriticalMarks}+", "")
                .toLowerCase(java.util.Locale.ROOT)
                .replaceAll("[^a-z0-9]+", "-")
                .replaceAll("^-+|-+$", "");
        if (normalized.isEmpty()) {
            normalized = "tontine";
        }
        if (normalized.length() > 45) {
            normalized = normalized.substring(0, 45).replaceAll("-+$", "");
        }
        String suffix = UUID.randomUUID().toString().substring(0, 4).toLowerCase(java.util.Locale.ROOT);
        return normalized + "-" + suffix;
    }

    public GroupeDto toDto(Groupe g) {
        return new GroupeDto(
                g.getId(),
                g.getNom(),
                g.getDescription(),
                g.getCreateurMembreId(),
                g.getTypeSiege(),
                g.getAdresseSiege(),
                g.getMontantCotisationPrincipale(),
                g.getFrequenceReunion(),
                g.getNombreMembresMax(),
                g.getCodeInvitation(),
                g.getReglementInterieur(),
                g.getStatut(),
                g.isApprobationManuelle(),
                g.getLogoUrl(),
                g.getStatutsTexte(),
                g.getStatutsPdfUrl(),
                g.getReglementPdfUrl(),
                g.getSlug(),
                g.getCreatedAt(),
                g.getUpdatedAt()
        );
    }

    public GroupeMembreDto toMembreDto(GroupeMembre gm) {
        return new GroupeMembreDto(
                gm.getId(),
                gm.getGroupeId(),
                gm.getMembreId(),
                gm.getRole(),
                gm.getStatut(),
                gm.getDateAdhesion(),
                gm.getDateFin()
        );
    }
}
