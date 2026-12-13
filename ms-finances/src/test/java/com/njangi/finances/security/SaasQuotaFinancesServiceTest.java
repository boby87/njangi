package com.njangi.finances.security;

import com.njangi.finances.exception.QuotaForfaitDepasseException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.web.client.RestClient;

import java.util.Map;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class SaasQuotaFinancesServiceTest {

    @Mock
    private RestClient restClient;
    @Mock
    @SuppressWarnings("rawtypes")
    private RestClient.RequestHeadersUriSpec uriSpec;
    @Mock
    @SuppressWarnings("rawtypes")
    private RestClient.RequestHeadersSpec headersSpec;
    @Mock
    private RestClient.ResponseSpec responseSpec;

    private SaasQuotaFinancesService service;

    @BeforeEach
    void setUp() {
        service = new SaasQuotaFinancesService(restClient, true, "http://ms-engagement");
    }

    @Test
    void verifierFonctionnalite_njangiV2EnGratuit_estBloque() {
        UUID groupeId = UUID.randomUUID();
        mockDroits(Map.of(
                "planEffectif", "GRATUIT",
                "planLibelle", "Découverte",
                "estExpire", false,
                "accesNjangiV2", false,
                "accesImportExcel", false
        ));

        assertThatThrownBy(() -> service.verifierFonctionnalite(groupeId, "NJANGI_V2", "Prêts & Cassation"))
                .isInstanceOf(QuotaForfaitDepasseException.class)
                .hasMessageContaining("Association Pro");
    }

    @Test
    void verifierFonctionnalite_njangiV2EnPro_estAutorise() {
        UUID groupeId = UUID.randomUUID();
        mockDroits(Map.of(
                "planEffectif", "PRO",
                "planLibelle", "Association Pro",
                "estExpire", false,
                "accesNjangiV2", true,
                "accesImportExcel", true
        ));

        assertThatCode(() -> service.verifierFonctionnalite(groupeId, "NJANGI_V2", "Prêts & Cassation"))
                .doesNotThrowAnyException();
        assertThatCode(() -> service.verifierFonctionnalite(groupeId, "IMPORT_EXCEL", "Import Excel"))
                .doesNotThrowAnyException();
    }

    @Test
    void verifierFonctionnalite_engagementIndisponible_failOpen() {
        UUID groupeId = UUID.randomUUID();
        when(restClient.get()).thenThrow(new RuntimeException("Timeout Eureka"));

        assertThatCode(() -> service.verifierFonctionnalite(groupeId, "NJANGI_V2", "Prêts & Cassation"))
                .doesNotThrowAnyException();
    }

    @SuppressWarnings("unchecked")
    private void mockDroits(Map<String, Object> data) {
        when(restClient.get()).thenReturn(uriSpec);
        when(uriSpec.uri(anyString(), any(Object.class))).thenReturn(headersSpec);
        when(headersSpec.retrieve()).thenReturn(responseSpec);
        when(responseSpec.body(Map.class)).thenReturn(Map.of("success", true, "data", data));
    }
}
