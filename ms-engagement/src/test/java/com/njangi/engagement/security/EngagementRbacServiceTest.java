package com.njangi.engagement.security;

import com.njangi.engagement.exception.ForbiddenAccessException;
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
class EngagementRbacServiceTest {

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

    private EngagementRbacService service;

    @BeforeEach
    void setUp() {
        service = new EngagementRbacService(restClient, true, "http://ms-gouvernance", "admin@njangi.cm");
    }

    @Test
    void verifierProprietaireOuSuperAdmin_bloqueAutreUtilisateurEtAutoriseProprietaireOuAdmin() {
        UUID u1 = UUID.randomUUID();
        UUID u2 = UUID.randomUUID();

        assertThatCode(() -> service.verifierProprietaireOuSuperAdmin(u1, u1, "membre@njangi.cm"))
                .doesNotThrowAnyException();
        assertThatCode(() -> service.verifierProprietaireOuSuperAdmin(u1, u2, "admin@njangi.cm"))
                .doesNotThrowAnyException();
        assertThatThrownBy(() -> service.verifierProprietaireOuSuperAdmin(u1, u2, "membre@njangi.cm"))
                .isInstanceOf(ForbiddenAccessException.class);
    }

    @Test
    void verifierRoleDansGroupe_refuseSimpleMembreEtAutorisePresident() {
        UUID groupeId = UUID.randomUUID();
        UUID membreId = UUID.randomUUID();

        mockRole("MEMBRE", "ACTIF");
        assertThatThrownBy(() -> service.verifierRoleDansGroupe(groupeId, membreId, "u@test.cm", "PRESIDENT", "TRESORIER"))
                .isInstanceOf(ForbiddenAccessException.class)
                .hasMessageContaining("PRESIDENT");

        mockRole("PRESIDENT", "ACTIF");
        assertThatCode(() -> service.verifierRoleDansGroupe(groupeId, membreId, "u@test.cm", "PRESIDENT", "TRESORIER"))
                .doesNotThrowAnyException();
    }

    @Test
    void verifierSuperAdmin_bloqueNonAdmin() {
        assertThatThrownBy(() -> service.verifierSuperAdmin("inconnu@test.cm"))
                .isInstanceOf(ForbiddenAccessException.class);
        assertThatCode(() -> service.verifierSuperAdmin("ADMIN@njangi.cm"))
                .doesNotThrowAnyException();
    }

    @SuppressWarnings("unchecked")
    private void mockRole(String role, String statut) {
        when(restClient.get()).thenReturn(uriSpec);
        when(uriSpec.uri(anyString(), any(Object.class), any(Object.class))).thenReturn(headersSpec);
        when(headersSpec.retrieve()).thenReturn(responseSpec);
        when(responseSpec.body(Map.class)).thenReturn(Map.of(
                "success", true,
                "data", Map.of("role", role, "statut", statut)
        ));
    }
}
