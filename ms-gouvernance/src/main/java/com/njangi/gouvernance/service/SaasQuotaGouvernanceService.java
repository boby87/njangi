package com.njangi.gouvernance.service;

import com.njangi.gouvernance.exception.QuotaForfaitDepasseException;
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
 * Contrôle serveur des quotas et fonctionnalités par forfait SaaS côté ms-gouvernance (F-35b).
 * Interroge ms-engagement via Eureka (zéro jointure SQL inter-schémas) avec cache court (30s)
 * et tolérance aux pannes (fail-open) afin de ne jamais bloquer une séance en direct.
 */
@Service
public class SaasQuotaGouvernanceService {

    private static final Logger log = LoggerFactory.getLogger(SaasQuotaGouvernanceService.class);
    private static final long CACHE_TTL_SECONDS = 30L;

    public record DroitsForfaitCache(
            String planEffectif,
            String planLibelle,
            boolean actif,
            boolean estExpire,
            int limiteMembres,
            boolean accesVitrine,
            boolean accesImportExcel,
            boolean accesSondages,
            Instant expireLe
    ) {}

    private final RestClient restClient;
    private final boolean enforcementEnabled;
    private final String engagementBaseUrl;
    private final Map<UUID, DroitsForfaitCache> cache = new ConcurrentHashMap<>();

    @Autowired
    public SaasQuotaGouvernanceService(
            @Qualifier("engagementRestClient") RestClient restClient,
            @Value("${njangi.saas.enforcement.enabled:true}") boolean enforcementEnabled,
            @Value("${njangi.services.engagement-url:http://ms-engagement}") String engagementBaseUrl
    ) {
        this.restClient = restClient;
        this.enforcementEnabled = enforcementEnabled;
        this.engagementBaseUrl = engagementBaseUrl;
    }

    public void verifierQuotaMembres(UUID groupeId, long effectifCible) {
        if (!enforcementEnabled || groupeId == null) {
            return;
        }
        DroitsForfaitCache droits = chargerDroits(groupeId);
        if (droits == null) {
            return;
        }
        if (effectifCible > droits.limiteMembres()) {
            String requis = effectifCible <= 60 ? "PRO" : "FEDERATION";
            String msg = String.format(
                    "Limite du forfait %s atteinte (%d membres max). Passez au forfait %s (essai gratuit 14 jours disponible dans /abonnements) pour ajouter davantage de membres.",
                    droits.planLibelle(), droits.limiteMembres(), requis
            );
            throw new QuotaForfaitDepasseException(msg, droits.planEffectif(), requis, "QUOTA_MEMBRES");
        }
    }

    public void verifierFonctionnalite(UUID groupeId, String codeFonctionnalite, String libelleFonctionnalite) {
        if (!enforcementEnabled || groupeId == null) {
            return;
        }
        DroitsForfaitCache droits = chargerDroits(groupeId);
        if (droits == null) {
            return;
        }

        String code = codeFonctionnalite != null ? codeFonctionnalite.trim().toUpperCase(Locale.ROOT) : "";
        boolean autorise = switch (code) {
            case "VITRINE" -> droits.accesVitrine();
            case "IMPORT_EXCEL" -> droits.accesImportExcel();
            case "SONDAGES" -> droits.accesSondages();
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
    DroitsForfaitCache chargerDroits(UUID groupeId) {
        DroitsForfaitCache cached = cache.get(groupeId);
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

            DroitsForfaitCache droits = new DroitsForfaitCache(
                    str(data.get("planEffectif"), "GRATUIT"),
                    str(data.get("planLibelle"), "Découverte"),
                    bool(data.get("actif"), true),
                    bool(data.get("estExpire"), false),
                    intVal(data.get("limiteMembres"), 15),
                    bool(data.get("accesVitrine"), false),
                    bool(data.get("accesImportExcel"), false),
                    bool(data.get("accesSondages"), false),
                    now.plusSeconds(CACHE_TTL_SECONDS)
            );
            cache.put(groupeId, droits);
            return droits;
        } catch (Exception ex) {
            log.warn("[SAAS-QUOTA] Vérification indisponible pour groupe={} (mode résilient fail-open) : {}",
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

    private int intVal(Object raw, int fallback) {
        if (raw instanceof Number n) {
            return n.intValue();
        }
        if (raw != null) {
            try {
                return Integer.parseInt(raw.toString());
            } catch (NumberFormatException ignored) {
                return fallback;
            }
        }
        return fallback;
    }
}
