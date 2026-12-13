package com.njangi.finances.security;

import com.njangi.finances.exception.QuotaForfaitDepasseException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestClient;

import java.time.Instant;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Contrôle serveur des fonctionnalités par forfait SaaS côté ms-finances (F-35b).
 * Interroge ms-engagement via Eureka (zéro jointure SQL inter-schémas) avec cache court (30s)
 * et tolérance aux pannes (fail-open).
 */
@Service
public class SaasQuotaFinancesService {

    private static final Logger log = LoggerFactory.getLogger(SaasQuotaFinancesService.class);
    private static final long CACHE_TTL_SECONDS = 30L;

    public record DroitsFinancesCache(
            String planEffectif,
            String planLibelle,
            boolean estExpire,
            boolean accesNjangiV2,
            boolean accesImportExcel,
            Instant expireLe
    ) {}

    private final RestClient restClient;
    private final boolean enforcementEnabled;
    private final String engagementBaseUrl;
    private final Map<UUID, DroitsFinancesCache> cache = new ConcurrentHashMap<>();

    @Autowired
    public SaasQuotaFinancesService(
            @Qualifier("engagementRestClient") RestClient restClient,
            @Value("${njangi.saas.enforcement.enabled:true}") boolean enforcementEnabled,
            @Value("${njangi.services.engagement-url:http://ms-engagement}") String engagementBaseUrl
    ) {
        this.restClient = restClient;
        this.enforcementEnabled = enforcementEnabled;
        this.engagementBaseUrl = engagementBaseUrl;
    }

    public void verifierFonctionnalite(UUID groupeId, String codeFonctionnalite, String libelleFonctionnalite) {
        if (!enforcementEnabled || groupeId == null) {
            return;
        }
        DroitsFinancesCache droits = chargerDroits(groupeId);
        if (droits == null) {
            return;
        }

        String code = codeFonctionnalite != null ? codeFonctionnalite.trim().toUpperCase(Locale.ROOT) : "";
        boolean autorise = switch (code) {
            case "NJANGI_V2" -> droits.accesNjangiV2();
            case "IMPORT_EXCEL" -> droits.accesImportExcel();
            default -> true;
        };

        if (!autorise) {
            String suffixe = droits.estExpire()
                    ? " Votre abonnement précédent a expiré : renouvelez-le dans /abonnements."
                    : " Activez l'essai gratuit 14 jours du forfait Association Pro dans /abonnements.";
            String msg = String.format(
                    "La fonctionnalité « %s » nécessite le forfait Association Pro ou Fédération (forfait effectif actuel : %s).%s",
                    libelleFonctionnalite, droits.planLibelle(), suffixe
            );
            throw new QuotaForfaitDepasseException(msg, droits.planEffectif(), "PRO", code);
        }
    }

    @SuppressWarnings("unchecked")
    DroitsFinancesCache chargerDroits(UUID groupeId) {
        DroitsFinancesCache cached = cache.get(groupeId);
        Instant now = Instant.now();
        if (cached != null && cached.expireLe().isAfter(now)) {
            return cached;
        }

        try {
            Map<String, Object> response = restClient.get()
                    .uri(engagementBaseUrl + "/api/v1/statistiques/saas/groupe/{groupeId}/droits", groupeId)
                    .retrieve()
                    .body(Map.class);

            Object dataObj = response != null ? response.get("data") : null;
            if (!(dataObj instanceof Map<?, ?> data)) {
                return null;
            }

            DroitsFinancesCache droits = new DroitsFinancesCache(
                    str(data.get("planEffectif"), "GRATUIT"),
                    str(data.get("planLibelle"), "Découverte"),
                    bool(data.get("estExpire"), false),
                    bool(data.get("accesNjangiV2"), false),
                    bool(data.get("accesImportExcel"), false),
                    now.plusSeconds(CACHE_TTL_SECONDS)
            );
            cache.put(groupeId, droits);
            return droits;
        } catch (Exception ex) {
            log.warn("[SAAS-QUOTA-FINANCES] Vérification indisponible pour groupe={} (mode fail-open) : {}",
                    groupeId, ex.getMessage());
            return null;
        }
    }

    private String str(Object raw, String fallback) {
        return raw != null && !raw.toString().isBlank() ? raw.toString() : fallback;
    }

    private boolean bool(Object raw, boolean fallback) {
        if (raw instanceof Boolean b) {
            return b;
        }
        return raw != null ? Boolean.parseBoolean(raw.toString()) : fallback;
    }
}
