package com.njangi.engagement.notification.service;

import com.njangi.engagement.notification.dto.EnvoyerNotificationRequest;
import com.njangi.engagement.notification.entity.Canal;
import com.njangi.engagement.notification.entity.Notification;
import com.njangi.engagement.notification.entity.StatutNotification;
import com.njangi.engagement.notification.repository.NotificationRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.client.RestClient;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Planificateur quotidien de rappels automatiques & ré-expéditions (F-17 / F-15) :
 * - Reprise automatique des emails en échec
 * - Rappel J-3 avant chaque séance planifiée (In-App + Push + Email)
 * - Rappel J+2 sur cotisation impayée en retard (In-App + Push + Email)
 * Déduplication stricte via referenceObjet pour éviter tout doublon.
 */
@Component
public class RappelNotificationScheduler {

    private static final Logger log = LoggerFactory.getLogger(RappelNotificationScheduler.class);

    private final NotificationRepository notificationRepository;
    private final EmailService emailService;
    private final NotificationService notificationService;
    private final PushDeviceService pushDeviceService;
    private final WhatsAppCloudService whatsAppCloudService;
    private final RestClient restClient;
    private final boolean enabled;
    private final String gouvernanceUrl;
    private final String financesUrl;
    private final String identiteUrl;

    public record RappelsExecutionResult(int emailsRepris, int rappelsReunionJ3, int rappelsCotisationJ2) {
    }

    private record ContactUtilisateur(String email, String telephone) {
    }

    @Autowired
    public RappelNotificationScheduler(
            NotificationRepository notificationRepository,
            EmailService emailService,
            NotificationService notificationService,
            PushDeviceService pushDeviceService,
            WhatsAppCloudService whatsAppCloudService,
            @Qualifier("eurekaRestClient") RestClient restClient,
            @Value("${njangi.scheduler.enabled:true}") boolean enabled,
            @Value("${njangi.services.gouvernance-url:http://ms-gouvernance}") String gouvernanceUrl,
            @Value("${njangi.services.finances-url:http://ms-finances}") String financesUrl,
            @Value("${njangi.services.identite-url:http://ms-identite}") String identiteUrl
    ) {
        this.notificationRepository = notificationRepository;
        this.emailService = emailService;
        this.notificationService = notificationService;
        this.pushDeviceService = pushDeviceService;
        this.whatsAppCloudService = whatsAppCloudService;
        this.restClient = restClient;
        this.enabled = enabled;
        this.gouvernanceUrl = gouvernanceUrl;
        this.financesUrl = financesUrl;
        this.identiteUrl = identiteUrl;
    }

    public RappelNotificationScheduler(
            NotificationRepository notificationRepository,
            EmailService emailService,
            boolean enabled
    ) {
        this(notificationRepository, emailService, null, null, null, null, enabled,
                "http://ms-gouvernance", "http://ms-finances", "http://ms-identite");
    }

    @Scheduled(cron = "${njangi.scheduler.rappels-cron:0 0 8 * * *}")
    @Transactional
    public void traiterRappelsEtReprisesEmail() {
        if (!enabled) {
            return;
        }
        executerRappelsProgrammes();
    }

    @Transactional
    public RappelsExecutionResult executerRappelsProgrammes() {
        int reprises = reprendreEmailsEnEchec();
        int rappelsJ3 = envoyerRappelsReunionsJ3();
        int rappelsJ2 = envoyerRappelsCotisationsRetardJ2();

        log.info("Rappels programmés exécutés : emailsRepris={}, reunionsJ3={}, cotisationsJ2={}",
                reprises, rappelsJ3, rappelsJ2);
        return new RappelsExecutionResult(reprises, rappelsJ3, rappelsJ2);
    }

    private int reprendreEmailsEnEchec() {
        List<Notification> enEchec = notificationRepository.findByStatut(StatutNotification.ECHEC);
        int reprises = 0;
        for (Notification notif : enEchec) {
            if (notif.getCanal() == Canal.EMAIL
                    && notif.getDestinataireContact() != null
                    && notif.getDestinataireContact().contains("@")) {
                boolean ok = emailService.envoyerEmail(
                        notif.getDestinataireContact(),
                        notif.getTitre(),
                        notif.getContenu()
                );
                if (ok) {
                    notif.setStatut(StatutNotification.ENVOYEE);
                    notif.setEnvoyeeLe(LocalDateTime.now());
                    notificationRepository.save(notif);
                    reprises++;
                }
            }
        }
        return reprises;
    }

    @SuppressWarnings("unchecked")
    private int envoyerRappelsReunionsJ3() {
        if (restClient == null || notificationService == null) {
            return 0;
        }
        int envoyes = 0;
        try {
            Map<String, Object> resp = restClient.get()
                    .uri(gouvernanceUrl + "/api/v1/reunions/a-venir?jours=3")
                    .retrieve()
                    .body(Map.class);
            List<Map<String, Object>> reunions = extractDataList(resp);

            for (Map<String, Object> r : reunions) {
                UUID reunionId = parseUuid(r.get("id"));
                UUID groupeId = parseUuid(r.get("groupeId"));
                if (reunionId == null || groupeId == null) {
                    continue;
                }
                String titreReunion = str(r.get("titre"), "Séance de tontine");
                String dateReunion = str(r.get("dateReunion"), "prochainement");
                String lieu = str(r.get("lieuReunion"), "Siège du groupe");
                String ref = "RAPPEL_J3_" + reunionId;

                List<UUID> membres = listerMembresActifsGroupe(groupeId);
                for (UUID membreId : membres) {
                    if (notificationRepository.existsByDestinataireIdAndReferenceObjet(membreId, ref)) {
                        continue;
                    }
                    String titre = "Rappel séance (J-3) : " + titreReunion;
                    String contenu = "Votre prochaine séance Njangi est prévue le " + dateReunion
                            + " (" + lieu + "). Pensez à préparer vos cotisations.";
                    notifierMembreMultiCanal(membreId, groupeId, "RAPPEL_SEANCE_J3", titre, contenu, ref, "REUNION");
                    envoyes++;
                }
            }
        } catch (Exception ex) {
            log.warn("Rappels J-3 réunions ignorés (ms-gouvernance indisponible) : {}", ex.getMessage());
        }
        return envoyes;
    }

    @SuppressWarnings("unchecked")
    private int envoyerRappelsCotisationsRetardJ2() {
        if (restClient == null || notificationService == null) {
            return 0;
        }
        int envoyes = 0;
        try {
            Map<String, Object> resp = restClient.get()
                    .uri(financesUrl + "/api/v1/cotisations/en-retard?jours=2")
                    .retrieve()
                    .body(Map.class);
            List<Map<String, Object>> cotisations = extractDataList(resp);

            for (Map<String, Object> c : cotisations) {
                UUID cotisationId = parseUuid(c.get("id"));
                UUID membreId = parseUuid(c.get("membreId"));
                UUID groupeId = parseUuid(c.get("groupeId"));
                if (cotisationId == null || membreId == null) {
                    continue;
                }
                String ref = "RAPPEL_J2_" + cotisationId;
                if (notificationRepository.existsByDestinataireIdAndReferenceObjet(membreId, ref)) {
                    continue;
                }

                String montant = str(c.get("montantDu"), "votre cotisation");
                String dateLimite = str(c.get("dateLimitePaiement"), "échéance dépassée");
                String titre = "Rappel cotisation en retard (J+2)";
                String contenu = "Votre cotisation de " + montant + " XAF (échéance : " + dateLimite
                        + ") reste impayée. Régularisez-la via Mobile Money ou auprès du Trésorier pour éviter une pénalité.";
                notifierMembreMultiCanal(membreId, groupeId, "RAPPEL_COTISATION_J2", titre, contenu, ref, "COTISATION");
                envoyes++;
            }
        } catch (Exception ex) {
            log.warn("Rappels J+2 cotisations ignorés (ms-finances indisponible) : {}", ex.getMessage());
        }
        return envoyes;
    }

    private void notifierMembreMultiCanal(
            UUID membreId,
            UUID groupeId,
            String type,
            String titre,
            String contenu,
            String referenceObjet,
            String typeObjet
    ) {
        notificationService.envoyer(new EnvoyerNotificationRequest(
                membreId, groupeId, Canal.IN_APP, type, titre, contenu, referenceObjet, typeObjet, null
        ));

        if (pushDeviceService != null) {
            pushDeviceService.diffuserAuxAppareils(
                    membreId, titre, contenu, Map.of("type", type, "reference", referenceObjet)
            );
        }

        ContactUtilisateur contact = resoudreContactUtilisateur(membreId);
        if (contact.email() != null && contact.email().contains("@")) {
            notificationService.envoyer(new EnvoyerNotificationRequest(
                    membreId, groupeId, Canal.EMAIL, type + "_EMAIL", titre, contenu, referenceObjet, typeObjet, contact.email()
            ));
        }

        if (whatsAppCloudService != null && whatsAppCloudService.isRappelActif()
                && contact.telephone() != null && !contact.telephone().isBlank()) {
            notificationService.envoyer(new EnvoyerNotificationRequest(
                    membreId, groupeId, Canal.SMS, type + "_WHATSAPP", titre, contenu, referenceObjet, typeObjet, contact.telephone()
            ));
        }
    }

    @SuppressWarnings("unchecked")
    private List<UUID> listerMembresActifsGroupe(UUID groupeId) {
        try {
            Map<String, Object> resp = restClient.get()
                    .uri(gouvernanceUrl + "/api/v1/groupes/{groupeId}/membres", groupeId)
                    .retrieve()
                    .body(Map.class);
            List<UUID> ids = new ArrayList<>();
            for (Map<String, Object> m : extractDataList(resp)) {
                String statut = str(m.get("statut"), "ACTIF");
                if (!"ACTIF".equalsIgnoreCase(statut)) {
                    continue;
                }
                UUID id = parseUuid(m.get("membreId"));
                if (id != null) {
                    ids.add(id);
                }
            }
            return ids;
        } catch (Exception ex) {
            return List.of();
        }
    }

    @SuppressWarnings("unchecked")
    private ContactUtilisateur resoudreContactUtilisateur(UUID utilisateurId) {
        String[] endpoints = {
                identiteUrl + "/api/v1/membres/{id}",
                identiteUrl + "/api/v1/membres/auth/{id}"
        };
        for (String uri : endpoints) {
            try {
                Map<String, Object> resp = restClient.get()
                        .uri(uri, utilisateurId)
                        .retrieve()
                        .body(Map.class);
                Object data = resp != null ? resp.get("data") : null;
                if (data instanceof Map<?, ?> map) {
                    String email = map.get("email") != null ? map.get("email").toString() : null;
                    String tel = map.get("telephone") != null ? map.get("telephone").toString() : null;
                    if ((email != null && !email.isBlank()) || (tel != null && !tel.isBlank())) {
                        return new ContactUtilisateur(email, tel);
                    }
                }
            } catch (Exception ignored) {
                // Essayer le endpoint alternatif (ID membre vs ID auth)
            }
        }
        return new ContactUtilisateur(null, null);
    }

    @SuppressWarnings("unchecked")
    private List<Map<String, Object>> extractDataList(Map<String, Object> resp) {
        Object data = resp != null ? resp.get("data") : null;
        if (!(data instanceof List<?> list)) {
            return List.of();
        }
        List<Map<String, Object>> result = new ArrayList<>();
        for (Object item : list) {
            if (item instanceof Map<?, ?> map) {
                result.add((Map<String, Object>) map);
            }
        }
        return result;
    }

    private UUID parseUuid(Object raw) {
        if (raw == null) {
            return null;
        }
        try {
            return UUID.fromString(raw.toString());
        } catch (IllegalArgumentException ex) {
            return null;
        }
    }

    private String str(Object raw, String fallback) {
        return raw != null && !raw.toString().isBlank() ? raw.toString() : fallback;
    }
}
