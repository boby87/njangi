package com.njangi.finances.cotisation.service;

import com.njangi.finances.cotisation.dto.ContribuerEvenementRequest;
import com.njangi.finances.cotisation.dto.CotisationDto;
import com.njangi.finances.cotisation.dto.CreateCotisationRequest;
import com.njangi.finances.cotisation.dto.GenererCotisationsReunionRequest;
import com.njangi.finances.cotisation.dto.MettreAJourPaiementCotisationRequest;
import com.njangi.finances.cotisation.entity.CategorieCotisation;
import com.njangi.finances.cotisation.entity.Cotisation;
import com.njangi.finances.cotisation.entity.StatutCotisation;
import com.njangi.finances.cotisation.entity.TypeCotisation;
import com.njangi.finances.cotisation.repository.CotisationRepository;
import com.njangi.finances.cotisation.repository.TypeCotisationRepository;
import com.njangi.finances.event.FinancesEventPublisher;
import com.njangi.finances.exception.BusinessException;
import com.njangi.finances.exception.NotFoundException;
import com.njangi.finances.njangiv2.entity.PartMembre;
import com.njangi.finances.njangiv2.repository.PartMembreRepository;
import com.njangi.finances.penalite.service.PenaliteService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

@Service
@Transactional
public class CotisationService {

    private static final Logger log = LoggerFactory.getLogger(CotisationService.class);

    private final CotisationRepository cotisationRepository;
    private final TypeCotisationRepository typeCotisationRepository;
    private final PenaliteService penaliteService;
    private final FinancesEventPublisher eventPublisher;
    private final PartMembreRepository partMembreRepository;

    public CotisationService(CotisationRepository cotisationRepository,
                             TypeCotisationRepository typeCotisationRepository,
                             PenaliteService penaliteService,
                             FinancesEventPublisher eventPublisher) {
        this(cotisationRepository, typeCotisationRepository, penaliteService, eventPublisher, null);
    }

    @Autowired
    public CotisationService(CotisationRepository cotisationRepository,
                             TypeCotisationRepository typeCotisationRepository,
                             PenaliteService penaliteService,
                             FinancesEventPublisher eventPublisher,
                             PartMembreRepository partMembreRepository) {
        this.cotisationRepository = cotisationRepository;
        this.typeCotisationRepository = typeCotisationRepository;
        this.penaliteService = penaliteService;
        this.eventPublisher = eventPublisher;
        this.partMembreRepository = partMembreRepository;
    }

    public CotisationDto creerCotisation(CreateCotisationRequest request) {
        TypeCotisation type = typeCotisationRepository.findById(request.typeCotisationId())
                .orElseThrow(() -> new NotFoundException("Type de cotisation non trouvé : " + request.typeCotisationId()));

        Cotisation cotisation = new Cotisation(
                null,
                request.groupeId(),
                request.membreId(),
                type.getId(),
                request.reunionId() != null ? request.reunionId() : UUID.randomUUID(),
                request.montantDu(),
                BigDecimal.ZERO,
                StatutCotisation.EN_ATTENTE,
                request.dateLimitePaiement()
        );

        Cotisation saved = cotisationRepository.save(cotisation);
        eventPublisher.publierCotisationCreee(saved.getId(), saved.getMembreId(), saved.getGroupeId(),
                saved.getReunionId(), saved.getMontantDu());
        log.info("Cotisation créée : id={}, membreId={}, montant={}", saved.getId(), saved.getMembreId(), saved.getMontantDu());
        return toDto(saved);
    }

    /**
     * Enregistre une contribution volontaire à une cotisation événementielle à montant libre (mariage, deuil, maladie — F-12).
     */
    public CotisationDto contribuerEvenementielle(ContribuerEvenementRequest request, UUID acteurId) {
        TypeCotisation type = typeCotisationRepository.findById(request.typeCotisationId())
                .orElseThrow(() -> new NotFoundException("Type de cotisation événementielle non trouvé : " + request.typeCotisationId()));

        if (!type.getGroupeId().equals(request.groupeId())) {
            throw new BusinessException("Ce type de cotisation n'appartient pas au groupe spécifié.");
        }
        if (!"ACTIF".equalsIgnoreCase(type.getStatut())) {
            throw new BusinessException("Cette collecte événementielle n'est plus active.");
        }
        if (type.getCategorie() != CategorieCotisation.EVENEMENTIELLE && !type.isEstMontantLibre()) {
            throw new BusinessException("Ce type de cotisation n'accepte pas les montants libres.");
        }
        if (request.montantLibre() == null || request.montantLibre().compareTo(BigDecimal.ZERO) <= 0) {
            throw new BusinessException("Le montant de la contribution libre doit être strictement positif.");
        }
        if (type.getMontantMinimum() != null && request.montantLibre().compareTo(type.getMontantMinimum()) < 0) {
            throw new BusinessException("Le montant minimum requis pour cette collecte est de "
                    + type.getMontantMinimum().toPlainString() + " XAF.");
        }

        UUID membreEffectif = request.membreId() != null ? request.membreId() : acteurId;
        if (membreEffectif == null) {
            throw new BusinessException("L'identifiant du membre contributeur est obligatoire.");
        }

        Cotisation cotisation = new Cotisation(
                null,
                request.groupeId(),
                membreEffectif,
                type.getId(),
                request.reunionId() != null ? request.reunionId() : UUID.randomUUID(),
                request.montantLibre(),
                BigDecimal.ZERO,
                StatutCotisation.EN_ATTENTE,
                type.getDateEvenement()
        );

        Cotisation saved = cotisationRepository.save(cotisation);
        eventPublisher.publierCotisationCreee(saved.getId(), saved.getMembreId(), saved.getGroupeId(),
                saved.getReunionId(), saved.getMontantDu());
        log.info("Contribution événementielle libre enregistrée : id={}, type='{}', membre={}, montant={} XAF",
                saved.getId(), type.getLibelle(), membreEffectif, saved.getMontantDu());
        return toDto(saved);
    }

    public List<CotisationDto> genererCotisationsPourReunion(GenererCotisationsReunionRequest request) {
        List<TypeCotisation> typesObligatoires = typeCotisationRepository
                .findByGroupeIdAndEstObligatoireTrueAndStatut(request.groupeId(), "ACTIF");

        // F-27 : Charger les parts multiples / demi-parts du groupe (par défaut 1 part par membre)
        Map<UUID, BigDecimal> partsParMembre = new HashMap<>();
        if (partMembreRepository != null) {
            for (PartMembre pm : partMembreRepository.findByGroupeIdOrderByMembreNomAsc(request.groupeId())) {
                if (pm.getMembreId() != null && pm.getNombreParts() != null
                        && pm.getNombreParts().compareTo(BigDecimal.ZERO) > 0) {
                    partsParMembre.put(pm.getMembreId(), pm.getNombreParts());
                }
            }
        }

        List<Cotisation> cotisationsCreees = new ArrayList<>();

        for (UUID membreId : request.membreIds()) {
            BigDecimal nombreParts = partsParMembre.getOrDefault(membreId, BigDecimal.ONE);
            for (TypeCotisation type : typesObligatoires) {
                Optional<Cotisation> existante = cotisationRepository
                        .findByReunionIdAndMembreIdAndTypeCotisationId(request.reunionId(), membreId, type.getId());

                if (existante.isEmpty()) {
                    // Les parts multiples / demi-parts s'appliquent au Pot Rotatif principal (F-27)
                    boolean appliquerParts = type.isEstRotatif()
                            || type.getCategorie() == CategorieCotisation.ROTATIVE_POT;
                    BigDecimal montantEffectif = appliquerParts
                            ? type.getMontant().multiply(nombreParts).setScale(0, RoundingMode.HALF_UP)
                            : type.getMontant();

                    Cotisation cotisation = new Cotisation(
                            null,
                            request.groupeId(),
                            membreId,
                            type.getId(),
                            request.reunionId(),
                            montantEffectif,
                            BigDecimal.ZERO,
                            StatutCotisation.EN_ATTENTE,
                            request.dateLimitePaiement()
                    );
                    Cotisation saved = cotisationRepository.save(cotisation);
                    cotisationsCreees.add(saved);
                    eventPublisher.publierCotisationCreee(saved.getId(), membreId, request.groupeId(),
                            request.reunionId(), montantEffectif);
                }
            }
        }

        log.info("{} cotisations générées pour la réunion {} du groupe {}",
                cotisationsCreees.size(), request.reunionId(), request.groupeId());
        return cotisationsCreees.stream().map(this::toDto).toList();
    }

    public CotisationDto enregistrerPaiement(UUID cotisationId, MettreAJourPaiementCotisationRequest request) {
        Cotisation cotisation = cotisationRepository.findById(cotisationId)
                .orElseThrow(() -> new NotFoundException("Cotisation non trouvée : " + cotisationId));
        return appliquerPaiementSurEntite(cotisation, request.montantVerse());
    }

    /**
     * Met à jour atomiquement la cotisation dans la même transaction ACID que la validation du paiement.
     * Si la cotisation n'existe pas en base, retourne Optional.empty() sans bloquer la validation du paiement.
     */
    public Optional<CotisationDto> appliquerPaiementSiExistante(UUID cotisationId, BigDecimal montantVerse) {
        if (cotisationId == null || montantVerse == null) {
            return Optional.empty();
        }
        Optional<Cotisation> cotisationOpt = cotisationRepository.findById(cotisationId);
        if (cotisationOpt.isEmpty()) {
            log.debug("Aucune cotisation trouvée en base pour cotisationId={} lors de la validation du paiement", cotisationId);
            return Optional.empty();
        }
        return Optional.of(appliquerPaiementSurEntite(cotisationOpt.get(), montantVerse));
    }

    private CotisationDto appliquerPaiementSurEntite(Cotisation cotisation, BigDecimal montantVerse) {
        BigDecimal nouveauMontantPaye = cotisation.getMontantPaye().add(montantVerse);
        cotisation.setMontantPaye(nouveauMontantPaye);

        boolean soldee = false;
        if (nouveauMontantPaye.compareTo(cotisation.getMontantDu()) >= 0) {
            cotisation.setStatut(StatutCotisation.PAYE);
            cotisation.setDatePaiement(LocalDateTime.now());
            soldee = true;
        } else if (nouveauMontantPaye.compareTo(BigDecimal.ZERO) > 0) {
            cotisation.setStatut(StatutCotisation.PARTIEL);
        }

        Cotisation updated = cotisationRepository.save(cotisation);
        if (soldee) {
            eventPublisher.publierCotisationPayee(updated.getId(), updated.getMembreId(),
                    updated.getGroupeId(), updated.getReunionId(), nouveauMontantPaye);
        }

        log.info("Paiement enregistré pour cotisation {} : montantVerse={}, montantPayeTotal={}, statut={}",
                updated.getId(), montantVerse, nouveauMontantPaye, updated.getStatut());
        return toDto(updated);
    }

    public CotisationDto marquerEnRetard(UUID cotisationId) {
        Cotisation cotisation = cotisationRepository.findById(cotisationId)
                .orElseThrow(() -> new NotFoundException("Cotisation non trouvée : " + cotisationId));

        if (cotisation.getStatut() != StatutCotisation.PAYE) {
            cotisation.setStatut(StatutCotisation.EN_RETARD);
            cotisationRepository.save(cotisation);
            eventPublisher.publierCotisationRetard(cotisation.getId(), cotisation.getMembreId(),
                    cotisation.getGroupeId(), cotisation.getReunionId(), cotisation.getMontantDu());

            boolean penalisee = penaliteService.appliquerPenaliteRetardSiTarifConfigure(
                    cotisation.getMembreId(),
                    cotisation.getGroupeId(),
                    null,
                    cotisation.getReunionId(),
                    cotisation.getId()
            ).isPresent();

            if (penalisee) {
                cotisation.setStatut(StatutCotisation.PENALISE);
                cotisationRepository.save(cotisation);
            }
            log.info("Cotisation {} marquée en retard (statut final={})", cotisationId, cotisation.getStatut());
        }
        return toDto(cotisation);
    }

    @Transactional(readOnly = true)
    public List<CotisationDto> obtenirCotisationsParReunion(UUID reunionId) {
        return cotisationRepository.findByReunionId(reunionId)
                .stream()
                .map(this::toDto)
                .toList();
    }

    @Transactional(readOnly = true)
    public List<CotisationDto> obtenirCotisationsParMembre(UUID membreId) {
        return cotisationRepository.findByMembreId(membreId)
                .stream()
                .map(this::toDto)
                .toList();
    }

    @Transactional(readOnly = true)
    public List<CotisationDto> obtenirCotisationsParGroupe(UUID groupeId) {
        return cotisationRepository.findByGroupeId(groupeId)
                .stream()
                .map(this::toDto)
                .toList();
    }

    @Transactional(readOnly = true)
    public List<CotisationDto> listerEnRetardDepuisJours(int jours) {
        int delai = Math.max(0, Math.min(jours, 90));
        java.time.LocalDate seuil = java.time.LocalDate.now().minusDays(delai);
        List<StatutCotisation> impayes = List.of(
                StatutCotisation.EN_ATTENTE,
                StatutCotisation.PARTIEL,
                StatutCotisation.EN_RETARD
        );
        return cotisationRepository.findByStatutInAndDateLimitePaiementLessThanEqual(impayes, seuil)
                .stream()
                .map(this::toDto)
                .toList();
    }

    @Transactional(readOnly = true)
    public CotisationDto obtenirParId(UUID id) {
        Cotisation entity = cotisationRepository.findById(id)
                .orElseThrow(() -> new NotFoundException("Cotisation non trouvée : " + id));
        return toDto(entity);
    }

    public CotisationDto toDto(Cotisation c) {
        return new CotisationDto(
                c.getId(),
                c.getGroupeId(),
                c.getMembreId(),
                c.getTypeCotisationId(),
                c.getReunionId(),
                c.getMontantDu(),
                c.getMontantPaye(),
                c.getStatut(),
                c.getDateLimitePaiement(),
                c.getDatePaiement(),
                c.getCreatedAt()
        );
    }
}
