package com.njangi.gouvernance.service;

import com.njangi.gouvernance.dto.EnvoyerMessageRequest;
import com.njangi.gouvernance.dto.MessageGroupeDto;
import com.njangi.gouvernance.entity.GroupeMembre;
import com.njangi.gouvernance.entity.MessageGroupe;
import com.njangi.gouvernance.entity.RoleMembre;
import com.njangi.gouvernance.entity.StatutMembreGroupe;
import com.njangi.gouvernance.entity.TypeMessageGroupe;
import com.njangi.gouvernance.exception.BusinessException;
import com.njangi.gouvernance.exception.ForbiddenException;
import com.njangi.gouvernance.exception.NotFoundException;
import com.njangi.gouvernance.repository.GroupeMembreRepository;
import com.njangi.gouvernance.repository.GroupeRepository;
import com.njangi.gouvernance.repository.MessageGroupeRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Set;
import java.util.UUID;

/**
 * Service métier du chat de groupe, annonces épinglées et partage de documents (F-14).
 */
@Service
public class ChatGroupeService {

    private static final Set<RoleMembre> ROLES_BUREAU = Set.of(
            RoleMembre.CREATEUR,
            RoleMembre.PRESIDENT,
            RoleMembre.TRESORIER,
            RoleMembre.SECRETAIRE
    );

    private static final Set<RoleMembre> ROLES_EPINGLAGE = Set.of(
            RoleMembre.CREATEUR,
            RoleMembre.PRESIDENT,
            RoleMembre.SECRETAIRE
    );

    private final MessageGroupeRepository messageRepository;
    private final GroupeRepository groupeRepository;
    private final GroupeMembreRepository groupeMembreRepository;
    private final RbacGouvernanceService rbacService;

    public ChatGroupeService(
            MessageGroupeRepository messageRepository,
            GroupeRepository groupeRepository,
            GroupeMembreRepository groupeMembreRepository,
            RbacGouvernanceService rbacService
    ) {
        this.messageRepository = messageRepository;
        this.groupeRepository = groupeRepository;
        this.groupeMembreRepository = groupeMembreRepository;
        this.rbacService = rbacService;
    }

    @Transactional(readOnly = true)
    public List<MessageGroupeDto> listerMessages(UUID groupeId, UUID acteurId, LocalDateTime apres) {
        verifierGroupeExiste(groupeId);
        rbacService.verifierRole(groupeId, acteurId, RoleMembre.values());

        if (apres != null) {
            return messageRepository
                    .findByGroupeIdAndSupprimeFalseAndCreatedAtAfterOrderByCreatedAtAsc(groupeId, apres)
                    .stream()
                    .map(this::toDto)
                    .toList();
        }

        List<MessageGroupe> recentDesc = new ArrayList<>(
                messageRepository.findTop100ByGroupeIdAndSupprimeFalseOrderByCreatedAtDesc(groupeId)
        );
        Collections.reverse(recentDesc);
        return recentDesc.stream().map(this::toDto).toList();
    }

    @Transactional(readOnly = true)
    public List<MessageGroupeDto> listerAnnoncesEpinglees(UUID groupeId, UUID acteurId) {
        verifierGroupeExiste(groupeId);
        rbacService.verifierRole(groupeId, acteurId, RoleMembre.values());

        return messageRepository
                .findByGroupeIdAndEstEpingleTrueAndSupprimeFalseOrderByCreatedAtDesc(groupeId)
                .stream()
                .map(this::toDto)
                .toList();
    }

    @Transactional
    public MessageGroupeDto envoyerMessage(UUID groupeId, UUID acteurId, EnvoyerMessageRequest request) {
        verifierGroupeExiste(groupeId);
        if (acteurId == null) {
            throw new ForbiddenException("Identifiant utilisateur requis pour publier un message.");
        }

        GroupeMembre adhesion = groupeMembreRepository.findByGroupeIdAndMembreId(groupeId, acteurId)
                .orElseThrow(() -> new ForbiddenException("Accès refusé : vous n'êtes pas membre de cette tontine."));

        if (adhesion.getStatut() != StatutMembreGroupe.ACTIF) {
            throw new ForbiddenException("Accès refusé : votre statut dans cette tontine est " + adhesion.getStatut() + ".");
        }

        TypeMessageGroupe type = request.typeMessage() != null ? request.typeMessage() : TypeMessageGroupe.TEXTE;
        boolean souhaiteEpingler = Boolean.TRUE.equals(request.epingle());

        if (type == TypeMessageGroupe.ANNONCE && !ROLES_BUREAU.contains(adhesion.getRole())) {
            throw new ForbiddenException(
                    "Seuls les membres du bureau (Président, Trésorier, Secrétaire, Créateur) peuvent publier une annonce officielle."
            );
        }
        if (souhaiteEpingler && !ROLES_EPINGLAGE.contains(adhesion.getRole())) {
            throw new ForbiddenException("Seuls le Président, le Secrétaire ou le Créateur peuvent épingler un message.");
        }

        String urlSanitisee = validerUrlPieceJointe(request.pieceJointeUrl());
        if (urlSanitisee != null && type == TypeMessageGroupe.TEXTE) {
            type = TypeMessageGroupe.DOCUMENT;
        }

        MessageGroupe entity = new MessageGroupe();
        entity.setGroupeId(groupeId);
        entity.setAuteurId(acteurId);
        entity.setAuteurNom(
                request.auteurNom() != null && !request.auteurNom().isBlank()
                        ? request.auteurNom().trim()
                        : "Membre Njangi"
        );
        entity.setAuteurRole(adhesion.getRole());
        entity.setTypeMessage(type);
        entity.setContenu(request.contenu().trim());
        entity.setPieceJointeUrl(urlSanitisee);
        entity.setPieceJointeNom(
                request.pieceJointeNom() != null && !request.pieceJointeNom().isBlank()
                        ? request.pieceJointeNom().trim()
                        : null
        );
        entity.setEstEpingle(souhaiteEpingler);
        entity.setSupprime(false);

        return toDto(messageRepository.save(entity));
    }

    @Transactional
    public MessageGroupeDto basculerEpingle(UUID groupeId, UUID messageId, UUID acteurId) {
        verifierGroupeExiste(groupeId);
        rbacService.verifierRole(groupeId, acteurId, RoleMembre.PRESIDENT, RoleMembre.CREATEUR, RoleMembre.SECRETAIRE);

        MessageGroupe msg = messageRepository.findById(messageId)
                .filter(m -> m.getGroupeId().equals(groupeId) && !m.isSupprime())
                .orElseThrow(() -> new NotFoundException("MessageGroupe", messageId));

        msg.setEstEpingle(!msg.isEstEpingle());
        return toDto(messageRepository.save(msg));
    }

    @Transactional
    public void supprimerMessage(UUID groupeId, UUID messageId, UUID acteurId) {
        verifierGroupeExiste(groupeId);
        if (acteurId == null) {
            throw new ForbiddenException("Identifiant utilisateur requis.");
        }

        MessageGroupe msg = messageRepository.findById(messageId)
                .filter(m -> m.getGroupeId().equals(groupeId) && !m.isSupprime())
                .orElseThrow(() -> new NotFoundException("MessageGroupe", messageId));

        boolean estAuteur = acteurId.equals(msg.getAuteurId());
        if (!estAuteur) {
            rbacService.verifierRole(groupeId, acteurId, RoleMembre.PRESIDENT, RoleMembre.CREATEUR);
        }

        msg.setSupprime(true);
        msg.setEstEpingle(false);
        messageRepository.save(msg);
    }

    private void verifierGroupeExiste(UUID groupeId) {
        if (!groupeRepository.existsById(groupeId)) {
            throw new NotFoundException("Groupe", groupeId);
        }
    }

    private String validerUrlPieceJointe(String url) {
        if (url == null || url.isBlank()) {
            return null;
        }
        String trimmed = url.trim();
        if (trimmed.startsWith("https://") || trimmed.startsWith("http://") || trimmed.startsWith("/api/")) {
            return trimmed;
        }
        throw new BusinessException("L'URL du document partagé doit commencer par https://, http:// ou /api/.");
    }

    private MessageGroupeDto toDto(MessageGroupe m) {
        return new MessageGroupeDto(
                m.getId(),
                m.getGroupeId(),
                m.getAuteurId(),
                m.getAuteurNom(),
                m.getAuteurRole(),
                m.getTypeMessage(),
                m.getContenu(),
                m.getPieceJointeUrl(),
                m.getPieceJointeNom(),
                m.isEstEpingle(),
                m.getCreatedAt()
        );
    }
}
