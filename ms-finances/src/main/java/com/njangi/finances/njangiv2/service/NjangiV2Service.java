package com.njangi.finances.njangiv2.service;

import com.njangi.finances.event.FinancesEventPublisher;
import com.njangi.finances.exception.BusinessException;
import com.njangi.finances.exception.NotFoundException;
import com.njangi.finances.njangiv2.dto.NjangiV2Dtos.*;
import com.njangi.finances.njangiv2.entity.*;
import com.njangi.finances.njangiv2.repository.*;
import com.njangi.finances.security.FinancesRbacService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

@Service
public class NjangiV2Service {

    private static final Logger log = LoggerFactory.getLogger(NjangiV2Service.class);
    private static final BigDecimal CENT = new BigDecimal("100");
    private static final BigDecimal DEUX = new BigDecimal("2");

    private final PartMembreRepository partRepository;
    private final PretCaisseRepository pretRepository;
    private final EncherePotRepository enchereRepository;
    private final OffreEnchereRepository offreRepository;
    private final FinancesRbacService rbacService;
    private final FinancesEventPublisher eventPublisher;

    public NjangiV2Service(
            PartMembreRepository partRepository,
            PretCaisseRepository pretRepository,
            EncherePotRepository enchereRepository,
            OffreEnchereRepository offreRepository,
            FinancesRbacService rbacService
    ) {
        this(partRepository, pretRepository, enchereRepository, offreRepository, rbacService, null);
    }

    @Autowired
    public NjangiV2Service(
            PartMembreRepository partRepository,
            PretCaisseRepository pretRepository,
            EncherePotRepository enchereRepository,
            OffreEnchereRepository offreRepository,
            FinancesRbacService rbacService,
            FinancesEventPublisher eventPublisher
    ) {
        this.partRepository = partRepository;
        this.pretRepository = pretRepository;
        this.enchereRepository = enchereRepository;
        this.offreRepository = offreRepository;
        this.rbacService = rbacService;
        this.eventPublisher = eventPublisher;
    }

    // =========================================================================
    // F-27 : PARTS MULTIPLES & DEMI-PARTS (« AVOIR 2 NOMS »)
    // =========================================================================

    @Transactional(readOnly = true)
    public List<PartMembreDto> listerPartsGroupe(UUID groupeId) {
        return partRepository.findByGroupeIdOrderByMembreNomAsc(groupeId).stream()
                .map(this::toPartDto)
                .toList();
    }

    @Transactional
    public PartMembreDto definirPartMembre(UUID groupeId, DefinirPartMembreRequest request, UUID acteurId) {
        rbacService.verifierRole(groupeId, acteurId, "PRESIDENT", "TRESORIER", "CREATEUR");

        BigDecimal parts = request.nombreParts().setScale(2, RoundingMode.HALF_UP);
        if (parts.multiply(DEUX).remainder(BigDecimal.ONE).compareTo(BigDecimal.ZERO) != 0) {
            throw new BusinessException("Le nombre de parts doit être un multiple de 0,5 (ex. 0.5, 1, 1.5, 2, 3).");
        }

        PartMembre entity = partRepository.findByGroupeIdAndMembreId(groupeId, request.membreId())
                .orElseGet(PartMembre::new);
        entity.setGroupeId(groupeId);
        entity.setSessionId(request.sessionId());
        entity.setMembreId(request.membreId());
        entity.setMembreNom(request.membreNom().trim());
        entity.setNombreParts(parts);
        entity.setCoTitulaireNom(trimOrNull(request.coTitulaireNom()));
        entity.setObservations(trimOrNull(request.observations()));
        entity.setUpdatedAt(LocalDateTime.now());
        if (entity.getCreatedAt() == null) {
            entity.setCreatedAt(LocalDateTime.now());
        }

        PartMembre saved = partRepository.save(entity);
        if (eventPublisher != null) {
            eventPublisher.publierPartsModifiees(saved.getId(), groupeId, saved.getMembreId(), saved.getMembreNom(), saved.getNombreParts());
        }
        log.info("[NJANGI-V2] Parts mises à jour : groupe={}, membre={}, parts={}", groupeId, saved.getMembreNom(), saved.getNombreParts());
        return toPartDto(saved);
    }

    // =========================================================================
    // F-26 : PRÊTS SUR CAISSE & CASSATION DE FIN DE SESSION
    // =========================================================================

    @Transactional(readOnly = true)
    public List<PretCaisseDto> listerPretsGroupe(UUID groupeId) {
        return pretRepository.findByGroupeIdOrderByCreatedAtDesc(groupeId).stream()
                .map(this::toPretDto)
                .toList();
    }

    @Transactional
    public PretCaisseDto accorderPret(AccorderPretRequest request, UUID acteurId) {
        rbacService.verifierRole(request.groupeId(), acteurId, "PRESIDENT", "TRESORIER", "CREATEUR");

        int duree = request.dureeMois();
        if (duree < 1 || duree > 24) {
            throw new BusinessException("La durée d'un prêt doit être comprise entre 1 et 24 mois.");
        }

        BigDecimal principal = request.montantPrincipalXaf().setScale(0, RoundingMode.HALF_UP);
        BigDecimal taux = request.tauxInteretMensuel().setScale(2, RoundingMode.HALF_UP);
        BigDecimal interets = principal
                .multiply(taux)
                .multiply(BigDecimal.valueOf(duree))
                .divide(CENT, 0, RoundingMode.HALF_UP);
        BigDecimal totalDu = principal.add(interets);

        LocalDate today = LocalDate.now();
        PretCaisse pret = new PretCaisse();
        pret.setGroupeId(request.groupeId());
        pret.setSessionId(request.sessionId());
        pret.setEmprunteurId(request.emprunteurId());
        pret.setEmprunteurNom(request.emprunteurNom().trim());
        pret.setGarantNom(trimOrNull(request.garantNom()));
        pret.setMontantPrincipalXaf(principal);
        pret.setTauxInteretMensuel(taux);
        pret.setDureeMois(duree);
        pret.setMontantInteretsXaf(interets);
        pret.setMontantTotalDuXaf(totalDu);
        pret.setMontantRembourseXaf(BigDecimal.ZERO);
        pret.setStatut(StatutPret.ACTIF);
        pret.setDateOctroi(today);
        pret.setDateEcheance(today.plusMonths(duree));
        pret.setMotif(trimOrNull(request.motif()));
        pret.setAccordeParId(acteurId);

        PretCaisse saved = pretRepository.save(pret);
        if (eventPublisher != null) {
            eventPublisher.publierPretAccorde(saved.getId(), saved.getGroupeId(), saved.getEmprunteurId(),
                    saved.getEmprunteurNom(), principal, totalDu, duree);
        }
        log.info("[NJANGI-V2] Prêt accordé : id={}, emprunteur={}, principal={} XAF, intérêts={} XAF",
                saved.getId(), saved.getEmprunteurNom(), principal, interets);
        return toPretDto(saved);
    }

    @Transactional
    public PretCaisseDto rembourserPret(UUID pretId, RembourserPretRequest request, UUID acteurId) {
        PretCaisse pret = pretRepository.findById(pretId)
                .orElseThrow(() -> new NotFoundException("Prêt introuvable : " + pretId));

        rbacService.verifierRole(pret.getGroupeId(), acteurId, "PRESIDENT", "TRESORIER", "CREATEUR");

        if (pret.getStatut() == StatutPret.REMBOURSE || pret.getStatut() == StatutPret.ANNULE) {
            throw new BusinessException("Ce prêt est déjà clôturé (" + pret.getStatut() + ").");
        }

        BigDecimal montant = request.montantXaf().setScale(0, RoundingMode.HALF_UP);
        BigDecimal reste = pret.getMontantTotalDuXaf().subtract(pret.getMontantRembourseXaf()).max(BigDecimal.ZERO);
        if (montant.compareTo(reste) > 0) {
            throw new BusinessException("Le remboursement (" + montant + " XAF) dépasse le solde restant dû (" + reste + " XAF).");
        }

        BigDecimal nouveauCumul = pret.getMontantRembourseXaf().add(montant);
        pret.setMontantRembourseXaf(nouveauCumul);
        if (nouveauCumul.compareTo(pret.getMontantTotalDuXaf()) >= 0) {
            pret.setStatut(StatutPret.REMBOURSE);
            pret.setDateSolde(LocalDate.now());
        }

        PretCaisse saved = pretRepository.save(pret);
        BigDecimal resteApres = saved.getMontantTotalDuXaf().subtract(saved.getMontantRembourseXaf()).max(BigDecimal.ZERO);
        if (eventPublisher != null) {
            eventPublisher.publierPretRembourse(saved.getId(), saved.getGroupeId(), saved.getEmprunteurId(),
                    montant, resteApres, saved.getStatut().name());
        }
        log.info("[NJANGI-V2] Remboursement prêt : id={}, montant={} XAF, statut={}", saved.getId(), montant, saved.getStatut());
        return toPretDto(saved);
    }

    @Transactional(readOnly = true)
    public BilanCassationDto calculerBilanCassation(UUID groupeId) {
        List<PretCaisse> prets = pretRepository.findByGroupeIdOrderByCreatedAtDesc(groupeId);
        List<EncherePot> encheres = enchereRepository.findByGroupeIdOrderByOuverteLeDesc(groupeId);
        List<PartMembre> parts = partRepository.findByGroupeIdOrderByMembreNomAsc(groupeId);

        BigDecimal totalPretsAccordes = BigDecimal.ZERO;
        BigDecimal totalEncours = BigDecimal.ZERO;
        BigDecimal totalInteretsPrets = BigDecimal.ZERO;

        for (PretCaisse p : prets) {
            if (p.getStatut() == StatutPret.ANNULE) {
                continue;
            }
            totalPretsAccordes = totalPretsAccordes.add(p.getMontantPrincipalXaf());
            totalInteretsPrets = totalInteretsPrets.add(p.getMontantInteretsXaf());
            if (p.getStatut() == StatutPret.ACTIF || p.getStatut() == StatutPret.EN_RETARD) {
                BigDecimal reste = p.getMontantTotalDuXaf().subtract(p.getMontantRembourseXaf()).max(BigDecimal.ZERO);
                totalEncours = totalEncours.add(reste);
            }
        }

        BigDecimal totalInteretsEncheres = BigDecimal.ZERO;
        for (EncherePot e : encheres) {
            if (e.getStatut() == StatutEnchere.ADJUGEE && e.getMeilleureOffreXaf() != null) {
                totalInteretsEncheres = totalInteretsEncheres.add(e.getMeilleureOffreXaf());
            }
        }

        BigDecimal totalBenefices = totalInteretsPrets.add(totalInteretsEncheres);
        BigDecimal totalParts = parts.stream()
                .map(PartMembre::getNombreParts)
                .reduce(BigDecimal.ZERO, BigDecimal::add);

        List<QuotePartCassationDto> repartition = new ArrayList<>();
        if (totalParts.compareTo(BigDecimal.ZERO) > 0) {
            for (PartMembre pm : parts) {
                BigDecimal pct = pm.getNombreParts()
                        .multiply(CENT)
                        .divide(totalParts, 2, RoundingMode.HALF_UP);
                BigDecimal benefice = totalBenefices
                        .multiply(pm.getNombreParts())
                        .divide(totalParts, 0, RoundingMode.HALF_UP);
                repartition.add(new QuotePartCassationDto(
                        pm.getMembreId(),
                        pm.getMembreNom(),
                        pm.getNombreParts(),
                        pct,
                        benefice
                ));
            }
        }

        return new BilanCassationDto(
                groupeId,
                totalPretsAccordes,
                totalEncours,
                totalInteretsPrets,
                totalInteretsEncheres,
                totalBenefices,
                totalParts,
                repartition
        );
    }

    // =========================================================================
    // F-28 : TONTINE AUX ENCHÈRES (« VENTE DE LA BOUFFE »)
    // =========================================================================

    @Transactional(readOnly = true)
    public List<EncherePotDto> listerEncheresGroupe(UUID groupeId) {
        return enchereRepository.findByGroupeIdOrderByOuverteLeDesc(groupeId).stream()
                .map(this::toEnchereDto)
                .toList();
    }

    @Transactional
    public EncherePotDto ouvrirEnchere(OuvrirEnchereRequest request, UUID acteurId) {
        rbacService.verifierRole(request.groupeId(), acteurId, "PRESIDENT", "TRESORIER", "CREATEUR");

        BigDecimal pot = request.montantPotXaf().setScale(0, RoundingMode.HALF_UP);
        BigDecimal miseMin = request.miseMinimaleXaf() != null
                ? request.miseMinimaleXaf().setScale(0, RoundingMode.HALF_UP)
                : BigDecimal.ZERO;

        if (miseMin.compareTo(pot) >= 0) {
            throw new BusinessException("La mise minimale doit être strictement inférieure au montant du pot.");
        }

        EncherePot enchere = new EncherePot();
        enchere.setGroupeId(request.groupeId());
        enchere.setSessionId(request.sessionId());
        enchere.setReunionId(request.reunionId());
        enchere.setLibelle(request.libelle().trim());
        enchere.setMontantPotXaf(pot);
        enchere.setMiseMinimaleXaf(miseMin);
        enchere.setMeilleureOffreXaf(BigDecimal.ZERO);
        enchere.setStatut(StatutEnchere.OUVERTE);
        enchere.setOuverteLe(LocalDateTime.now());
        enchere.setOuverteParId(acteurId);

        EncherePot saved = enchereRepository.save(enchere);
        log.info("[NJANGI-V2] Vente aux enchères ouverte : id={}, pot={} XAF, miseMin={} XAF", saved.getId(), pot, miseMin);
        return toEnchereDto(saved);
    }

    @Transactional
    public EncherePotDto placerOffre(UUID enchereId, PlacerOffreEnchereRequest request, UUID acteurId) {
        EncherePot enchere = enchereRepository.findById(enchereId)
                .orElseThrow(() -> new NotFoundException("Enchère introuvable : " + enchereId));

        if (enchere.getStatut() != StatutEnchere.OUVERTE) {
            throw new BusinessException("Cette vente aux enchères est déjà clôturée (" + enchere.getStatut() + ").");
        }

        UUID membreId = acteurId != null ? acteurId : request.membreId();
        if (membreId == null) {
            throw new BusinessException("Identifiant du membre enchérisseur obligatoire.");
        }

        BigDecimal montant = request.montantOffreXaf().setScale(0, RoundingMode.HALF_UP);
        if (montant.compareTo(enchere.getMiseMinimaleXaf()) < 0) {
            throw new BusinessException("Votre offre doit être au moins égale à la mise minimale (" + enchere.getMiseMinimaleXaf() + " XAF).");
        }
        if (montant.compareTo(enchere.getMeilleureOffreXaf()) <= 0) {
            throw new BusinessException("Votre offre doit dépasser l'enchère actuelle (" + enchere.getMeilleureOffreXaf() + " XAF).");
        }
        if (montant.compareTo(enchere.getMontantPotXaf()) >= 0) {
            throw new BusinessException("Votre offre ne peut pas dépasser ni égaler le montant du pot (" + enchere.getMontantPotXaf() + " XAF).");
        }

        OffreEnchere offre = new OffreEnchere();
        offre.setEnchereId(enchereId);
        offre.setMembreId(membreId);
        offre.setMembreNom(request.membreNom().trim());
        offre.setMontantOffreXaf(montant);
        offre.setDateOffre(LocalDateTime.now());
        offreRepository.save(offre);

        enchere.setMeilleureOffreXaf(montant);
        enchere.setMeilleurEncherisseurId(membreId);
        enchere.setMeilleurEncherisseurNom(request.membreNom().trim());
        enchere.setMontantNetGagnantXaf(enchere.getMontantPotXaf().subtract(montant));
        EncherePot saved = enchereRepository.save(enchere);

        log.info("[NJANGI-V2] Nouvelle offre enchère : enchere={}, membre={}, offre={} XAF", enchereId, offre.getMembreNom(), montant);
        return toEnchereDto(saved);
    }

    @Transactional
    public EncherePotDto adjugerEnchere(UUID enchereId, UUID acteurId) {
        EncherePot enchere = enchereRepository.findById(enchereId)
                .orElseThrow(() -> new NotFoundException("Enchère introuvable : " + enchereId));

        rbacService.verifierRole(enchere.getGroupeId(), acteurId, "PRESIDENT", "TRESORIER", "CREATEUR");

        if (enchere.getStatut() != StatutEnchere.OUVERTE) {
            throw new BusinessException("Cette enchère n'est plus ouverte (" + enchere.getStatut() + ").");
        }
        if (enchere.getMeilleurEncherisseurId() == null) {
            throw new BusinessException("Impossible d'adjuger : aucune offre n'a encore été placée.");
        }

        enchere.setStatut(StatutEnchere.ADJUGEE);
        enchere.setClotureeLe(LocalDateTime.now());
        enchere.setMontantNetGagnantXaf(enchere.getMontantPotXaf().subtract(enchere.getMeilleureOffreXaf()));
        EncherePot saved = enchereRepository.save(enchere);
        if (eventPublisher != null) {
            eventPublisher.publierEnchereAdjugee(saved.getId(), saved.getGroupeId(),
                    saved.getMeilleurEncherisseurId(), saved.getMeilleurEncherisseurNom(),
                    saved.getMontantPotXaf(), saved.getMeilleureOffreXaf(), saved.getMontantNetGagnantXaf());
        }

        log.info("[NJANGI-V2] Enchère adjugée : id={}, gagnant={}, offre={} XAF, net={} XAF",
                saved.getId(), saved.getMeilleurEncherisseurNom(), saved.getMeilleureOffreXaf(), saved.getMontantNetGagnantXaf());
        return toEnchereDto(saved);
    }

    private PartMembreDto toPartDto(PartMembre p) {
        return new PartMembreDto(
                p.getId(), p.getGroupeId(), p.getSessionId(), p.getMembreId(),
                p.getMembreNom(), p.getNombreParts(), p.getCoTitulaireNom(),
                p.getObservations(), p.getUpdatedAt()
        );
    }

    private PretCaisseDto toPretDto(PretCaisse p) {
        BigDecimal reste = p.getMontantTotalDuXaf().subtract(p.getMontantRembourseXaf()).max(BigDecimal.ZERO);
        return new PretCaisseDto(
                p.getId(), p.getGroupeId(), p.getSessionId(), p.getEmprunteurId(),
                p.getEmprunteurNom(), p.getGarantNom(), p.getMontantPrincipalXaf(),
                p.getTauxInteretMensuel(), p.getDureeMois(), p.getMontantInteretsXaf(),
                p.getMontantTotalDuXaf(), p.getMontantRembourseXaf(), reste,
                p.getStatut().name(), p.getDateOctroi(), p.getDateEcheance(),
                p.getDateSolde(), p.getMotif()
        );
    }

    private EncherePotDto toEnchereDto(EncherePot e) {
        List<OffreEnchereDto> offres = offreRepository
                .findByEnchereIdOrderByMontantOffreXafDescDateOffreAsc(e.getId())
                .stream()
                .map(o -> new OffreEnchereDto(
                        o.getId(), o.getEnchereId(), o.getMembreId(),
                        o.getMembreNom(), o.getMontantOffreXaf(), o.getDateOffre()
                ))
                .toList();
        return new EncherePotDto(
                e.getId(), e.getGroupeId(), e.getSessionId(), e.getReunionId(),
                e.getLibelle(), e.getMontantPotXaf(), e.getMiseMinimaleXaf(),
                e.getMeilleureOffreXaf(), e.getMeilleurEncherisseurId(), e.getMeilleurEncherisseurNom(),
                e.getMontantNetGagnantXaf(), e.getStatut().name(), e.getOuverteLe(), e.getClotureeLe(),
                offres
        );
    }

    private static String trimOrNull(String val) {
        return val != null && !val.isBlank() ? val.trim() : null;
    }
}
