package com.njangi.gouvernance.service;

import com.njangi.gouvernance.exception.QuotaForfaitDepasseException;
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
class SaasQuotaGouvernanceServiceTest {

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

    private SaasQuotaGouvernanceService service;

    @BeforeEach
    void setUp() {
        service = new SaasQuotaGouvernanceService(restClient, true, "http://ms-engagement");
    }

    @Test
    void verifierQuotaMembres_forfaitGratuitDepasse15_leveQuotaForfaitDepasseException() {
        UUID groupeId = UUID.randomUUID();
        mockDroitsResponse(Map.of(
                "planEffectif", "GRATUIT",
                "planLibelle", "Découverte",
                "actif", true,
                "estExpire", false,
                "limiteMembres", 15,
                "accesVitrine", false,
                "accesImportExcel", false,
                "accesSondages", false
        ));

        assertThatCode(() -> service.verifierQuotaMembres(groupeId, 15)).doesNotThrowAnyException();

        assertThatThrownBy(() -> service.verifierQuotaMembres(groupeId, 16))
                .isInstanceOf(QuotaForfaitDepasseException.class)
                .hasMessageContaining("15 membres max")
                .hasMessageContaining("PRO");
    }

    @Test
    void verifierFonctionnalite_importExcelEnGratuit_estBloqueMaisAutoriseEnPro() {
        UUID groupeGratuit = UUID.randomUUID();
        mockDroitsResponse(Map.of(
                "planEffectif", "GRATUIT",
                "planLibelle", "Découverte",
                "actif", true,
                "estExpire", false,
                "limiteMembres", 15,
                "accesVitrine", false,
                "accesImportExcel", false,
                "accesSondages", false
        ));

        assertThatThrownBy(() -> service.verifierFonctionnalite(groupeGratuit, "IMPORT_EXCEL", "Assistant d'Import Excel"))
                .isInstanceOf(QuotaForfaitDepasseException.class)
                .hasMessageContaining("Association Pro");

        UUID groupePro = UUID.randomUUID();
        mockDroitsResponse(Map.of(
                "planEffectif", "PRO",
                "planLibelle", "Association Pro",
                "actif", true,
                "estExpire", false,
                "limiteMembres", 60,
                "accesVitrine", true,
                "accesImportExcel", true,
                "accesSondages", true
        ));

        assertThatCode(() -> service.verifierFonctionnalite(groupePro, "IMPORT_EXCEL", "Assistant d'Import Excel"))
                .doesNotThrowAnyException();
        assertThatCode(() -> service.verifierQuotaMembres(groupePro, 45))
                .doesNotThrowAnyException();
    }

    @Test
    void verifierQuotaMembres_erreurReseauEngagement_modeResilientFailOpen() {
        UUID groupeId = UUID.randomUUID();
        when(restClient.get()).thenThrow(new RuntimeException("ms-engagement indisponible"));

        assertThatCode(() -> service.verifierQuotaMembres(groupeId, 20))
                .doesNotThrowAnyException();
    }

    @SuppressWarnings("unchecked")
    private void mockDroitsResponse(Map<String, Object> data) {
        when(restClient.get()).thenReturn(uriSpec);
        when(uriSpec.uri(anyString(), any(Object.class))).thenReturn(headersSpec);
        when(headersSpec.retrieve()).thenReturn(responseSpec);
        when(responseSpec.body(Map.class)).thenReturn(Map.of("success", true, "data", data));
    }
}
