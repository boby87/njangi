package com.njangi.finances.cotisation.service;

import com.njangi.finances.cotisation.dto.*;
import com.njangi.finances.cotisation.entity.PotSession;
import com.njangi.finances.cotisation.entity.StatutPot;
import com.njangi.finances.cotisation.repository.PotSessionRepository;
import com.njangi.finances.event.FinancesEventPublisher;
import com.njangi.finances.exception.BusinessException;
import com.njangi.finances.exception.ForbiddenException;
import com.njangi.finances.exception.NotFoundException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.security.SecureRandom;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;
import java.util.UUID;

@Service
@Transactional
public class PotSessionService {

    private static final Logger log = LoggerFactory.getLogger(PotSessionService.class);

    private final PotSessionRepository potSessionRepository;
    private final FinancesEventPublisher eventPublisher;
    private final SecureRandom secureRandom = new SecureRandom();

    public PotSessionService(PotSessionRepository potSessionRepository,
                             FinancesEventPublisher eventPublisher) {
        this.potSessionRepository = potSessionRepository;
        this.eventPublisher = eventPublisher;
    }

    public List<PotSessionDto> planifierTourPot(PlanifierTourPotRequest request) {
        List<PotSession> tours = new ArrayList<>();
        List<UUID> beneficiaires = request.ordreBeneficiaires();

        for (int i = 0; i < beneficiaires.size(); i++) {
            UUID membreId = beneficiaires.get(i);
            int ordre = i + 1;

            PotSession pot = new PotSession(
                    null,
                    request.groupeId(),
                    request.sessionTontineId(),
                    null,
                    membreId,
                    ordre,
                    request.montantParTour(),
                    request.montantParTour(),
                    StatutPot.PLANIFIE
            );
            tours.add(potSessionRepository.save(pot));
        }

        log.info("{} tours de pot planifiés pour la session {}", tours.size(), request.sessionTontineId());
        return tours.stream().map(this::toDto).toList();
    }

    public PotSessionDto attribuerPot(UUID potSessionId, AttribuerPotRequest request) {
        PotSession pot = potSessionRepository.findById(potSessionId)
                .orElseThrow(() -> new NotFoundException("Tour de pot non trouvé : " + potSessionId));

        if (pot.getStatut() == StatutPot.DECAISSE) {
            throw new BusinessException("Ce pot a deja ete decaisse");
        }

        pot.setReunionId(request.reunionId());
        if (request.montantAjuste() != null) {
            pot.setMontantNet(request.montantAjuste());
        }
        pot.setStatut(StatutPot.ATTRIBUE);
        pot.setDateAttribution(LocalDateTime.now());

        PotSession updated = potSessionRepository.save(pot);
        eventPublisher.publierPotAttribue(
                updated.getId(),
                updated.getGroupeId(),
                updated.getSessionTontineId(),
                updated.getReunionId(),
                updated.getMembreBeneficiaireId(),
                updated.getMontantTotal(),
                updated.getMontantNet()
        );

        log.info("Pot {} attribué au membre {} pour la réunion {}",
                potSessionId, updated.getMembreBeneficiaireId(), request.reunionId());
        return toDto(updated);
    }

    public PotSessionDto decaisserPot(UUID potSessionId, DecaisserPotRequest request) {
        PotSession pot = potSessionRepository.findById(potSessionId)
                .orElseThrow(() -> new NotFoundException("Tour de pot non trouvé : " + potSessionId));

        if (pot.getStatut() == StatutPot.DECAISSE) {
            throw new BusinessException("Ce pot a deja ete decaisse");
        }

        BigDecimal frais = request.fraisGestion() != null ? request.fraisGestion() : BigDecimal.ZERO;
        if (frais.compareTo(BigDecimal.ZERO) < 0) {
            throw new BusinessException("Les frais de gestion ne peuvent pas être négatifs.");
        }
        if (pot.getMontantTotal() != null && frais.compareTo(pot.getMontantTotal()) > 0) {
            throw new BusinessException("Les frais de gestion dépassent le montant total du pot.");
        }

        pot.setFraisGestion(frais);
        pot.setModeVersement(request.modeVersement());
        pot.setReferencePaiement(request.referencePaiement());
        if (request.montantNet() != null) {
            pot.setMontantNet(request.montantNet());
        } else if (pot.getMontantTotal() != null) {
            pot.setMontantNet(pot.getMontantTotal().subtract(frais));
        }
        pot.setStatut(StatutPot.DECAISSE);
        pot.setDateVersement(LocalDateTime.now());

        PotSession updated = potSessionRepository.save(pot);
        eventPublisher.publierPotVerse(
                updated.getId(),
                updated.getGroupeId(),
                updated.getSessionTontineId(),
                updated.getReunionId(),
                updated.getMembreBeneficiaireId(),
                updated.getMontantNet(),
                updated.getModeVersement(),
                updated.getReferencePaiement()
        );

        log.info("Pot {} décaissé avec succès : bénéficiaire={}, mode={}, net={}, frais={}",
                potSessionId, updated.getMembreBeneficiaireId(), request.modeVersement(),
                updated.getMontantNet(), updated.getFraisGestion());
        return toDto(updated);
    }

    /**
     * Accusé de réception explicite par le bénéficiaire après décaissement du pot (F-10).
     */
    public PotSessionDto confirmerReceptionPot(UUID potSessionId, UUID acteurId, ConfirmerReceptionPotRequest request) {
        PotSession pot = potSessionRepository.findById(potSessionId)
                .orElseThrow(() -> new NotFoundException("Tour de pot non trouvé : " + potSessionId));

        if (pot.getStatut() != StatutPot.DECAISSE) {
            throw new BusinessException("L'accusé de réception n'est possible qu'après décaissement du pot.");
        }
        if (acteurId != null && !pot.getMembreBeneficiaireId().equals(acteurId)) {
            throw new ForbiddenException("Seul le bénéficiaire du pot peut confirmer l'accusé de réception.");
        }
        if (pot.isAccuseReceptionConfirme()) {
            throw new BusinessException("La réception de ce pot a déjà été confirmée.");
        }

        String commentaire = request != null && request.commentaire() != null
                ? request.commentaire().trim()
                : "Réception confirmée par le bénéficiaire";

        pot.setAccuseReceptionConfirme(true);
        pot.setDateAccuseReception(LocalDateTime.now());
        pot.setCommentaireReception(commentaire);

        PotSession updated = potSessionRepository.save(pot);
        eventPublisher.publierPotAccuseReception(
                updated.getId(),
                updated.getGroupeId(),
                updated.getSessionTontineId(),
                updated.getMembreBeneficiaireId(),
                updated.getMontantNet(),
                commentaire
        );

        log.info("Accusé de réception confirmé pour pot={} par bénéficiaire={}", potSessionId, updated.getMembreBeneficiaireId());
        return toDto(updated);
    }

    /**
     * Tirage au sort cryptographique (SecureRandom) de l'ordre des tours encore PLANIFIE d'une session (F-06).
     * Les tours déjà ATTRIBUE ou DECAISSE conservent leur rang intact.
     */
    public List<PotSessionDto> tirerAuSortTours(UUID sessionTontineId, UUID acteurId) {
        List<PotSession> tous = potSessionRepository.findBySessionTontineIdOrderByOrdrePassageAsc(sessionTontineId);
        if (tous.isEmpty()) {
            throw new NotFoundException("Aucun tour de pot planifié pour la session : " + sessionTontineId);
        }

        List<PotSession> verrouilles = new ArrayList<>();
        List<PotSession> planifies = new ArrayList<>();
        for (PotSession p : tous) {
            if (p.getStatut() == StatutPot.PLANIFIE) {
                planifies.add(p);
            } else {
                verrouilles.add(p);
            }
        }

        if (planifies.size() < 2) {
            throw new BusinessException("Au moins 2 tours au statut PLANIFIE sont requis pour effectuer un tirage au sort.");
        }

        List<Integer> rangsDisponibles = planifies.stream()
                .map(PotSession::getOrdrePassage)
                .sorted()
                .toList();

        Collections.shuffle(planifies, secureRandom);

        for (int i = 0; i < planifies.size(); i++) {
            PotSession pot = planifies.get(i);
            pot.setOrdrePassage(rangsDisponibles.get(i));
            pot.setModeOrdre("TIRAGE_AU_SORT");
            potSessionRepository.save(pot);
        }

        UUID groupeId = tous.get(0).getGroupeId();
        eventPublisher.publierPotOrdreModifie(
                groupeId,
                sessionTontineId,
                acteurId,
                "TIRAGE_AU_SORT",
                planifies.size() + " tours mélangés par tirage cryptographique SecureRandom"
        );

        List<PotSession> resultat = new ArrayList<>(verrouilles);
        resultat.addAll(planifies);
        resultat.sort(Comparator.comparingInt(PotSession::getOrdrePassage));

        log.info("Tirage au sort cryptographique effectué sur {} tours de la session {}", planifies.size(), sessionTontineId);
        return resultat.stream().map(this::toDto).toList();
    }

    /**
     * Échange de tour de passage entre deux tours PLANIFIE d'une même session (urgence familiale, accord mutuel — F-06).
     */
    public List<PotSessionDto> echangerTours(EchangerToursPotRequest request, UUID acteurId) {
        if (request.potSessionIdA().equals(request.potSessionIdB())) {
            throw new BusinessException("Veuillez sélectionner deux tours distincts à échanger.");
        }

        PotSession potA = potSessionRepository.findById(request.potSessionIdA())
                .orElseThrow(() -> new NotFoundException("Tour de pot A non trouvé : " + request.potSessionIdA()));
        PotSession potB = potSessionRepository.findById(request.potSessionIdB())
                .orElseThrow(() -> new NotFoundException("Tour de pot B non trouvé : " + request.potSessionIdB()));

        if (!potA.getSessionTontineId().equals(potB.getSessionTontineId())
                || !potA.getGroupeId().equals(potB.getGroupeId())) {
            throw new BusinessException("Les deux tours doivent appartenir à la même session de tontine.");
        }

        if (potA.getStatut() != StatutPot.PLANIFIE || potB.getStatut() != StatutPot.PLANIFIE) {
            throw new BusinessException("Seuls les tours au statut PLANIFIE peuvent être échangés.");
        }

        int ordreA = potA.getOrdrePassage();
        int ordreB = potB.getOrdrePassage();
        potA.setOrdrePassage(ordreB);
        potB.setOrdrePassage(ordreA);
        potA.setModeOrdre("ECHANGE");
        potB.setModeOrdre("ECHANGE");

        PotSession savedA = potSessionRepository.save(potA);
        PotSession savedB = potSessionRepository.save(potB);

        String motif = request.motif() != null && !request.motif().isBlank() ? request.motif().trim() : "Accord mutuel";
        eventPublisher.publierPotOrdreModifie(
                potA.getGroupeId(),
                potA.getSessionTontineId(),
                acteurId,
                "ECHANGE",
                "Échange rang #" + ordreA + " <-> #" + ordreB + " (" + motif + ")"
        );

        log.info("Échange de tours effectué : potA={} (#{} -> #{}), potB={} (#{} -> #{})",
                potA.getId(), ordreA, ordreB, potB.getId(), ordreB, ordreA);
        return List.of(toDto(savedA), toDto(savedB));
    }

    @Transactional(readOnly = true)
    public List<PotSessionDto> obtenirPotsParSession(UUID sessionTontineId) {
        return potSessionRepository.findBySessionTontineIdOrderByOrdrePassageAsc(sessionTontineId)
                .stream()
                .map(this::toDto)
                .toList();
    }

    @Transactional(readOnly = true)
    public List<PotSessionDto> obtenirPotsParGroupe(UUID groupeId) {
        return potSessionRepository.findByGroupeId(groupeId)
                .stream()
                .map(this::toDto)
                .toList();
    }

    @Transactional(readOnly = true)
    public List<PotSessionDto> obtenirPotsParMembre(UUID membreId) {
        return potSessionRepository.findByMembreBeneficiaireId(membreId)
                .stream()
                .map(this::toDto)
                .toList();
    }

    @Transactional(readOnly = true)
    public PotSessionDto obtenirParId(UUID id) {
        PotSession entity = potSessionRepository.findById(id)
                .orElseThrow(() -> new NotFoundException("Tour de pot non trouvé : " + id));
        return toDto(entity);
    }

    public PotSessionDto toDto(PotSession entity) {
        return new PotSessionDto(
                entity.getId(),
                entity.getGroupeId(),
                entity.getSessionTontineId(),
                entity.getReunionId(),
                entity.getMembreBeneficiaireId(),
                entity.getOrdrePassage(),
                entity.getMontantTotal(),
                entity.getMontantNet(),
                entity.getFraisGestion(),
                entity.getStatut(),
                entity.getModeVersement(),
                entity.getReferencePaiement(),
                entity.isAccuseReceptionConfirme(),
                entity.getDateAccuseReception(),
                entity.getCommentaireReception(),
                entity.getModeOrdre(),
                entity.getDateAttribution(),
                entity.getDateVersement(),
                entity.getCreatedAt()
        );
    }
}
