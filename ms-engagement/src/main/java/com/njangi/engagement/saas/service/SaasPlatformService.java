package com.njangi.engagement.saas.service;

import com.njangi.engagement.audit.dto.AuditIntegriteDto;
import com.njangi.engagement.audit.repository.AuditLogRepository;
import com.njangi.engagement.audit.service.AuditLogService;
import com.njangi.engagement.event.DomainEvent;
import com.njangi.engagement.exception.BusinessException;
import com.njangi.engagement.exception.ForbiddenAccessException;
import com.njangi.engagement.saas.dto.SaasDtos.*;
import com.njangi.engagement.saas.entity.*;
import com.njangi.engagement.saas.repository.AbonnementGroupeRepository;
import com.njangi.engagement.saas.repository.FactureAbonnementRepository;
import com.njangi.engagement.statistique.entity.StatistiqueGroupe;
import com.njangi.engagement.statistique.repository.StatistiqueGroupeRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.client.RestClient;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDateTime;
import java.util.*;

@Service
public class SaasPlatformService {

    private static final Logger log = LoggerFactory.getLogger(SaasPlatformService.class);
    private static final BigDecimal PARITE_EUR_XAF = new BigDecimal("655.957");
    private static final int JOURS_ESSAI = 14;

    private final AbonnementGroupeRepository abonnementRepository;
    private final FactureAbonnementRepository factureRepository;
    private final StatistiqueGroupeRepository statistiqueRepository;
    private final AuditLogRepository auditLogRepository;
    private final AuditLogService auditLogService;
    private final RestClient eurekaRestClient;
    private final Set<String> superAdminEmails;

    public SaasPlatformService(
            AbonnementGroupeRepository abonnementRepository,
            FactureAbonnementRepository factureRepository,
            StatistiqueGroupeRepository statistiqueRepository,
            AuditLogRepository auditLogRepository,
            AuditLogService auditLogService,
            @Qualifier("eurekaRestClient") RestClient eurekaRestClient,
            @Value("${njangi.saas.super-admin-emails:fokoutghislain@gmail.com}") String superAdminEmailsCsv
    ) {
        this.abonnementRepository = abonnementRepository;
        this.factureRepository = factureRepository;
        this.statistiqueRepository = statistiqueRepository;
        this.auditLogRepository = auditLogRepository;
        this.auditLogService = auditLogService;
        this.eurekaRestClient = eurekaRestClient;
        this.superAdminEmails = parseEmails(superAdminEmailsCsv);
    }

    public List<PlanSaasDto> listerPlans() {
        return List.of(
                new PlanSaasDto(
                        CodeForfait.GRATUIT,
                        CodeForfait.GRATUIT.getLibelle(),
                        CodeForfait.GRATUIT.getDescription(),
                        0L, 0L, 0L, 0L,
                        CodeForfait.GRATUIT.getLimiteMembres(),
                        false,
                        List.of(
                                "Jusqu'à 15 membres actifs",
                                "Séances live, ordre du jour, quorum & PV PDF",
                                "Cotisations Pot, Secours, Réserve & reçus PDF",
                                "Espace « Mon État » & journal d'audit SHA-256",
                                "PWA installable 3G (Android, iPhone & Web)"
                        )
                ),
                new PlanSaasDto(
                        CodeForfait.PRO,
                        CodeForfait.PRO.getLibelle(),
                        CodeForfait.PRO.getDescription(),
                        CodeForfait.PRO.getPrixMensuelXaf(),
                        CodeForfait.PRO.getPrixAnnuelXaf(),
                        convertirEur(CodeForfait.PRO.getPrixMensuelXaf()),
                        convertirEur(CodeForfait.PRO.getPrixAnnuelXaf()),
                        CodeForfait.PRO.getLimiteMembres(),
                        true,
                        List.of(
                                "Jusqu'à 60 membres actifs",
                                "Njangi V2 : Prêts, Cassation, Demi-parts/2 noms & Enchères",
                                "Page Vitrine publique (/tontine/votre-nom) & Galerie Photos/Vidéos",
                                "Assistant d'Import Excel (.xlsx) & CSV multi-onglets",
                                "Votes & sondages, rappels automatiques Email & WhatsApp"
                        )
                ),
                new PlanSaasDto(
                        CodeForfait.FEDERATION,
                        CodeForfait.FEDERATION.getLibelle(),
                        CodeForfait.FEDERATION.getDescription(),
                        CodeForfait.FEDERATION.getPrixMensuelXaf(),
                        CodeForfait.FEDERATION.getPrixAnnuelXaf(),
                        convertirEur(CodeForfait.FEDERATION.getPrixMensuelXaf()),
                        convertirEur(CodeForfait.FEDERATION.getPrixAnnuelXaf()),
                        CodeForfait.FEDERATION.getLimiteMembres(),
                        false,
                        List.of(
                                "Membres illimités (jusqu'à 500 par tontine)",
                                "Toutes les fonctionnalités Pro & Diaspora incluses",
                                "Accompagnement dédié à la migration Excel",
                                "Exports comptables complets CSV/PDF certifiés SHA-256",
                                "Support prioritaire WhatsApp 7j/7 pour le bureau"
                        )
                )
        );
    }

    public boolean estSuperAdmin(String email) {
        if (email == null || email.isBlank()) {
            return false;
        }
        return superAdminEmails.contains(email.trim().toLowerCase(Locale.ROOT));
    }

    public void verifierSuperAdmin(String email) {
        if (!estSuperAdmin(email)) {
            throw new ForbiddenAccessException("Accès refusé : cette console est strictement réservée aux Super-Administrateurs de la plateforme Njangi.");
        }
    }

    @Transactional
    public EtatAbonnementGroupeResponse obtenirAbonnementGroupe(UUID groupeId, String groupeNomOpt) {
        AbonnementGroupe abo = abonnementRepository.findByGroupeId(groupeId)
                .orElseGet(() -> creerAbonnementGratuitParDefaut(groupeId, groupeNomOpt));

        if (groupeNomOpt != null && !groupeNomOpt.isBlank()
                && (abo.getGroupeNom() == null || abo.getGroupeNom().isBlank())) {
            abo.setGroupeNom(groupeNomOpt.trim());
            abo = abonnementRepository.save(abo);
        }

        List<FactureSaasDto> factures = factureRepository.findByGroupeIdOrderByDateEmissionDesc(groupeId)
                .stream()
                .map(this::toFactureDto)
                .toList();

        return new EtatAbonnementGroupeResponse(toAbonnementDto(abo), factures, listerPlans());
    }

    /**
     * Calcule les droits et quotas effectifs d'une tontine pour l'application serveur
     * des limites SaaS (F-35b) dans ms-gouvernance, ms-finances et le portail Web.
     */
    @Transactional(readOnly = true)
    public DroitsForfaitDto obtenirDroitsForfait(UUID groupeId) {
        Optional<AbonnementGroupe> aboOpt = abonnementRepository.findByGroupeId(groupeId);
        if (aboOpt.isEmpty()) {
            return new DroitsForfaitDto(
                    groupeId,
                    CodeForfait.GRATUIT,
                    CodeForfait.GRATUIT,
                    CodeForfait.GRATUIT.getLibelle(),
                    StatutAbonnement.ACTIF,
                    true,
                    false,
                    CodeForfait.GRATUIT.getLimiteMembres(),
                    false,
                    false,
                    false,
                    false,
                    null
            );
        }

        AbonnementGroupe abo = aboOpt.get();
        CodeForfait planDeclare = abo.getPlanCode() != null ? abo.getPlanCode() : CodeForfait.GRATUIT;
        StatutAbonnement statut = abo.getStatut() != null ? abo.getStatut() : StatutAbonnement.ACTIF;
        LocalDateTime now = LocalDateTime.now();

        boolean dateDepassee = planDeclare != CodeForfait.GRATUIT
                && abo.getDateFin() != null
                && abo.getDateFin().isBefore(now);
        boolean estExpire = statut == StatutAbonnement.EXPIRE || dateDepassee;

        boolean payantActif = planDeclare != CodeForfait.GRATUIT
                && (statut == StatutAbonnement.ACTIF || statut == StatutAbonnement.ESSAI)
                && !dateDepassee;

        boolean actif = planDeclare == CodeForfait.GRATUIT
                ? statut != StatutAbonnement.SUSPENDU
                : payantActif;

        CodeForfait planEffectif = payantActif ? planDeclare : CodeForfait.GRATUIT;
        int limiteEffective = payantActif
                ? Math.max(abo.getLimiteMembres(), planDeclare.getLimiteMembres())
                : CodeForfait.GRATUIT.getLimiteMembres();

        boolean accesPro = planEffectif == CodeForfait.PRO || planEffectif == CodeForfait.FEDERATION;

        return new DroitsForfaitDto(
                groupeId,
                planDeclare,
                planEffectif,
                planEffectif.getLibelle(),
                dateDepassee ? StatutAbonnement.EXPIRE : statut,
                actif,
                estExpire,
                limiteEffective,
                accesPro,
                accesPro,
                accesPro,
                accesPro,
                abo.getDateFin()
        );
    }

    @Transactional
    public EtatAbonnementGroupeResponse souscrireForfait(
            UUID groupeId,
            SouscrireForfaitRequest request,
            UUID acteurId
    ) {
        CodeForfait plan = request.planCode();
        CycleFacturation cycle = request.cycle() != null ? request.cycle() : CycleFacturation.MENSUEL;
        String mode = (request.modePaiement() != null && !request.modePaiement().isBlank())
                ? request.modePaiement().trim().toUpperCase(Locale.ROOT)
                : "MTN_MOMO";

        AbonnementGroupe abo = abonnementRepository.findByGroupeId(groupeId)
                .orElseGet(() -> creerAbonnementGratuitParDefaut(groupeId, request.groupeNom()));

        if (request.groupeNom() != null && !request.groupeNom().isBlank()) {
            abo.setGroupeNom(request.groupeNom().trim());
        }

        long prix = plan.prixPourCycle(cycle);
        LocalDateTime now = LocalDateTime.now();

        if (plan == CodeForfait.GRATUIT) {
            abo.setPlanCode(CodeForfait.GRATUIT);
            abo.setCycle(CycleFacturation.MENSUEL);
            abo.setStatut(StatutAbonnement.ACTIF);
            abo.setPrixXaf(BigDecimal.ZERO);
            abo.setLimiteMembres(CodeForfait.GRATUIT.getLimiteMembres());
            abo.setDateDebut(now);
            abo.setDateFin(null);
            abonnementRepository.save(abo);
            enregistrerAudit("SAAS_ABONNEMENT_MODIFIE", groupeId, acteurId, Map.of(
                    "planCode", plan.name(),
                    "statut", abo.getStatut().name(),
                    "montant", 0
            ));
            return obtenirAbonnementGroupe(groupeId, abo.getGroupeNom());
        }

        String reference = genererReferenceFacture(groupeId);
        abo.setPlanCode(plan);
        abo.setCycle(cycle);
        abo.setPrixXaf(BigDecimal.valueOf(prix));
        abo.setLimiteMembres(plan.getLimiteMembres());
        abo.setDateDebut(now);
        abo.setReferenceDerniereFacture(reference);

        if (request.essaiGratuit()) {
            abo.setStatut(StatutAbonnement.ESSAI);
            abo.setDateFin(now.plusDays(JOURS_ESSAI));
        } else {
            abo.setStatut(StatutAbonnement.EN_ATTENTE_PAIEMENT);
            abo.setDateFin(now.plusDays(cycle == CycleFacturation.ANNUEL ? 365 : 30));
        }
        AbonnementGroupe aboSaved = abonnementRepository.save(abo);

        FactureAbonnement facture = new FactureAbonnement();
        facture.setAbonnementId(aboSaved.getId());
        facture.setGroupeId(groupeId);
        facture.setGroupeNom(aboSaved.getGroupeNom());
        facture.setPlanCode(plan);
        facture.setCycle(cycle);
        facture.setMontantXaf(request.essaiGratuit() ? BigDecimal.ZERO : BigDecimal.valueOf(prix));
        facture.setModePaiement(request.essaiGratuit() ? "ESSAI_14J" : mode);
        facture.setStatut(request.essaiGratuit() ? StatutFactureSaas.PAYEE : StatutFactureSaas.EN_ATTENTE);
        facture.setReference(reference);
        facture.setReferenceExterne(trimOrNull(request.referenceExterne()));
        facture.setPayeurId(acteurId);
        facture.setDateEmission(now);
        if (request.essaiGratuit()) {
            facture.setDatePaiement(now);
        }
        factureRepository.save(facture);

        enregistrerAudit(
                request.essaiGratuit() ? "SAAS_ESSAI_ACTIVE" : "SAAS_SOUSCRIPTION_DEMANDEE",
                groupeId,
                acteurId,
                Map.of(
                        "planCode", plan.name(),
                        "cycle", cycle.name(),
                        "modePaiement", facture.getModePaiement(),
                        "reference", reference,
                        "montant", facture.getMontantXaf()
                )
        );

        log.info("[SAAS] Souscription groupe={} plan={} cycle={} statut={} ref={}",
                groupeId, plan, cycle, aboSaved.getStatut(), reference);

        return obtenirAbonnementGroupe(groupeId, aboSaved.getGroupeNom());
    }

    @Transactional(readOnly = true)
    public SuperAdminVueGlobaleDto obtenirVueGlobaleSuperAdmin(String callerEmail) {
        verifierSuperAdmin(callerEmail);

        List<SanteServiceItem> sante = new ArrayList<>();
        sante.add(new SanteServiceItem("ms-engagement", true, "Actif (SaaS, Audit SHA-256 & Notifications)"));

        // 1. Récupération des tontines depuis ms-gouvernance via Eureka
        List<Map<?, ?>> groupesRemote = chargerListeEureka("http://ms-gouvernance/api/v1/groupes", "ms-gouvernance", sante);

        // 2. Récupération du nombre total de membres depuis ms-identite via Eureka
        List<Map<?, ?>> membresRemote = chargerListeEureka("http://ms-identite/api/v1/membres", "ms-identite", sante);

        // 3. Volumes locaux par groupe depuis engagement.statistique_groupe
        Map<UUID, BigDecimal> volumesParGroupe = new HashMap<>();
        BigDecimal volumeTotal = BigDecimal.ZERO;
        for (StatistiqueGroupe st : statistiqueRepository.findAll()) {
            BigDecimal col = st.getTotalCotisationsCollectees() != null ? st.getTotalCotisationsCollectees() : BigDecimal.ZERO;
            volumesParGroupe.merge(st.getGroupeId(), col, BigDecimal::add);
            volumeTotal = volumeTotal.add(col);
        }

        // 4. Abonnements & Factures SaaS persistés
        Map<UUID, AbonnementGroupe> abosParGroupe = new LinkedHashMap<>();
        for (AbonnementGroupe a : abonnementRepository.findAllByOrderByUpdatedAtDesc()) {
            abosParGroupe.put(a.getGroupeId(), a);
        }

        List<TontineSuperAdminItem> tontines = new ArrayList<>();
        Set<UUID> vus = new HashSet<>();

        for (Map<?, ?> g : groupesRemote) {
            UUID gid = parseUuidSafe(asString(g.get("id"), null));
            if (gid == null) {
                continue;
            }
            vus.add(gid);
            String nom = asString(g.get("nom"), "Tontine");
            String codeInv = asString(g.get("codeInvitation"), "");
            String statutG = asString(g.get("statut"), "ACTIF");
            int nbMembres = asInt(g.get("nombreMembresActuels"), 0);
            int nbMax = asInt(g.get("nombreMembresMax"), 15);

            AbonnementGroupe abo = abosParGroupe.get(gid);
            AbonnementGroupeDto aboDto = abo != null
                    ? toAbonnementDto(abo)
                    : construireDtoGratuitVirtuel(gid, nom);

            tontines.add(new TontineSuperAdminItem(
                    gid,
                    nom,
                    codeInv,
                    statutG,
                    nbMembres,
                    nbMax,
                    volumesParGroupe.getOrDefault(gid, BigDecimal.ZERO),
                    aboDto
            ));
        }

        // Ajouter les abonnements existants dont le groupe n'a pas été renvoyé (fallback hors ligne)
        for (AbonnementGroupe abo : abosParGroupe.values()) {
            if (!vus.contains(abo.getGroupeId())) {
                tontines.add(new TontineSuperAdminItem(
                        abo.getGroupeId(),
                        abo.getGroupeNom() != null ? abo.getGroupeNom() : "Tontine",
                        "",
                        "ACTIF",
                        0,
                        abo.getLimiteMembres(),
                        volumesParGroupe.getOrDefault(abo.getGroupeId(), BigDecimal.ZERO),
                        toAbonnementDto(abo)
                ));
            }
        }

        int payantes = 0;
        int essai = 0;
        int gratuites = 0;
        BigDecimal mrr = BigDecimal.ZERO;

        for (TontineSuperAdminItem t : tontines) {
            AbonnementGroupeDto a = t.abonnement();
            if (a.statut() == StatutAbonnement.ESSAI) {
                essai++;
            } else if (a.planCode() != CodeForfait.GRATUIT && a.statut() == StatutAbonnement.ACTIF) {
                payantes++;
                long mensuel = a.planCode().getPrixMensuelXaf();
                mrr = mrr.add(BigDecimal.valueOf(mensuel));
            } else {
                gratuites++;
            }
        }

        List<FactureAbonnement> facturesEntites = factureRepository.findTop100ByOrderByDateEmissionDesc();
        BigDecimal revenusEncaisses = BigDecimal.ZERO;
        BigDecimal revenusEnAttente = BigDecimal.ZERO;
        int facturesAttente = 0;

        List<FactureSaasDto> facturesDtos = new ArrayList<>(facturesEntites.size());
        for (FactureAbonnement f : facturesEntites) {
            facturesDtos.add(toFactureDto(f));
            BigDecimal m = f.getMontantXaf() != null ? f.getMontantXaf() : BigDecimal.ZERO;
            if (f.getStatut() == StatutFactureSaas.PAYEE) {
                revenusEncaisses = revenusEncaisses.add(m);
            } else if (f.getStatut() == StatutFactureSaas.EN_ATTENTE) {
                revenusEnAttente = revenusEnAttente.add(m);
                facturesAttente++;
            }
        }

        AuditIntegriteDto integrite = auditLogService.verifierIntegrite();
        long totalAudit = auditLogRepository.count();

        return new SuperAdminVueGlobaleDto(
                tontines.size(),
                payantes,
                essai,
                gratuites,
                membresRemote.size(),
                mrr,
                revenusEncaisses,
                revenusEnAttente,
                facturesAttente,
                volumeTotal,
                totalAudit,
                integrite.integre(),
                sante,
                tontines,
                facturesDtos
        );
    }

    @Transactional
    public AbonnementGroupeDto modifierAbonnementParAdmin(
            UUID groupeId,
            ModifierAbonnementAdminRequest request,
            String callerEmail,
            UUID acteurId
    ) {
        verifierSuperAdmin(callerEmail);

        CodeForfait plan = request.planCode();
        CycleFacturation cycle = request.cycle() != null ? request.cycle() : CycleFacturation.MENSUEL;
        StatutAbonnement statut = request.statut() != null ? request.statut() : StatutAbonnement.ACTIF;
        int duree = (request.dureeJours() != null && request.dureeJours() > 0)
                ? request.dureeJours()
                : (cycle == CycleFacturation.ANNUEL ? 365 : 30);

        AbonnementGroupe abo = abonnementRepository.findByGroupeId(groupeId)
                .orElseGet(() -> creerAbonnementGratuitParDefaut(groupeId, request.groupeNom()));

        if (request.groupeNom() != null && !request.groupeNom().isBlank()) {
            abo.setGroupeNom(request.groupeNom().trim());
        }

        LocalDateTime now = LocalDateTime.now();
        abo.setPlanCode(plan);
        abo.setCycle(cycle);
        abo.setStatut(statut);
        abo.setPrixXaf(BigDecimal.valueOf(plan.prixPourCycle(cycle)));
        abo.setLimiteMembres(plan.getLimiteMembres());
        abo.setDateDebut(now);
        abo.setDateFin(plan == CodeForfait.GRATUIT ? null : now.plusDays(duree));
        if (request.notesAdmin() != null) {
            abo.setNotesAdmin(trimOrNull(request.notesAdmin()));
        }

        AbonnementGroupe saved = abonnementRepository.save(abo);
        enregistrerAudit("SUPER_ADMIN_ABONNEMENT_MAJ", groupeId, acteurId, Map.of(
                "planCode", plan.name(),
                "statut", statut.name(),
                "dureeJours", duree,
                "adminEmail", callerEmail != null ? callerEmail : ""
        ));
        log.info("[SUPER-ADMIN] Abonnement mis à jour par {} : groupe={} plan={} statut={}",
                callerEmail, groupeId, plan, statut);
        return toAbonnementDto(saved);
    }

    @Transactional
    public FactureSaasDto validerFactureParAdmin(
            UUID factureId,
            ValiderFactureAdminRequest request,
            String callerEmail,
            UUID acteurId
    ) {
        verifierSuperAdmin(callerEmail);

        FactureAbonnement facture = factureRepository.findById(factureId)
                .orElseThrow(() -> new BusinessException("Facture d'abonnement introuvable : " + factureId));

        if (facture.getStatut() != StatutFactureSaas.EN_ATTENTE) {
            throw new BusinessException("Cette facture a déjà été traitée (" + facture.getStatut() + ").");
        }

        LocalDateTime now = LocalDateTime.now();
        facture.setValidePar(acteurId);

        if (request.approuvee()) {
            facture.setStatut(StatutFactureSaas.PAYEE);
            facture.setDatePaiement(now);

            AbonnementGroupe abo = abonnementRepository.findById(facture.getAbonnementId())
                    .orElseGet(() -> creerAbonnementGratuitParDefaut(facture.getGroupeId(), facture.getGroupeNom()));
            abo.setPlanCode(facture.getPlanCode());
            abo.setCycle(facture.getCycle());
            abo.setStatut(StatutAbonnement.ACTIF);
            abo.setPrixXaf(facture.getMontantXaf());
            abo.setLimiteMembres(facture.getPlanCode().getLimiteMembres());
            abo.setDateDebut(now);
            abo.setDateFin(now.plusDays(facture.getCycle() == CycleFacturation.ANNUEL ? 365 : 30));
            abo.setReferenceDerniereFacture(facture.getReference());
            if (request.notesAdmin() != null && !request.notesAdmin().isBlank()) {
                abo.setNotesAdmin(request.notesAdmin().trim());
            }
            abonnementRepository.save(abo);
        } else {
            facture.setStatut(StatutFactureSaas.ANNULEE);
        }

        FactureAbonnement saved = factureRepository.save(facture);
        enregistrerAudit(
                request.approuvee() ? "SUPER_ADMIN_FACTURE_VALIDEE" : "SUPER_ADMIN_FACTURE_ANNULEE",
                saved.getGroupeId(),
                acteurId,
                Map.of(
                        "factureId", saved.getId().toString(),
                        "reference", saved.getReference(),
                        "montant", saved.getMontantXaf(),
                        "planCode", saved.getPlanCode().name()
                )
        );
        return toFactureDto(saved);
    }

    private AbonnementGroupe creerAbonnementGratuitParDefaut(UUID groupeId, String groupeNom) {
        AbonnementGroupe abo = new AbonnementGroupe();
        abo.setGroupeId(groupeId);
        abo.setGroupeNom(trimOrNull(groupeNom));
        abo.setPlanCode(CodeForfait.GRATUIT);
        abo.setCycle(CycleFacturation.MENSUEL);
        abo.setStatut(StatutAbonnement.ACTIF);
        abo.setPrixXaf(BigDecimal.ZERO);
        abo.setLimiteMembres(CodeForfait.GRATUIT.getLimiteMembres());
        abo.setDateDebut(LocalDateTime.now());
        return abonnementRepository.save(abo);
    }

    private AbonnementGroupeDto construireDtoGratuitVirtuel(UUID groupeId, String groupeNom) {
        return new AbonnementGroupeDto(
                null,
                groupeId,
                groupeNom,
                CodeForfait.GRATUIT,
                CodeForfait.GRATUIT.getLibelle(),
                CycleFacturation.MENSUEL,
                StatutAbonnement.ACTIF,
                BigDecimal.ZERO,
                CodeForfait.GRATUIT.getLimiteMembres(),
                null,
                null,
                false,
                null,
                null
        );
    }

    private List<Map<?, ?>> chargerListeEureka(String url, String nomService, List<SanteServiceItem> sante) {
        try {
            Object body = eurekaRestClient.get().uri(url).retrieve().body(Object.class);
            if (body == null) {
                sante.add(new SanteServiceItem(nomService, true, "Réponse vide"));
                return List.of();
            }
            Object rawList = body;
            if (body instanceof Map<?, ?> map && map.containsKey("data")) {
                rawList = map.get("data");
            }
            List<Map<?, ?>> items = new ArrayList<>();
            if (rawList instanceof List<?> list) {
                for (Object elem : list) {
                    if (elem instanceof Map<?, ?> itemMap) {
                        items.add(itemMap);
                    }
                }
            }
            sante.add(new SanteServiceItem(nomService, true, items.size() + " élément(s) synchronisé(s)"));
            return items;
        } catch (RuntimeException ex) {
            log.warn("[SUPER-ADMIN] Service {} temporairement indisponible : {}", nomService, ex.getMessage());
            sante.add(new SanteServiceItem(nomService, false, "Indisponible (" + ex.getClass().getSimpleName() + ")"));
            return List.of();
        }
    }

    private String asString(Object val, String defaut) {
        if (val == null) {
            return defaut;
        }
        String s = val.toString().trim();
        return s.isEmpty() ? defaut : s;
    }

    private int asInt(Object val, int defaut) {
        if (val instanceof Number n) {
            return n.intValue();
        }
        if (val != null) {
            try {
                return Integer.parseInt(val.toString().trim());
            } catch (NumberFormatException ignored) {
                return defaut;
            }
        }
        return defaut;
    }

    private void enregistrerAudit(String eventType, UUID groupeId, UUID acteurId, Map<String, Object> payload) {
        try {
            auditLogService.enregistrerDepuisEvenement(DomainEvent.of(eventType, groupeId, acteurId, payload));
        } catch (RuntimeException ex) {
            log.warn("[SAAS-AUDIT] Impossible d'écrire l'entrée d'audit {} : {}", eventType, ex.getMessage());
        }
    }

    private AbonnementGroupeDto toAbonnementDto(AbonnementGroupe a) {
        return new AbonnementGroupeDto(
                a.getId(),
                a.getGroupeId(),
                a.getGroupeNom(),
                a.getPlanCode(),
                a.getPlanCode().getLibelle(),
                a.getCycle(),
                a.getStatut(),
                a.getPrixXaf(),
                a.getLimiteMembres(),
                a.getDateDebut(),
                a.getDateFin(),
                a.isAutoRenouvellement(),
                a.getReferenceDerniereFacture(),
                a.getNotesAdmin()
        );
    }

    private FactureSaasDto toFactureDto(FactureAbonnement f) {
        return new FactureSaasDto(
                f.getId(),
                f.getAbonnementId(),
                f.getGroupeId(),
                f.getGroupeNom(),
                f.getPlanCode(),
                f.getCycle(),
                f.getMontantXaf(),
                f.getModePaiement(),
                f.getStatut(),
                f.getReference(),
                f.getReferenceExterne(),
                f.getDateEmission(),
                f.getDatePaiement()
        );
    }

    private long convertirEur(long xaf) {
        if (xaf <= 0) {
            return 0L;
        }
        return BigDecimal.valueOf(xaf)
                .divide(PARITE_EUR_XAF, 0, RoundingMode.HALF_UP)
                .longValue();
    }

    private String genererReferenceFacture(UUID groupeId) {
        String shortGid = groupeId.toString().substring(0, 6).toUpperCase(Locale.ROOT);
        String rand = UUID.randomUUID().toString().substring(0, 4).toUpperCase(Locale.ROOT);
        return "FACT-NJG-" + shortGid + "-" + rand;
    }

    private Set<String> parseEmails(String csv) {
        Set<String> set = new HashSet<>();
        if (csv == null || csv.isBlank()) {
            return set;
        }
        for (String part : csv.split(",")) {
            String trimmed = part.trim().toLowerCase(Locale.ROOT);
            if (!trimmed.isEmpty()) {
                set.add(trimmed);
            }
        }
        return Collections.unmodifiableSet(set);
    }

    private UUID parseUuidSafe(String raw) {
        if (raw == null || raw.isBlank()) {
            return null;
        }
        try {
            return UUID.fromString(raw.trim());
        } catch (IllegalArgumentException ex) {
            return null;
        }
    }

    private String trimOrNull(String value) {
        if (value == null || value.isBlank()) {
            return null;
        }
        return value.trim();
    }
}
