package com.njangi.finances.event;

import com.njangi.finances.cotisation.dto.GenererCotisationsReunionRequest;
import com.njangi.finances.cotisation.service.CotisationService;
import com.njangi.finances.cotisation.service.GouvernanceMembresClient;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.messaging.handler.annotation.Payload;
import org.springframework.stereotype.Component;

import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Consommateur Kafka côté ms-finances pour automatiser la génération des cotisations
 * obligatoires dès l'ouverture d'une séance de réunion (REUNION_DEMARREE — F-08).
 */
@Component
public class GouvernanceEventsConsumer {

    private static final Logger log = LoggerFactory.getLogger(GouvernanceEventsConsumer.class);

    private final CotisationService cotisationService;
    private final GouvernanceMembresClient gouvernanceMembresClient;

    public GouvernanceEventsConsumer(CotisationService cotisationService,
                                     GouvernanceMembresClient gouvernanceMembresClient) {
        this.cotisationService = cotisationService;
        this.gouvernanceMembresClient = gouvernanceMembresClient;
    }

    @KafkaListener(topics = "gouvernance.events", groupId = "ms-finances-group")
    public void onGouvernanceEvent(@Payload DomainEvent event) {
        if (event == null || !"REUNION_DEMARREE".equals(event.eventType())) {
            return;
        }

        UUID groupeId = event.groupeId();
        UUID reunionId = extraireReunionId(event.payload());
        if (groupeId == null || reunionId == null) {
            log.warn("Événement REUNION_DEMARREE incomplet (groupeId={}, reunionId={}), génération ignorée",
                    groupeId, reunionId);
            return;
        }

        try {
            List<UUID> membresActifs = gouvernanceMembresClient.listerMembresActifsIds(groupeId);
            if (membresActifs.isEmpty()) {
                log.info("Aucun membre actif trouvé pour groupe={} lors de REUNION_DEMARREE {}", groupeId, reunionId);
                return;
            }
            var creees = cotisationService.genererCotisationsPourReunion(
                    new GenererCotisationsReunionRequest(
                            groupeId,
                            reunionId,
                            membresActifs,
                            LocalDate.now().plusDays(7)
                    )
            );
            log.info("Génération automatique F-08 : {} cotisations créées au démarrage de la réunion {} (groupe={})",
                    creees.size(), reunionId, groupeId);
        } catch (Exception ex) {
            log.error("Erreur lors de la génération automatique des cotisations pour réunion={} : {}",
                    reunionId, ex.getMessage(), ex);
        }
    }

    private UUID extraireReunionId(Map<String, Object> payload) {
        if (payload == null || payload.get("reunionId") == null) {
            return null;
        }
        try {
            return UUID.fromString(payload.get("reunionId").toString());
        } catch (IllegalArgumentException ex) {
            return null;
        }
    }
}
