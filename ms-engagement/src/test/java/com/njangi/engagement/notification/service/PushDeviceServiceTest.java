package com.njangi.engagement.notification.service;

import com.njangi.engagement.notification.dto.AppareilPushDto;
import com.njangi.engagement.notification.dto.EnregistrerAppareilPushRequest;
import com.njangi.engagement.notification.entity.AppareilPush;
import com.njangi.engagement.notification.entity.PlateformePush;
import com.njangi.engagement.notification.repository.AppareilPushRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class PushDeviceServiceTest {

    @Mock
    private AppareilPushRepository appareilRepository;
    @Mock
    private FirebaseMessagingService firebaseMessagingService;

    private PushDeviceService pushDeviceService;

    @BeforeEach
    void setUp() {
        pushDeviceService = new PushDeviceService(appareilRepository, firebaseMessagingService);
    }

    @Test
    @DisplayName("Enregistre un appareil Web Push et masque son jeton dans le DTO")
    void testEnregistrerAppareilWebPush() {
        UUID userId = UUID.randomUUID();
        String token = "web-push-token-1234567890abcdef";

        when(appareilRepository.findByUtilisateurIdAndTokenFcm(userId, token)).thenReturn(Optional.empty());
        when(appareilRepository.save(any(AppareilPush.class))).thenAnswer(inv -> {
            AppareilPush a = inv.getArgument(0);
            a.setId(UUID.randomUUID());
            return a;
        });

        AppareilPushDto dto = pushDeviceService.enregistrer(
                userId,
                new EnregistrerAppareilPushRequest(token, PlateformePush.WEB, "Chrome 130")
        );

        assertEquals(PlateformePush.WEB, dto.plateforme());
        assertTrue(dto.actif());
        assertTrue(dto.tokenMasque().contains("…"));
    }

    @Test
    @DisplayName("Diffuse une notification Push à tous les appareils actifs d'un membre")
    void testDiffuserAuxAppareils() {
        UUID userId = UUID.randomUUID();
        AppareilPush app = new AppareilPush();
        app.setId(UUID.randomUUID());
        app.setUtilisateurId(userId);
        app.setTokenFcm("fcm-token-abc123456789");
        app.setActif(true);

        when(appareilRepository.findByUtilisateurIdAndActifTrueOrderByDernierUsageLeDesc(userId))
                .thenReturn(List.of(app));
        when(firebaseMessagingService.envoyerPush(eq("fcm-token-abc123456789"), anyString(), anyString(), anyMap()))
                .thenReturn(true);

        int count = pushDeviceService.diffuserAuxAppareils(userId, "Pot versé", "Votre pot a été versé", Map.of("type", "POT"));
        assertEquals(1, count);
        verify(appareilRepository).save(app);
    }
}
