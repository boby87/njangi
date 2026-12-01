package com.njangi.finances.security;

import com.njangi.finances.exception.ForbiddenException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.web.client.HttpClientErrorException;
import org.springframework.web.client.RestClient;

import java.util.Arrays;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

/**
 * Contrôle RBAC serveur côté ms-finances (F-23d).
 * Interroge ms-gouvernance via Eureka (zéro jointure SQL inter-schémas) pour vérifier
 * le rôle réel de l'utilisateur authentifié (en-tête X-User-Id injecté par l'API Gateway).
 */
@Service
public class FinancesRbacService {

    private static final Logger log = LoggerFactory.getLogger(FinancesRbacService.class);

    private final RestClient restClient;
    private final boolean rbacEnabled;
    private final String gouvernanceBaseUrl;

    @Autowired
    public FinancesRbacService(
            @Qualifier("gouvernanceRestClient") RestClient restClient,
            @Value("${njangi.rbac.enabled:true}") boolean rbacEnabled,
            @Value("${njangi.services.gouvernance-url:http://ms-gouvernance}") String gouvernanceBaseUrl
    ) {
        this.restClient = restClient;
        this.rbacEnabled = rbacEnabled;
        this.gouvernanceBaseUrl = gouvernanceBaseUrl;
    }

    @SuppressWarnings("unchecked")
    public void verifierRole(UUID groupeId, UUID acteurId, String... rolesAutorises) {
        if (!rbacEnabled || groupeId == null || acteurId == null) {
            return;
        }

        try {
            Map<String, Object> response = restClient.get()
                    .uri(gouvernanceBaseUrl + "/api/v1/groupes/{groupeId}/membres/{membreId}/role", groupeId, acteurId)
                    .retrieve()
                    .body(Map.class);

            Object dataObj = response != null ? response.get("data") : null;
            if (!(dataObj instanceof Map<?, ?> data)) {
                throw new ForbiddenException("Accès refusé : impossible de vérifier votre appartenance à cette tontine.");
            }

            String statut = data.get("statut") != null ? data.get("statut").toString() : "";
            String role = data.get("role") != null ? data.get("role").toString() : "";

            if (!"ACTIF".equalsIgnoreCase(statut)) {
                throw new ForbiddenException("Accès refusé : votre statut dans cette tontine est " + statut + ".");
            }

            Set<String> autorises = Arrays.stream(rolesAutorises)
                    .map(String::toUpperCase)
                    .collect(Collectors.toSet());

            if (!autorises.contains(role.toUpperCase())) {
                String liste = String.join(", ", rolesAutorises);
                throw new ForbiddenException(
                        "Accès refusé : cette action financière est réservée aux rôles [" + liste
                                + "] (votre rôle actuel : " + role + ").");
            }
        } catch (ForbiddenException ex) {
            throw ex;
        } catch (HttpClientErrorException.NotFound ex) {
            throw new ForbiddenException("Accès refusé : vous n'êtes pas membre de cette tontine.");
        } catch (Exception ex) {
            log.error("Échec de vérification RBAC auprès de ms-gouvernance pour groupe={} user={} : {}",
                    groupeId, acteurId, ex.getMessage());
            throw new ForbiddenException("Vérification des droits temporairement indisponible. Réessayez.");
        }
    }
}
