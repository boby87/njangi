package com.njangi.gouvernance.service;

import com.njangi.gouvernance.dto.EnvoyerMessageRequest;
import com.njangi.gouvernance.dto.MessageGroupeDto;
import com.njangi.gouvernance.entity.GroupeMembre;
import com.njangi.gouvernance.entity.MessageGroupe;
import com.njangi.gouvernance.entity.RoleMembre;
import com.njangi.gouvernance.entity.StatutMembreGroupe;
import com.njangi.gouvernance.entity.TypeMessageGroupe;
import com.njangi.gouvernance.exception.BusinessException;
import com.njangi.gouvernance.exception.ForbiddenException;
import com.njangi.gouvernance.repository.GroupeMembreRepository;
import com.njangi.gouvernance.repository.GroupeRepository;
import com.njangi.gouvernance.repository.MessageGroupeRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.LocalDateTime;
import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class ChatGroupeServiceTest {

    @Mock
    private MessageGroupeRepository messageRepository;
    @Mock
    private GroupeRepository groupeRepository;
    @Mock
    private GroupeMembreRepository groupeMembreRepository;
    @Mock
    private RbacGouvernanceService rbacService;

    private ChatGroupeService chatService;

    @BeforeEach
    void setUp() {
        chatService = new ChatGroupeService(messageRepository, groupeRepository, groupeMembreRepository, rbacService);
    }

    @Test
    @DisplayName("Permet au Président de publier une annonce épinglée")
    void testEnvoyerAnnonceEpingleeParPresident() {
        UUID groupeId = UUID.randomUUID();
        UUID presidentId = UUID.randomUUID();

        GroupeMembre gm = new GroupeMembre();
        gm.setGroupeId(groupeId);
        gm.setMembreId(presidentId);
        gm.setRole(RoleMembre.PRESIDENT);
        gm.setStatut(StatutMembreGroupe.ACTIF);

        when(groupeRepository.existsById(groupeId)).thenReturn(true);
        when(groupeMembreRepository.findByGroupeIdAndMembreId(groupeId, presidentId)).thenReturn(Optional.of(gm));
        when(messageRepository.save(any(MessageGroupe.class))).thenAnswer(inv -> {
            MessageGroupe m = inv.getArgument(0);
            m.setId(UUID.randomUUID());
            m.setCreatedAt(LocalDateTime.now());
            return m;
        });

        EnvoyerMessageRequest req = new EnvoyerMessageRequest(
                "Prochaine séance dimanche 15h chez Jean-Paul.",
                "Jean-Paul Mbarga",
                TypeMessageGroupe.ANNONCE,
                null,
                null,
                true
        );

        MessageGroupeDto dto = chatService.envoyerMessage(groupeId, presidentId, req);

        assertEquals(TypeMessageGroupe.ANNONCE, dto.typeMessage());
        assertTrue(dto.estEpingle());
        assertEquals(RoleMembre.PRESIDENT, dto.auteurRole());
    }

    @Test
    @DisplayName("Refuse qu'un simple Membre publie une annonce officielle")
    void testRefusAnnonceParMembreSimple() {
        UUID groupeId = UUID.randomUUID();
        UUID membreId = UUID.randomUUID();

        GroupeMembre gm = new GroupeMembre();
        gm.setGroupeId(groupeId);
        gm.setMembreId(membreId);
        gm.setRole(RoleMembre.MEMBRE);
        gm.setStatut(StatutMembreGroupe.ACTIF);

        when(groupeRepository.existsById(groupeId)).thenReturn(true);
        when(groupeMembreRepository.findByGroupeIdAndMembreId(groupeId, membreId)).thenReturn(Optional.of(gm));

        EnvoyerMessageRequest req = new EnvoyerMessageRequest(
                "Annonce non autorisée",
                "Membre Test",
                TypeMessageGroupe.ANNONCE,
                null,
                null,
                false
        );

        assertThrows(ForbiddenException.class, () -> chatService.envoyerMessage(groupeId, membreId, req));
    }

    @Test
    @DisplayName("Rejette une URL de document dangereuse (javascript:)")
    void testRejetUrlPieceJointeInvalide() {
        UUID groupeId = UUID.randomUUID();
        UUID membreId = UUID.randomUUID();

        GroupeMembre gm = new GroupeMembre();
        gm.setGroupeId(groupeId);
        gm.setMembreId(membreId);
        gm.setRole(RoleMembre.MEMBRE);
        gm.setStatut(StatutMembreGroupe.ACTIF);

        when(groupeRepository.existsById(groupeId)).thenReturn(true);
        when(groupeMembreRepository.findByGroupeIdAndMembreId(groupeId, membreId)).thenReturn(Optional.of(gm));

        EnvoyerMessageRequest req = new EnvoyerMessageRequest(
                "Voici un lien",
                "Membre Test",
                TypeMessageGroupe.DOCUMENT,
                "javascript:alert(1)",
                "doc.pdf",
                false
        );

        assertThrows(BusinessException.class, () -> chatService.envoyerMessage(groupeId, membreId, req));
    }

    @Test
    @DisplayName("Permet à l'auteur de supprimer son propre message (soft-delete)")
    void testSuppressionParAuteur() {
        UUID groupeId = UUID.randomUUID();
        UUID auteurId = UUID.randomUUID();
        UUID messageId = UUID.randomUUID();

        MessageGroupe existing = new MessageGroupe();
        existing.setId(messageId);
        existing.setGroupeId(groupeId);
        existing.setAuteurId(auteurId);
        existing.setEstEpingle(true);
        existing.setSupprime(false);

        when(groupeRepository.existsById(groupeId)).thenReturn(true);
        when(messageRepository.findById(messageId)).thenReturn(Optional.of(existing));

        chatService.supprimerMessage(groupeId, messageId, auteurId);

        assertTrue(existing.isSupprime());
        assertFalse(existing.isEstEpingle());
        verify(messageRepository).save(existing);
    }
}
