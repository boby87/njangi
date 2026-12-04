package com.njangi.engagement.notification.service;

import com.njangi.engagement.notification.entity.Canal;
import com.njangi.engagement.notification.entity.Notification;
import com.njangi.engagement.notification.entity.StatutNotification;
import com.njangi.engagement.notification.repository.NotificationRepository;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class RappelNotificationSchedulerTest {

    @Mock
    private NotificationRepository notificationRepository;
    @Mock
    private EmailService emailService;

    @Test
    @DisplayName("Reprend automatiquement les emails en échec et marque ENVOYEE")
    void testRepriseEmailsEnEchec() {
        Notification failed = new Notification();
        failed.setId(UUID.randomUUID());
        failed.setCanal(Canal.EMAIL);
        failed.setStatut(StatutNotification.ECHEC);
        failed.setDestinataireContact("membre@njangi.cm");
        failed.setTitre("Rappel séance");
        failed.setContenu("Séance dans 3 jours");

        when(notificationRepository.findByStatut(StatutNotification.ECHEC)).thenReturn(List.of(failed));
        when(emailService.envoyerEmail("membre@njangi.cm", "Rappel séance", "Séance dans 3 jours"))
                .thenReturn(true);
        when(notificationRepository.save(any(Notification.class))).thenAnswer(inv -> inv.getArgument(0));

        RappelNotificationScheduler scheduler = new RappelNotificationScheduler(
                notificationRepository, emailService, true
        );

        RappelNotificationScheduler.RappelsExecutionResult result = scheduler.executerRappelsProgrammes();

        assertEquals(1, result.emailsRepris());
        assertEquals(0, result.rappelsReunionJ3());
        assertEquals(0, result.rappelsCotisationJ2());
        assertEquals(StatutNotification.ENVOYEE, failed.getStatut());
        verify(notificationRepository).save(failed);
    }

    @Test
    @DisplayName("Ne fait rien quand le planificateur est désactivé")
    void testPlanificateurDesactive() {
        RappelNotificationScheduler scheduler = new RappelNotificationScheduler(
                notificationRepository, emailService, false
        );

        scheduler.traiterRappelsEtReprisesEmail();

        verifyNoInteractions(notificationRepository, emailService);
    }
}
