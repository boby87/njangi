package com.njangi.finances.cotisation.service;

import com.njangi.finances.cotisation.dto.ImportRepriseDtos.ImportPaiementItem;
import com.njangi.finances.cotisation.dto.ImportRepriseDtos.ImportPartItem;
import com.njangi.finances.cotisation.dto.ImportRepriseDtos.ImportPretItem;
import com.njangi.finances.cotisation.dto.ImportRepriseDtos.ImportRepriseRequest;
import com.njangi.finances.cotisation.dto.ImportRepriseDtos.ImportRepriseResponse;
import com.njangi.finances.cotisation.entity.CategorieCotisation;
import com.njangi.finances.cotisation.entity.Cotisation;
import com.njangi.finances.cotisation.entity.StatutCotisation;
import com.njangi.finances.cotisation.entity.TypeCotisation;
import com.njangi.finances.cotisation.repository.CotisationRepository;
import com.njangi.finances.cotisation.repository.TypeCotisationRepository;
import com.njangi.finances.event.FinancesEventPublisher;
import com.njangi.finances.njangiv2.dto.NjangiV2Dtos.AccorderPretRequest;
import com.njangi.finances.njangiv2.dto.NjangiV2Dtos.DefinirPartMembreRequest;
import com.njangi.finances.njangiv2.dto.NjangiV2Dtos.PretCaisseDto;
import com.njangi.finances.njangiv2.dto.NjangiV2Dtos.RembourserPretRequest;
import com.njangi.finances.njangiv2.entity.PretCaisse;
import com.njangi.finances.njangiv2.repository.PretCaisseRepository;
import com.njangi.finances.njangiv2.service.NjangiV2Service;
import com.njangi.finances.paiement.entity.ModePaiement;
import com.njangi.finances.paiement.entity.Paiement;
import com.njangi.finances.paiement.entity.StatutPaiement;
import com.njangi.finances.paiement.repository.PaiementRepository;
import com.njangi.finances.security.FinancesRbacService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;

@Service
public class ImportRepriseExcelService {

    private static final Logger log = LoggerFactory.getLogger(ImportRepriseExcelService.class);

    private final FinancesRbacService rbacService;
    private final NjangiV2Service njangiV2Service;
    private final TypeCotisationRepository typeCotisationRepository;
    private final CotisationRepository cotisationRepository;
    private final PaiementRepository paiementRepository;
    private final PretCaisseRepository pretCaisseRepository;
    private final FinancesEventPublisher eventPublisher;

    public ImportRepriseExcelService(
            FinancesRbacService rbacService,
            NjangiV2Service njangiV2Service,
            TypeCotisationRepository typeCotisationRepository,
            CotisationRepository cotisationRepository,
            PaiementRepository paiementRepository,
            PretCaisseRepository pretCaisseRepository,
            FinancesEventPublisher eventPublisher
    ) {
        this.rbacService = rbacService;
        this.njangiV2Service = njangiV2Service;
        this.typeCotisationRepository = typeCotisationRepository;
        this.cotisationRepository = cotisationRepository;
        this.paiementRepository = paiementRepository;
        this.pretCaisseRepository = pretCaisseRepository;
        this.eventPublisher = eventPublisher;
    }

    @Transactional
    public ImportRepriseResponse importerReprise(UUID groupeId, ImportRepriseRequest request, UUID acteurId) {
        rbacService.verifierRole(groupeId, acteurId, "PRESIDENT", "TRESORIER", "CREATEUR");

        List<String> avertissements = new ArrayList<>();
        int partsImportees = 0;
        int paiementsImportes = 0;
        int paiementsDoublons = 0;
        int pretsImportes = 0;
        int pretsDoublons = 0;
        BigDecimal montantTotalRepris = BigDecimal.ZERO;

        // 1. Parts multiples & demi-parts (F-27)
        for (ImportPartItem part : request.parts()) {
            try {
                String nom = (part.membreNom() != null && !part.membreNom().isBlank())
                        ? part.membreNom().trim()
                        : "Membre";
                njangiV2Service.definirPartMembre(
                        groupeId,
                        new DefinirPartMembreRequest(
                                part.membreId(),
                                nom,
                                request.sessionId(),
                                part.nombreParts(),
                                part.coTitulaireNom(),
                                part.observations() != null ? part.observations() : "Import Excel/CSV"
                        ),
                        acteurId
                );
                partsImportees++;
            } catch (RuntimeException ex) {
                avertissements.add("Part ignorée (" + part.membreId() + ") : " + ex.getMessage());
            }
        }

        // 2. Reprise historique des cotisations & paiements (ACID + Idempotent)
        if (!request.paiements().isEmpty()) {
            Map<CategorieCotisation, TypeCotisation> typesParCategorie = chargerOuPreparerTypes(groupeId);
            UUID reunionRepriseId = request.reunionId() != null
                    ? request.reunionId()
                    : UUID.nameUUIDFromBytes(("reprise-excel-" + groupeId).getBytes(StandardCharsets.UTF_8));

            int idx = 0;
            for (ImportPaiementItem item : request.paiements()) {
                idx++;
                BigDecimal montant = item.montantXaf().setScale(0, RoundingMode.HALF_UP);
                CategorieCotisation categorie = resoudreCategorie(item.caisse());
                ModePaiement mode = resoudreModePaiement(item.modePaiement());
                LocalDate dateJour = item.datePaiement() != null ? item.datePaiement() : LocalDate.now();
                boolean estPaye = estStatutPaye(item.statut());

                String cleBrute = (item.reference() != null && !item.reference().isBlank())
                        ? "import-" + groupeId + "-" + item.reference().trim().toLowerCase(Locale.ROOT)
                        : "import-" + UUID.nameUUIDFromBytes((
                                groupeId + "|" + item.membreId() + "|" + categorie.name()
                                        + "|" + dateJour + "|" + montant.toPlainString() + "|" + idx
                        ).getBytes(StandardCharsets.UTF_8));
                String cleIdempotence = cleBrute.length() > 140 ? cleBrute.substring(0, 140) : cleBrute;

                if (paiementRepository.findByCleIdempotence(cleIdempotence).isPresent()) {
                    paiementsDoublons++;
                    continue;
                }

                TypeCotisation type = typesParCategorie.computeIfAbsent(
                        categorie,
                        cat -> creerTypeParDefaut(groupeId, cat, montant)
                );

                Cotisation cotisation = new Cotisation();
                cotisation.setGroupeId(groupeId);
                cotisation.setMembreId(item.membreId());
                cotisation.setTypeCotisationId(type.getId());
                cotisation.setReunionId(reunionRepriseId);
                cotisation.setMontantDu(montant);
                cotisation.setMontantPaye(estPaye ? montant : BigDecimal.ZERO);
                cotisation.setStatut(estPaye ? StatutCotisation.PAYE : StatutCotisation.EN_ATTENTE);
                cotisation.setDateLimitePaiement(dateJour);
                if (estPaye) {
                    cotisation.setDatePaiement(dateJour.atTime(12, 0));
                }
                Cotisation cotSaved = cotisationRepository.save(cotisation);

                if (estPaye) {
                    String refUnique = construireReferenceUnique(item.reference(), groupeId, idx);
                    Paiement paiement = new Paiement();
                    paiement.setCotisationId(cotSaved.getId());
                    paiement.setMembreId(item.membreId());
                    paiement.setGroupeId(groupeId);
                    paiement.setMontant(montant);
                    paiement.setModePaiement(mode);
                    paiement.setCleIdempotence(cleIdempotence);
                    paiement.setReference(refUnique);
                    paiement.setStatut(StatutPaiement.VALIDE);
                    paiement.setValidePar(acteurId);
                    paiement.setDateValidation(LocalDateTime.now());
                    paiement.setDatePaiement(dateJour.atTime(12, 0));
                    paiement.setCommentaire(
                            item.commentaire() != null && !item.commentaire().isBlank()
                                    ? item.commentaire().trim()
                                    : "Reprise historique Excel/CSV (" + categorie.name() + ")"
                    );
                    paiementRepository.save(paiement);
                    montantTotalRepris = montantTotalRepris.add(montant);
                }

                paiementsImportes++;
            }
        }

        // 3. Reprise des prêts sur caisse en cours (F-26)
        if (!request.prets().isEmpty()) {
            List<PretCaisse> pretsExistants = pretCaisseRepository.findByGroupeIdOrderByCreatedAtDesc(groupeId);
            for (ImportPretItem pret : request.prets()) {
                BigDecimal principal = pret.montantPrincipalXaf().setScale(0, RoundingMode.HALF_UP);
                String motif = (pret.motif() != null && !pret.motif().isBlank())
                        ? pret.motif().trim()
                        : "Reprise prêt Excel/CSV";

                boolean dejaExistant = pretsExistants.stream().anyMatch(p ->
                        p.getEmprunteurId().equals(pret.emprunteurId())
                                && p.getMontantPrincipalXaf().compareTo(principal) == 0
                                && motif.equalsIgnoreCase(p.getMotif() != null ? p.getMotif() : "")
                );
                if (dejaExistant) {
                    pretsDoublons++;
                    continue;
                }

                try {
                    BigDecimal taux = pret.tauxInteretMensuel() != null
                            ? pret.tauxInteretMensuel()
                            : new BigDecimal("5.00");
                    int duree = (pret.dureeMois() != null && pret.dureeMois() >= 1 && pret.dureeMois() <= 24)
                            ? pret.dureeMois()
                            : 3;
                    String emprunteurNom = (pret.emprunteurNom() != null && !pret.emprunteurNom().isBlank())
                            ? pret.emprunteurNom().trim()
                            : "Membre";

                    PretCaisseDto cree = njangiV2Service.accorderPret(
                            new AccorderPretRequest(
                                    groupeId,
                                    request.sessionId(),
                                    pret.emprunteurId(),
                                    emprunteurNom,
                                    pret.garantNom(),
                                    principal,
                                    taux,
                                    duree,
                                    motif
                            ),
                            acteurId
                    );

                    if (pret.montantDejaRembourseXaf() != null
                            && pret.montantDejaRembourseXaf().compareTo(new BigDecimal("100")) >= 0) {
                        BigDecimal aRembourser = pret.montantDejaRembourseXaf()
                                .min(cree.montantTotalDuXaf())
                                .setScale(0, RoundingMode.HALF_UP);
                        njangiV2Service.rembourserPret(cree.id(), new RembourserPretRequest(aRembourser), acteurId);
                    }
                    pretsImportes++;
                } catch (RuntimeException ex) {
                    avertissements.add("Prêt ignoré (" + pret.emprunteurNom() + ") : " + ex.getMessage());
                }
            }
        }

        if (partsImportees > 0 || paiementsImportes > 0 || pretsImportes > 0) {
            eventPublisher.publierImportExcelReprise(
                    groupeId,
                    acteurId,
                    partsImportees,
                    paiementsImportes,
                    pretsImportes,
                    montantTotalRepris
            );
        }

        log.info("[IMPORT-EXCEL-FINANCES] Groupe {} : parts={}, paiements={} (doublons={}), prets={} (doublons={}), total={} XAF",
                groupeId, partsImportees, paiementsImportes, paiementsDoublons, pretsImportes, pretsDoublons, montantTotalRepris);

        return new ImportRepriseResponse(
                partsImportees,
                paiementsImportes,
                paiementsDoublons,
                pretsImportes,
                pretsDoublons,
                montantTotalRepris,
                avertissements
        );
    }

    private Map<CategorieCotisation, TypeCotisation> chargerOuPreparerTypes(UUID groupeId) {
        Map<CategorieCotisation, TypeCotisation> map = new EnumMap<>(CategorieCotisation.class);
        for (TypeCotisation tc : typeCotisationRepository.findByGroupeId(groupeId)) {
            map.putIfAbsent(tc.getCategorie(), tc);
        }
        return map;
    }

    private TypeCotisation creerTypeParDefaut(UUID groupeId, CategorieCotisation cat, BigDecimal montantDefaut) {
        String libelle = switch (cat) {
            case ROTATIVE_POT -> "Cotisation Principale (Pot Rotatif)";
            case SECOURS_DECES -> "Fonds de Secours & Solidarité";
            case CAISSE_RESERVE -> "Caisse de Réserve & Épargne";
            case EVENEMENTIELLE -> "Collecte Événementielle";
        };
        TypeCotisation tc = new TypeCotisation(
                null,
                groupeId,
                libelle,
                "Créé automatiquement lors de la reprise Excel/CSV",
                cat,
                montantDefaut.max(new BigDecimal("1000")),
                cat == CategorieCotisation.ROTATIVE_POT,
                cat != CategorieCotisation.EVENEMENTIELLE,
                "ACTIF"
        );
        return typeCotisationRepository.save(tc);
    }

    private CategorieCotisation resoudreCategorie(String caisse) {
        if (caisse == null || caisse.isBlank()) {
            return CategorieCotisation.ROTATIVE_POT;
        }
        String norm = caisse.trim().toUpperCase(Locale.ROOT);
        if (norm.contains("SECOURS") || norm.contains("DECES") || norm.contains("SOLIDAR")) {
            return CategorieCotisation.SECOURS_DECES;
        }
        if (norm.contains("RESERVE") || norm.contains("EPARGNE") || norm.contains("BANQUE")) {
            return CategorieCotisation.CAISSE_RESERVE;
        }
        if (norm.contains("EVENT") || norm.contains("EVENEMENT")) {
            return CategorieCotisation.EVENEMENTIELLE;
        }
        return CategorieCotisation.ROTATIVE_POT;
    }

    private ModePaiement resoudreModePaiement(String mode) {
        if (mode == null || mode.isBlank()) {
            return ModePaiement.CASH;
        }
        String norm = mode.trim().toUpperCase(Locale.ROOT);
        if (norm.contains("MOMO") || norm.contains("MTN")) {
            return ModePaiement.MTN_MOMO;
        }
        if (norm.contains("ORANGE") || norm.equals("OM")) {
            return ModePaiement.ORANGE_MONEY;
        }
        if (norm.contains("CARTE") || norm.contains("STRIPE") || norm.contains("VIREMENT")) {
            return ModePaiement.CARTE_BANCAIRE;
        }
        return ModePaiement.CASH;
    }

    private boolean estStatutPaye(String statut) {
        if (statut == null || statut.isBlank()) {
            return true;
        }
        String norm = statut.trim().toUpperCase(Locale.ROOT);
        return !(norm.contains("ATTENTE") || norm.contains("IMPAYE") || norm.contains("RETARD") || norm.contains("DU"));
    }

    private String construireReferenceUnique(String refBrute, UUID groupeId, int idx) {
        String base = (refBrute != null && !refBrute.isBlank())
                ? refBrute.trim().replaceAll("[^A-Za-z0-9._-]", "")
                : "IMP-" + groupeId.toString().substring(0, 6).toUpperCase(Locale.ROOT) + "-" + System.currentTimeMillis() + "-" + idx;
        if (base.length() > 90) {
            base = base.substring(0, 90);
        }
        if (paiementRepository.findByReference(base).isPresent()) {
            return base + "-" + UUID.randomUUID().toString().substring(0, 6).toUpperCase(Locale.ROOT);
        }
        return base;
    }
}
