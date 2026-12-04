package com.njangi.engagement.notification.controller;

import com.njangi.engagement.common.ApiResponse;
import com.njangi.engagement.notification.dto.AppareilPushDto;
import com.njangi.engagement.notification.dto.EnregistrerAppareilPushRequest;
import com.njangi.engagement.notification.dto.EnvoyerNotificationRequest;
import com.njangi.engagement.notification.entity.Canal;
import com.njangi.engagement.notification.service.NotificationService;
import com.njangi.engagement.notification.service.PushDeviceService;
import com.njangi.engagement.notification.service.RappelNotificationScheduler;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1/notifications/push")
@Tag(name = "Notifications Push & FCM", description = "Enregistrement des appareils Web Push / Mobile FCM et diffusion temps réel (F-15)")
public class PushController {

    private final PushDeviceService pushDeviceService;
    private final NotificationService notificationService;
    private final RappelNotificationScheduler rappelScheduler;

    @Autowired
    public PushController(
            PushDeviceService pushDeviceService,
            NotificationService notificationService,
            RappelNotificationScheduler rappelScheduler
    ) {
        this.pushDeviceService = pushDeviceService;
        this.notificationService = notificationService;
        this.rappelScheduler = rappelScheduler;
    }

    @GetMapping("/appareils")
    @Operation(summary = "Lister les appareils Push actifs de l'utilisateur connecté + statut FCM")
    public ResponseEntity<ApiResponse<Map<String, Object>>> listerAppareils(
            @RequestHeader("X-User-Id") UUID utilisateurId
    ) {
        List<AppareilPushDto> appareils = pushDeviceService.listerActifs(utilisateurId);
        return ResponseEntity.ok(ApiResponse.success(Map.of(
                "fcmActif", pushDeviceService.isFcmActif(),
                "appareils", appareils
        )));
    }

    @PostMapping("/appareils")
    @Operation(summary = "Enregistrer ou réactiver un navigateur Web Push / appareil FCM")
    public ResponseEntity<ApiResponse<AppareilPushDto>> enregistrerAppareil(
            @RequestHeader("X-User-Id") UUID utilisateurId,
            @Valid @RequestBody EnregistrerAppareilPushRequest request
    ) {
        AppareilPushDto dto = pushDeviceService.enregistrer(utilisateurId, request);
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(ApiResponse.success(dto, "Appareil Push enregistré avec succès"));
    }

    @DeleteMapping("/appareils/{id}")
    @Operation(summary = "Désactiver un appareil Push")
    public ResponseEntity<ApiResponse<Void>> desactiverAppareil(
            @PathVariable UUID id,
            @RequestHeader("X-User-Id") UUID utilisateurId
    ) {
        pushDeviceService.desactiver(id, utilisateurId);
        return ResponseEntity.ok(ApiResponse.success(null, "Appareil Push désactivé"));
    }

    @PostMapping("/test")
    @Operation(summary = "Envoyer une notification Push + In-App de test à l'utilisateur connecté")
    public ResponseEntity<ApiResponse<Map<String, Object>>> envoyerTest(
            @RequestHeader("X-User-Id") UUID utilisateurId
    ) {
        String titre = "Notifications Njangi actives";
        String contenu = "Vos alertes temps réel (cotisations, séances, pot) sont bien configurées sur cet appareil.";
        int diffuses = pushDeviceService.diffuserAuxAppareils(
                utilisateurId,
                titre,
                contenu,
                Map.of("type", "PUSH_TEST")
        );
        notificationService.envoyer(new EnvoyerNotificationRequest(
                utilisateurId,
                null,
                Canal.IN_APP,
                "PUSH_TEST",
                titre,
                contenu,
                null,
                "SYSTEME",
                null
        ));
        return ResponseEntity.ok(ApiResponse.success(
                Map.of("appareilsNotifies", diffuses, "fcmActif", pushDeviceService.isFcmActif()),
                "Notification de test envoyée"
        ));
    }

    @PostMapping("/rappels/executer")
    @Operation(summary = "Déclencher manuellement les rappels programmés (J-3 séances & J+2 cotisations en retard)")
    public ResponseEntity<ApiResponse<RappelNotificationScheduler.RappelsExecutionResult>> executerRappels() {
        RappelNotificationScheduler.RappelsExecutionResult result = rappelScheduler.executerRappelsProgrammes();
        return ResponseEntity.ok(ApiResponse.success(result, "Cycle de rappels automatiques exécuté"));
    }
}
