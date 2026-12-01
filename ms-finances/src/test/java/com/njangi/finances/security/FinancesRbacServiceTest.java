package com.njangi.finances.security;

import com.njangi.finances.exception.ForbiddenException;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;

import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withResourceNotFound;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

class FinancesRbacServiceTest {

    @Test
    @DisplayName("Autorise un TRESORIER actif à valider un paiement Cash")
    void testAutoriseTresorierActif() {
        RestClient.Builder builder = RestClient.builder();
        MockRestServiceServer server = MockRestServiceServer.bindTo(builder).build();
        FinancesRbacService rbac = new FinancesRbacService(builder.build(), true, "http://ms-gouvernance");

        UUID groupeId = UUID.randomUUID();
        UUID userId = UUID.randomUUID();

        server.expect(requestTo("http://ms-gouvernance/api/v1/groupes/" + groupeId + "/membres/" + userId + "/role"))
                .andRespond(withSuccess("""
                        {"success":true,"data":{"role":"TRESORIER","statut":"ACTIF"}}
                        """, MediaType.APPLICATION_JSON));

        assertThatCode(() -> rbac.verifierRole(groupeId, userId, "TRESORIER", "PRESIDENT", "CREATEUR"))
                .doesNotThrowAnyException();
        server.verify();
    }

    @Test
    @DisplayName("Refuse (403) un simple MEMBRE tentant de valider un paiement ou décaisser un pot")
    void testRefuseMembreSimple() {
        RestClient.Builder builder = RestClient.builder();
        MockRestServiceServer server = MockRestServiceServer.bindTo(builder).build();
        FinancesRbacService rbac = new FinancesRbacService(builder.build(), true, "http://ms-gouvernance");

        UUID groupeId = UUID.randomUUID();
        UUID userId = UUID.randomUUID();

        server.expect(requestTo("http://ms-gouvernance/api/v1/groupes/" + groupeId + "/membres/" + userId + "/role"))
                .andRespond(withSuccess("""
                        {"success":true,"data":{"role":"MEMBRE","statut":"ACTIF"}}
                        """, MediaType.APPLICATION_JSON));

        assertThatThrownBy(() -> rbac.verifierRole(groupeId, userId, "TRESORIER", "PRESIDENT"))
                .isInstanceOf(ForbiddenException.class)
                .hasMessageContaining("MEMBRE");
        server.verify();
    }

    @Test
    @DisplayName("Refuse (403) un utilisateur étranger à la tontine (404 gouvernance)")
    void testRefuseNonMembre() {
        RestClient.Builder builder = RestClient.builder();
        MockRestServiceServer server = MockRestServiceServer.bindTo(builder).build();
        FinancesRbacService rbac = new FinancesRbacService(builder.build(), true, "http://ms-gouvernance");

        UUID groupeId = UUID.randomUUID();
        UUID userId = UUID.randomUUID();

        server.expect(requestTo("http://ms-gouvernance/api/v1/groupes/" + groupeId + "/membres/" + userId + "/role"))
                .andRespond(withResourceNotFound());

        assertThatThrownBy(() -> rbac.verifierRole(groupeId, userId, "PRESIDENT"))
                .isInstanceOf(ForbiddenException.class)
                .hasMessageContaining("pas membre");
        server.verify();
    }
}
