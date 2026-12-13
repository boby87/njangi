package com.njangi.engagement.security;

import com.njangi.engagement.exception.ForbiddenAccessException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.web.client.HttpClientErrorException;
import org.springframework.web.client.RestClient;

import java.util.*;
import java.util.stream.Collectors;

/**
 * Contrôle RBAC & Super-Admin côté ms-engagement (F-23e).
 * Vérifie les rôles par groupe auprès de ms-gouvernance via Eureka (zéro jointure SQL inter-schémas)
 * afin d'empêcher tout abus d'envoi WhatsApp/Email ou modification SaaS par un membre non habilité.
 */
@Service
public class EngagementRbacService {

    private static final Logger log = LoggerFactory.getLogger(EngagementRbacService.class);

    private final RestClient eurekaRestClient;
    private final boolean rbacEnabled;
    private final String gouvernanceBaseUrl;
    private final Set<String> superAdminEmails;

    @Autowired
    public EngagementRbacService(
            @Qualifier("eurekaRestClient") RestClient eurekaRestClient,
            @Value("${njangi.rbac.enabled:true}") boolean rbacEnabled,
            @Value("${njangi.services.gouvernance-url:http://ms-gouvernance}") String gouvernanceBaseUrl,
            @Value("${njangi.saas.super-admin-emails:fokoutghislain@gmail.com}") String superAdminEmailsCsv
    ) {
        this.eurekaRestClient = eurekaRestClient;
        this.rbacEnabled = rbacEnabled;
        this.gouvernanceBaseUrl = gouvernanceBaseUrl;
        this.superAdminEmails = parseEmails(superAdminEmailsCsv);
    }

    public boolean estSuperAdmin(String email) {
        if (email == null || email.isBlank()) {
            return false;
        }
        return superAdminEmails.contains(email.trim().toLowerCase(Locale.ROOT));
    }

    public void verifierSuperAdmin(String email) {
        if (!estSuperAdmin(email)) {
            throw new ForbiddenAccessException(
                    "Accès refusé : cette action est strictement réservée aux Super-Administrateurs Njangi.");
        }
    }

    public void verifierProprietaireOuSuperAdmin(UUID destinataireId, UUID acteurId, String acteurEmail) {
        if (!rbacEnabled || acteurId == null) {
            return;
        }
        if (acteurId.equals(destinataireId) || estSuperAdmin(acteurEmail)) {
            return;
        }
        throw new ForbiddenAccessException(
                "Accès refusé : vous ne pouvez consulter ou modifier que vos propres notifications.");
    }

    @SuppressWarnings("unchecked")
    public void verifierRoleDansGroupe(
            UUID groupeId,
            UUID acteurId,
            String acteurEmail,
            String... rolesAutorises
    ) {
        if (!rbacEnabled || acteurId == null) {
            return;
        }
        if (estSuperAdmin(acteurEmail)) {
            return;
        }
        if (groupeId == null) {
            throw new ForbiddenAccessException(
                    "Accès refusé : un identifiant de groupe valide est requis pour cette action.");
        }

        try {
            Map<String, Object> response = eurekaRestClient.get()
                    .uri(gouvernanceBaseUrl + "/api/v1/groupes/{groupeId}/membres/{membreId}/role", groupeId, acteurId)
                    .retrieve()
                    .body(Map.class);

            Object dataObj = response != null ? response.get("data") : null;
            if (!(dataObj instanceof Map<?, ?> data)) {
                throw new ForbiddenAccessException(
                        "Accès refusé : impossible de vérifier votre rôle dans cette tontine.");
            }

            String statut = data.get("statut") != null ? data.get("statut").toString() : "";
            String role = data.get("role") != null ? data.get("role").toString() : "";

            if (!"ACTIF".equalsIgnoreCase(statut)) {
                throw new ForbiddenAccessException(
                        "Accès refusé : votre statut dans cette tontine est " + statut + ".");
            }

            Set<String> autorises = Arrays.stream(rolesAutorises)
                    .map(r -> r.toUpperCase(Locale.ROOT))
                    .collect(Collectors.toSet());

            if (!autorises.contains(role.toUpperCase(Locale.ROOT))) {
                String liste = String.join(", ", rolesAutorises);
                throw new ForbiddenAccessException(
                        "Accès refusé : action réservée aux rôles [" + liste + "] (votre rôle actuel : " + role + ").");
            }
        } catch (ForbiddenAccessException ex) {
            throw ex;
        } catch (HttpClientErrorException.NotFound ex) {
            throw new ForbiddenAccessException("Accès refusé : vous n'êtes pas membre de cette tontine.");
        } catch (Exception ex) {
            log.error("[ENGAGEMENT-RBAC] Échec vérification rôle groupe={} user={} : {}",
                    groupeId, acteurId, ex.getMessage());
            throw new ForbiddenAccessException(
                    "Vérification des droits temporairement indisponible. Réessayez dans un instant.");
        }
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
}
