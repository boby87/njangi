package com.njangi.engagement.notification.controller;

import com.njangi.engagement.common.ApiResponse;
import com.njangi.engagement.notification.dto.EnvoyerNotificationRequest;
import com.njangi.engagement.notification.dto.EnvoyerRelanceEmailRequest;
import com.njangi.engagement.notification.dto.NotificationDto;
import com.njangi.engagement.notification.entity.Canal;
import com.njangi.engagement.notification.service.NotificationService;
import com.njangi.engagement.security.EngagementRbacService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1/notifications")
@Tag(name = "Notifications", description = "API d'envoi et de consultation des notifications (Push FCM, SMS, Email, In-App)")
public class NotificationController {

    private final NotificationService notificationService;
    private final EngagementRbacService rbacService;

    public NotificationController(
            NotificationService notificationService,
            EngagementRbacService rbacService
    ) {
        this.notificationService = notificationService;
        this.rbacService = rbacService;
    }

    @PostMapping
    @Operation(summary = "Envoyer une notification (Bureau du groupe ou soi-même)", description = "Crée et achemine une notification via le canal spécifié (PUSH, SMS, EMAIL ou IN_APP)")
    public ResponseEntity<ApiResponse<NotificationDto>> envoyer(
            @Valid @RequestBody EnvoyerNotificationRequest request,
            @RequestHeader(value = "X-User-Id", required = false) UUID acteurId,
            @RequestHeader(value = "X-User-Email", required = false) String acteurEmail
    ) {
        if (acteurId != null && !acteurId.equals(request.destinataireId())) {
            rbacService.verifierRoleDansGroupe(
                    request.groupeId(), acteurId, acteurEmail,
                    "PRESIDENT", "TRESORIER", "SECRETAIRE", "CREATEUR"
            );
        }
        NotificationDto dto = notificationService.envoyer(request);
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(ApiResponse.success(dto, "Notification envoyée avec succès"));
    }

    @PostMapping("/relance-email")
    @Operation(summary = "Envoyer une relance ou convocation par Email (SMTP) + In-App (Bureau uniquement) (F-17)")
    public ResponseEntity<ApiResponse<NotificationDto>> envoyerRelanceEmail(
            @Valid @RequestBody EnvoyerRelanceEmailRequest request,
            @RequestHeader(value = "X-User-Id", required = false) UUID acteurId,
            @RequestHeader(value = "X-User-Email", required = false) String acteurEmail
    ) {
        rbacService.verifierRoleDansGroupe(
                request.groupeId(), acteurId, acteurEmail,
                "PRESIDENT", "TRESORIER", "SECRETAIRE", "CREATEUR"
        );
        NotificationDto inApp = notificationService.envoyer(new EnvoyerNotificationRequest(
                request.destinataireId(),
                request.groupeId(),
                Canal.IN_APP,
                "RELANCE_COTISATION",
                request.sujet(),
                request.message(),
                request.referenceObjet(),
                request.typeObjet() != null ? request.typeObjet() : "RELANCE",
                request.email()
        ));

        if (request.email() != null && !request.email().isBlank()) {
            NotificationDto emailDto = notificationService.envoyer(new EnvoyerNotificationRequest(
                    request.destinataireId(),
                    request.groupeId(),
                    Canal.EMAIL,
                    "RELANCE_COTISATION_EMAIL",
                    request.sujet(),
                    request.message(),
                    request.referenceObjet(),
                    request.typeObjet() != null ? request.typeObjet() : "RELANCE",
                    request.email().trim()
            ));
            return ResponseEntity.status(HttpStatus.CREATED)
                    .body(ApiResponse.success(emailDto, "Relance envoyée par Email et notification In-App"));
        }

        return ResponseEntity.status(HttpStatus.CREATED)
                .body(ApiResponse.success(inApp, "Notification In-App de relance envoyée (aucun email renseigné)"));
    }

    @GetMapping("/destinataire/{destinataireId}")
    @Operation(summary = "Historique des notifications d'un membre", description = "Retourne la liste chronologique des notifications du membre connecté")
    public ResponseEntity<ApiResponse<List<NotificationDto>>> findByDestinataire(
            @PathVariable UUID destinataireId,
            @RequestHeader(value = "X-User-Id", required = false) UUID acteurId,
            @RequestHeader(value = "X-User-Email", required = false) String acteurEmail
    ) {
        rbacService.verifierProprietaireOuSuperAdmin(destinataireId, acteurId, acteurEmail);
        List<NotificationDto> notifications = notificationService.findByDestinataire(destinataireId);
        return ResponseEntity.ok(ApiResponse.success(notifications));
    }

    @GetMapping("/destinataire/{destinataireId}/non-lues")
    @Operation(summary = "Notifications non lues d'un membre", description = "Retourne les notifications non lues du membre connecté pour affichage en badge")
    public ResponseEntity<ApiResponse<List<NotificationDto>>> findNonLues(
            @PathVariable UUID destinataireId,
            @RequestHeader(value = "X-User-Id", required = false) UUID acteurId,
            @RequestHeader(value = "X-User-Email", required = false) String acteurEmail
    ) {
        rbacService.verifierProprietaireOuSuperAdmin(destinataireId, acteurId, acteurEmail);
        List<NotificationDto> nonLues = notificationService.findNonLues(destinataireId);
        return ResponseEntity.ok(ApiResponse.success(nonLues));
    }

    @GetMapping("/destinataire/{destinataireId}/count-non-lues")
    @Operation(summary = "Nombre de notifications non lues", description = "Compteur rapide pour les icônes de cloche sur le web et mobile")
    public ResponseEntity<ApiResponse<Map<String, Long>>> countNonLues(
            @PathVariable UUID destinataireId,
            @RequestHeader(value = "X-User-Id", required = false) UUID acteurId,
            @RequestHeader(value = "X-User-Email", required = false) String acteurEmail
    ) {
        rbacService.verifierProprietaireOuSuperAdmin(destinataireId, acteurId, acteurEmail);
        long count = notificationService.countNonLues(destinataireId);
        return ResponseEntity.ok(ApiResponse.success(Map.of("nonLues", count)));
    }

    @PutMapping("/{id}/lue")
    @Operation(summary = "Marquer une notification comme lue", description = "Met à jour l'état de lecture d'une notification")
    public ResponseEntity<ApiResponse<NotificationDto>> marquerLue(
            @PathVariable UUID id,
            @RequestHeader(value = "X-User-Id", required = false) UUID acteurId,
            @RequestHeader(value = "X-User-Email", required = false) String acteurEmail
    ) {
        if (acteurId != null && !rbacService.estSuperAdmin(acteurEmail)) {
            notificationService.verifierProprietaire(id, acteurId);
        }
        NotificationDto dto = notificationService.marquerLue(id);
        return ResponseEntity.ok(ApiResponse.success(dto, "Notification marquée comme lue"));
    }

    @PutMapping("/destinataire/{destinataireId}/tout-lire")
    @Operation(summary = "Marquer toutes les notifications comme lues", description = "Passe toutes les notifications non lues du membre connecté à l'état lu")
    public ResponseEntity<ApiResponse<Map<String, Integer>>> marquerToutesLues(
            @PathVariable UUID destinataireId,
            @RequestHeader(value = "X-User-Id", required = false) UUID acteurId,
            @RequestHeader(value = "X-User-Email", required = false) String acteurEmail
    ) {
        rbacService.verifierProprietaireOuSuperAdmin(destinataireId, acteurId, acteurEmail);
        int count = notificationService.marquerToutesLues(destinataireId);
        return ResponseEntity.ok(ApiResponse.success(Map.of("modifiees", count), "Toutes les notifications ont été marquées comme lues"));
    }

    @DeleteMapping("/{id}")
    @Operation(summary = "Supprimer une notification", description = "Supprime définitivement une notification de l'historique")
    public ResponseEntity<ApiResponse<Void>> supprimer(
            @PathVariable UUID id,
            @RequestHeader(value = "X-User-Id", required = false) UUID acteurId,
            @RequestHeader(value = "X-User-Email", required = false) String acteurEmail
    ) {
        if (acteurId != null && !rbacService.estSuperAdmin(acteurEmail)) {
            notificationService.verifierProprietaire(id, acteurId);
        }
        notificationService.supprimer(id);
        return ResponseEntity.ok(ApiResponse.success(null, "Notification supprimée avec succès"));
    }
}
