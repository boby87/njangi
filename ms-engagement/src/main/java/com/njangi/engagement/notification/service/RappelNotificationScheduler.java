package com.njangi.engagement.notification.service;

import com.njangi.engagement.notification.entity.Canal;
import com.njangi.engagement.notification.entity.Notification;
import com.njangi.engagement.notification.entity.StatutNotification;
import com.njangi.engagement.notification.repository.NotificationRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.List;

/**
 * Planificateur quotidien de ré-expédition des emails en échec et rappels automatisés (F-17).
 * Cron configurable via NJANGI_RAPPELS_CRON (par défaut tous les jours à 08h00).
 */
@Component
public class RappelNotificationScheduler {

    private static final Logger log = LoggerFactory.getLogger(RappelNotificationScheduler.class);

    private final NotificationRepository notificationRepository;
    private final EmailService emailService;
    private final boolean enabled;

    public RappelNotificationScheduler(
            NotificationRepository notificationRepository,
            EmailService emailService,
            @Value("${njangi.scheduler.enabled:true}") boolean enabled
    ) {
        this.notificationRepository = notificationRepository;
        this.emailService = emailService;
        this.enabled = enabled;
    }

    @Scheduled(cron = "${njangi.scheduler.rappels-cron:0 0 8 * * *}")
    @Transactional
    public void traiterRappelsEtReprisesEmail() {
        if (!enabled) {
            return;
        }
        List<Notification> enEchec = notificationRepository.findByStatut(StatutNotification.ECHEC);
        int reprises = 0;
        for (Notification notif : enEchec) {
            if (notif.getCanal() == Canal.EMAIL
                    && notif.getDestinataireContact() != null
                    && notif.getDestinataireContact().contains("@")) {
                boolean ok = emailService.envoyerEmail(
                        notif.getDestinataireContact(),
                        notif.getTitre(),
                        notif.getContenu()
                );
                if (ok) {
                    notif.setStatut(StatutNotification.ENVOYEE);
                    notif.setEnvoyeeLe(LocalDateTime.now());
                    notificationRepository.save(notif);
                    reprises++;
                }
            }
        }
        log.info("Scheduler rappels/emails exécuté : {} email(s) en échec ré-expédié(s) avec succès", reprises);
    }
}
