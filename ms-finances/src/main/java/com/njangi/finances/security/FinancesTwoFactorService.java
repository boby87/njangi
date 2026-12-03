package com.njangi.finances.security;

import com.njangi.finances.exception.BusinessException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Service;
import org.springframework.web.client.HttpClientErrorException;
import org.springframework.web.client.RestClient;

import java.util.Map;
import java.util.UUID;

/**
 * Vérification 2FA (OTP à usage unique) avant les opérations financières critiques (F-23b),
 * notamment le décaissement d'un pot rotatif.
 * Interroge ms-identite via Eureka (lb://ms-identite) en propageant l'en-tête Authorization.
 */
@Service
public class FinancesTwoFactorService {

    private static final Logger log = LoggerFactory.getLogger(FinancesTwoFactorService.class);

    private final RestClient restClient;
    private final boolean potDisbursementRequired;
    private final String identiteBaseUrl;

    @Autowired
    public FinancesTwoFactorService(
            @Qualifier("identiteRestClient") RestClient restClient,
            @Value("${njangi.two-factor.pot-disbursement-required:true}") boolean potDisbursementRequired,
            @Value("${njangi.services.identite-url:http://ms-identite}") String identiteBaseUrl
    ) {
        this.restClient = restClient;
        this.potDisbursementRequired = potDisbursementRequired;
        this.identiteBaseUrl = identiteBaseUrl;
    }

    @SuppressWarnings("unchecked")
    public void verifierOtpDecaissement(UUID acteurId, String authHeader, String codeOtp) {
        if (!potDisbursementRequired || acteurId == null) {
            return;
        }
        if (codeOtp == null || codeOtp.isBlank()) {
            throw new BusinessException(
                    "Code de sécurité 2FA (OTP) obligatoire pour décaisser un pot. "
                            + "Demandez un code via /api/v1/auth/2fa/demander puis réessayez."
            );
        }

        try {
            RestClient.RequestBodySpec req = restClient.post()
                    .uri(identiteBaseUrl + "/api/v1/auth/2fa/verifier")
                    .contentType(MediaType.APPLICATION_JSON);

            if (authHeader != null && !authHeader.isBlank()) {
                req = req.header(HttpHeaders.AUTHORIZATION, authHeader);
            }
            req = req.header("X-User-Id", acteurId.toString());

            Map<String, Object> body = Map.of(
                    "utilisateurId", acteurId.toString(),
                    "codeOtp", codeOtp.trim()
            );

            Map<String, Object> response = req.body(body)
                    .retrieve()
                    .body(Map.class);

            boolean success = response != null && Boolean.TRUE.equals(response.get("success"))
                    && Boolean.TRUE.equals(response.get("data"));

            if (!success) {
                throw new BusinessException("Code OTP 2FA invalide ou expiré. Décaissement refusé.");
            }
            log.info("Vérification 2FA réussie pour le décaissement par acteur={}", acteurId);
        } catch (BusinessException ex) {
            throw ex;
        } catch (HttpClientErrorException ex) {
            log.warn("Rejet 2FA côté ms-identite pour acteur={} : HTTP {}", acteurId, ex.getStatusCode());
            throw new BusinessException("Code OTP 2FA incorrect ou expiré. Veuillez demander un nouveau code.");
        } catch (Exception ex) {
            log.error("Erreur lors de la vérification 2FA auprès de ms-identite : {}", ex.getMessage());
            throw new BusinessException("Service de vérification 2FA temporairement indisponible. Décaissement suspendu.");
        }
    }
}
