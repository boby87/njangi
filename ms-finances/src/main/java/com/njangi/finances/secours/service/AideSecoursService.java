package com.njangi.finances.secours.service;

import com.njangi.finances.cotisation.entity.CategorieCotisation;
import com.njangi.finances.cotisation.entity.Cotisation;
import com.njangi.finances.cotisation.entity.TypeCotisation;
import com.njangi.finances.cotisation.repository.CotisationRepository;
import com.njangi.finances.cotisation.repository.TypeCotisationRepository;
import com.njangi.finances.event.FinancesEventPublisher;
import com.njangi.finances.exception.BusinessException;
import com.njangi.finances.exception.NotFoundException;
import com.njangi.finances.secours.dto.AideSecoursDtos.*;
import com.njangi.finances.secours.entity.AideSecours;
import com.njangi.finances.secours.entity.StatutAideSecours;
import com.njangi.finances.secours.repository.AideSecoursRepository;
import com.njangi.finances.security.FinancesRbacService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.*;

@Service
public class AideSecoursService {

    private static final Logger log = LoggerFactory.getLogger(AideSecoursService.class);

    private final AideSecoursRepository aideRepository;
    private final CotisationRepository cotisationRepository;
    private final TypeCotisationRepository typeCotisationRepository;
    private final FinancesRbacService rbacService;
    private final FinancesEventPublisher eventPublisher;

    public AideSecoursService(
            AideSecoursRepository aideRepository,
            CotisationRepository cotisationRepository,
            TypeCotisationRepository typeCotisationRepository,
            FinancesRbacService rbacService,
            FinancesEventPublisher eventPublisher
    ) {
        this.aideRepository = aideRepository;
        this.cotisationRepository = cotisationRepository;
        this.typeCotisationRepository = typeCotisationRepository;
        this.rbacService = rbacService;
        this.eventPublisher = eventPublisher;
    }

    @Transactional(readOnly = true)
    public BilanCaisseSecoursDto obtenirBilanSecours(UUID groupeId) {
        Set<UUID> typesSecoursIds = new HashSet<>();
        for (TypeCotisation tc : typeCotisationRepository.findByGroupeId(groupeId)) {
            if (tc.getCategorie() == CategorieCotisation.SECOURS_DECES) {
                typesSecoursIds.add(tc.getId());
            }
        }

        BigDecimal totalCollecte = BigDecimal.ZERO;
        if (!typesSecoursIds.isEmpty()) {
            for (Cotisation c : cotisationRepository.findByGroupeId(groupeId)) {
                if (typesSecoursIds.contains(c.getTypeCotisationId()) && c.getMontantPaye() != null) {
                    totalCollecte = totalCollecte.add(c.getMontantPaye());
                }
            }
        }

        List<AideSecours> aides = aideRepository.findByGroupeIdOrderByCreatedAtDesc(groupeId);
        BigDecimal totalVerse = BigDecimal.ZERO;
        BigDecimal totalEnAttente = BigDecimal.ZERO;
        int nbDemandes = 0;
        int nbApprouvees = 0;
        int nbVersees = 0;

        List<AideSecoursDto> dtos = new ArrayList<>(aides.size());
        for (AideSecours a : aides) {
            dtos.add(toDto(a));
            if (a.getStatut() == StatutAideSecours.VERSEE) {
                BigDecimal m = a.getMontantAccordeXaf() != null ? a.getMontantAccordeXaf() : a.getMontantDemandeXaf();
                totalVerse = totalVerse.add(m);
                nbVersees++;
            } else if (a.getStatut() == StatutAideSecours.DEMANDEE) {
                totalEnAttente = totalEnAttente.add(a.getMontantDemandeXaf());
                nbDemandes++;
            } else if (a.getStatut() == StatutAideSecours.APPROUVEE) {
                BigDecimal m = a.getMontantAccordeXaf() != null ? a.getMontantAccordeXaf() : a.getMontantDemandeXaf();
                totalEnAttente = totalEnAttente.add(m);
                nbApprouvees++;
            }
        }

        BigDecimal soldeDisponible = totalCollecte.subtract(totalVerse).setScale(0, RoundingMode.HALF_UP);

        return new BilanCaisseSecoursDto(
                groupeId,
                totalCollecte.setScale(0, RoundingMode.HALF_UP),
                totalVerse.setScale(0, RoundingMode.HALF_UP),
                totalEnAttente.setScale(0, RoundingMode.HALF_UP),
                soldeDisponible,
                nbDemandes,
                nbApprouvees,
                nbVersees,
                dtos
        );
    }

    @Transactional(readOnly = true)
    public AideSecoursDto obtenirParId(UUID aideId) {
        AideSecours entity = aideRepository.findById(aideId)
                .orElseThrow(() -> new NotFoundException("Demande d'aide secours introuvable : " + aideId));
        return toDto(entity);
    }

    @Transactional
    public AideSecoursDto demanderAide(DemanderAideSecoursRequest request, UUID acteurId) {
        BigDecimal montant = request.montantDemandeXaf().setScale(0, RoundingMode.HALF_UP);

        AideSecours aide = new AideSecours();
        aide.setGroupeId(request.groupeId());
        aide.setSessionId(request.sessionId());
        aide.setBeneficiaireId(request.beneficiaireId());
        aide.setBeneficiaireNom(request.beneficiaireNom().trim());
        aide.setTypeEvenement(request.typeEvenement());
        aide.setDescription(trimOrNull(request.description()));
        aide.setMontantDemandeXaf(montant);
        aide.setStatut(StatutAideSecours.DEMANDEE);
        aide.setJustificatifUrl(trimOrNull(request.justificatifUrl()));
        aide.setDateEvenement(request.dateEvenement() != null ? request.dateEvenement() : LocalDate.now());
        aide.setDemandeeParId(acteurId != null ? acteurId : request.beneficiaireId());

        AideSecours saved = aideRepository.save(aide);
        if (eventPublisher != null) {
            eventPublisher.publierAideSecours(
                    FinancesEventPublisher.EVENT_AIDE_SECOURS_DEMANDEE,
                    saved.getId(),
                    saved.getGroupeId(),
                    saved.getBeneficiaireId(),
                    saved.getBeneficiaireNom(),
                    saved.getTypeEvenement().name(),
                    montant,
                    null
            );
        }
        log.info("[SECOURS] Nouvelle demande d'aide : id={}, groupe={}, beneficiaire={}, type={}, montant={} XAF",
                saved.getId(), saved.getGroupeId(), saved.getBeneficiaireNom(), saved.getTypeEvenement(), montant);
        return toDto(saved);
    }

    @Transactional
    public AideSecoursDto deciderAide(UUID aideId, DeciderAideSecoursRequest request, UUID acteurId) {
        AideSecours aide = aideRepository.findById(aideId)
                .orElseThrow(() -> new NotFoundException("Demande d'aide secours introuvable : " + aideId));

        rbacService.verifierRole(aide.getGroupeId(), acteurId, "PRESIDENT", "TRESORIER", "CREATEUR");

        if (aide.getStatut() != StatutAideSecours.DEMANDEE) {
            throw new BusinessException("Seule une demande en attente peut être approuvée ou rejetée (statut actuel : " + aide.getStatut() + ").");
        }

        if (request.approuvee()) {
            BigDecimal accorde = request.montantAccordeXaf() != null
                    ? request.montantAccordeXaf().setScale(0, RoundingMode.HALF_UP)
                    : aide.getMontantDemandeXaf();
            aide.setMontantAccordeXaf(accorde);
            aide.setStatut(StatutAideSecours.APPROUVEE);
            aide.setApprouveeParId(acteurId);
            aide.setDateApprobation(LocalDateTime.now());
            aide.setMotifDecision(trimOrNull(request.motifDecision()));
        } else {
            aide.setStatut(StatutAideSecours.REJETEE);
            aide.setApprouveeParId(acteurId);
            aide.setDateApprobation(LocalDateTime.now());
            aide.setMotifDecision(
                    request.motifDecision() != null && !request.motifDecision().isBlank()
                            ? request.motifDecision().trim()
                            : "Demande non retenue par le bureau"
            );
        }

        AideSecours saved = aideRepository.save(aide);
        if (eventPublisher != null) {
            String evt = request.approuvee()
                    ? FinancesEventPublisher.EVENT_AIDE_SECOURS_APPROUVEE
                    : FinancesEventPublisher.EVENT_AIDE_SECOURS_REJETEE;
            BigDecimal montantEvt = saved.getMontantAccordeXaf() != null ? saved.getMontantAccordeXaf() : saved.getMontantDemandeXaf();
            eventPublisher.publierAideSecours(
                    evt,
                    saved.getId(),
                    saved.getGroupeId(),
                    saved.getBeneficiaireId(),
                    saved.getBeneficiaireNom(),
                    saved.getTypeEvenement().name(),
                    montantEvt,
                    null
            );
        }
        return toDto(saved);
    }

    @Transactional
    public AideSecoursDto verserAide(UUID aideId, VerserAideSecoursRequest request, UUID acteurId) {
        AideSecours aide = aideRepository.findById(aideId)
                .orElseThrow(() -> new NotFoundException("Demande d'aide secours introuvable : " + aideId));

        rbacService.verifierRole(aide.getGroupeId(), acteurId, "TRESORIER", "PRESIDENT", "CREATEUR");

        if (aide.getStatut() == StatutAideSecours.VERSEE) {
            throw new BusinessException("Cette aide secours a déjà été décaissée.");
        }
        if (aide.getStatut() == StatutAideSecours.REJETEE) {
            throw new BusinessException("Impossible de décaisser une demande qui a été rejetée.");
        }

        BigDecimal montantVerse = request.montantVerseXaf() != null
                ? request.montantVerseXaf().setScale(0, RoundingMode.HALF_UP)
                : (aide.getMontantAccordeXaf() != null ? aide.getMontantAccordeXaf() : aide.getMontantDemandeXaf());

        String mode = request.modeVersement().trim().toUpperCase(Locale.ROOT);
        String ref = (request.referenceVersement() != null && !request.referenceVersement().isBlank())
                ? request.referenceVersement().trim()
                : "SEC-" + aide.getId().toString().substring(0, 8).toUpperCase(Locale.ROOT);

        aide.setMontantAccordeXaf(montantVerse);
        aide.setStatut(StatutAideSecours.VERSEE);
        aide.setModeVersement(mode);
        aide.setReferenceVersement(ref);
        aide.setVerseeParId(acteurId);
        aide.setDateVersement(LocalDateTime.now());
        if (aide.getDateApprobation() == null) {
            aide.setDateApprobation(LocalDateTime.now());
            aide.setApprouveeParId(acteurId);
        }
        if (request.commentaire() != null && !request.commentaire().isBlank()) {
            aide.setMotifDecision(request.commentaire().trim());
        }

        AideSecours saved = aideRepository.save(aide);
        if (eventPublisher != null) {
            eventPublisher.publierAideSecours(
                    FinancesEventPublisher.EVENT_AIDE_SECOURS_VERSEE,
                    saved.getId(),
                    saved.getGroupeId(),
                    saved.getBeneficiaireId(),
                    saved.getBeneficiaireNom(),
                    saved.getTypeEvenement().name(),
                    montantVerse,
                    ref
            );
        }
        log.info("[SECOURS] Aide décaissée : id={}, beneficiaire={}, montant={} XAF, mode={}, ref={}",
                saved.getId(), saved.getBeneficiaireNom(), montantVerse, mode, ref);
        return toDto(saved);
    }

    private AideSecoursDto toDto(AideSecours a) {
        return new AideSecoursDto(
                a.getId(),
                a.getGroupeId(),
                a.getSessionId(),
                a.getBeneficiaireId(),
                a.getBeneficiaireNom(),
                a.getTypeEvenement(),
                a.getTypeEvenement().getLibelle(),
                a.getDescription(),
                a.getMontantDemandeXaf(),
                a.getMontantAccordeXaf(),
                a.getStatut(),
                a.getJustificatifUrl(),
                a.getModeVersement(),
                a.getReferenceVersement(),
                a.getMotifDecision(),
                a.getDateEvenement(),
                a.getDateApprobation(),
                a.getDateVersement(),
                a.getCreatedAt()
        );
    }

    private String trimOrNull(String value) {
        if (value == null || value.isBlank()) {
            return null;
        }
        return value.trim();
    }
}
