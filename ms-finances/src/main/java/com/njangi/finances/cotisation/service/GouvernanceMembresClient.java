package com.njangi.finances.cotisation.service;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestClient;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Client Eureka vers ms-gouvernance pour récupérer les membres actifs d'un groupe
 * lors de la génération automatique des cotisations de séance (F-08, zéro jointure SQL inter-schémas).
 */
@Service
public class GouvernanceMembresClient {

    private static final Logger log = LoggerFactory.getLogger(GouvernanceMembresClient.class);

    private final RestClient restClient;
    private final String gouvernanceBaseUrl;

    @Autowired
    public GouvernanceMembresClient(
            @Qualifier("gouvernanceRestClient") RestClient restClient,
            @Value("${njangi.services.gouvernance-url:http://ms-gouvernance}") String gouvernanceBaseUrl
    ) {
        this.restClient = restClient;
        this.gouvernanceBaseUrl = gouvernanceBaseUrl;
    }

    @SuppressWarnings("unchecked")
    public List<UUID> listerMembresActifsIds(UUID groupeId) {
        if (groupeId == null) {
            return List.of();
        }
        try {
            Map<String, Object> response = restClient.get()
                    .uri(gouvernanceBaseUrl + "/api/v1/groupes/{groupeId}/membres", groupeId)
                    .retrieve()
                    .body(Map.class);

            Object dataObj = response != null ? response.get("data") : null;
            if (!(dataObj instanceof List<?> list)) {
                return List.of();
            }

            List<UUID> ids = new ArrayList<>();
            for (Object item : list) {
                if (item instanceof Map<?, ?> map) {
                    Object statutObj = map.get("statut");
                    String statut = statutObj != null ? statutObj.toString() : "ACTIF";
                    if (!"ACTIF".equalsIgnoreCase(statut)) {
                        continue;
                    }
                    Object membreIdObj = map.get("membreId");
                    if (membreIdObj != null) {
                        try {
                            ids.add(UUID.fromString(membreIdObj.toString()));
                        } catch (IllegalArgumentException ignored) {
                            // Ignorer un UUID mal formé
                        }
                    }
                }
            }
            return ids;
        } catch (Exception ex) {
            log.warn("Impossible de récupérer les membres actifs du groupe {} auprès de ms-gouvernance : {}",
                    groupeId, ex.getMessage());
            return List.of();
        }
    }
}
