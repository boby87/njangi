package com.njangi.engagement.audit.service;

import com.njangi.engagement.audit.dto.AuditIntegriteDto;
import com.njangi.engagement.audit.dto.AuditLogDto;
import com.njangi.engagement.audit.entity.AuditLog;
import com.njangi.engagement.audit.repository.AuditLogRepository;
import com.njangi.engagement.event.DomainEvent;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import tools.jackson.databind.ObjectMapper;

import java.time.Instant;
import java.util.*;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class AuditLogServiceTest {

    @Mock
    private AuditLogRepository repository;

    private AuditLogService service;
    private List<AuditLog> store;

    @BeforeEach
    void setUp() {
        store = new ArrayList<>();
        service = new AuditLogService(repository, new ObjectMapper());
    }

    @Test
    @DisplayName("Enregistre une chaîne SHA-256 intègre et masque les codes OTP sensibles")
    void testChaineSha256EtMasquageSecrets() {
        when(repository.findTopByOrderByCreatedAtDescIdDesc()).thenAnswer(inv ->
                store.isEmpty() ? Optional.empty() : Optional.of(store.get(store.size() - 1)));
        when(repository.save(any(AuditLog.class))).thenAnswer(inv -> {
            AuditLog entity = inv.getArgument(0);
            entity.setId(UUID.randomUUID());
            store.add(entity);
            return entity;
        });
        when(repository.findAllByOrderByCreatedAtAscIdAsc()).thenAnswer(inv -> store);

        UUID groupeId = UUID.randomUUID();
        UUID acteurId = UUID.randomUUID();

        AuditLogDto first = service.enregistrerDepuisEvenement(new DomainEvent(
                UUID.randomUUID(), "OTP_DEMANDE", "ms-identite", groupeId, acteurId, Instant.now(),
                Map.of("code", "987654", "motif", "2FA_DECAISSEMENT_POT")
        ));

        AuditLogDto second = service.enregistrerDepuisEvenement(new DomainEvent(
                UUID.randomUUID(), "POT_VERSE", "ms-finances", groupeId, acteurId, Instant.now(),
                Map.of("montantNet", 250000, "modeVersement", "MTN_MOMO")
        ));

        assertThat(first.hashPrecedent()).isEqualTo(AuditLogService.GENESIS_HASH);
        assertThat(first.payloadJson()).doesNotContain("987654");
        assertThat(first.payloadJson()).contains("***MASQUE***");

        assertThat(second.hashPrecedent()).isEqualTo(first.hashEntree());
        assertThat(second.resume()).contains("250000");

        AuditIntegriteDto integrite = service.verifierIntegriteChaine();
        assertThat(integrite.integre()).isTrue();
        assertThat(integrite.totalEntrees()).isEqualTo(2);
        assertThat(integrite.anomalie()).isNull();

        // Simulation d'une troncature horodatage (nanosecondes Java -> microsecondes PostgreSQL) : le hash reste intègre
        AuditLogDto third = service.enregistrerDepuisEvenement(new DomainEvent(
                UUID.randomUUID(), "PAIEMENT_VALIDE", "ms-finances", groupeId, acteurId,
                Instant.parse("2026-12-09T12:34:56.789123456Z"),
                Map.of("montant", 50000)
        ));
        assertThat(third.occurredAt().getNano()).isZero();
        assertThat(service.verifierIntegriteChaine().integre()).isTrue();

        // Altération simulée sur la 1ère entrée
        store.get(0).setPayloadJson("{\"tampered\":true}");
        AuditIntegriteDto integriteCompromise = service.verifierIntegriteChaine();
        assertThat(integriteCompromise.integre()).isFalse();
        assertThat(integriteCompromise.anomalie()).contains("altérée");
    }
}
