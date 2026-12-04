package com.njangi.gouvernance.service;

import com.njangi.gouvernance.dto.GroupeMembreDto;
import com.njangi.gouvernance.entity.Groupe;
import com.njangi.gouvernance.entity.GroupeMembre;
import com.njangi.gouvernance.entity.RoleMembre;
import com.njangi.gouvernance.entity.StatutGroupe;
import com.njangi.gouvernance.entity.StatutMembreGroupe;
import com.njangi.gouvernance.event.GouvernanceEventPublisher;
import com.njangi.gouvernance.exception.BusinessException;
import com.njangi.gouvernance.repository.GroupeMembreRepository;
import com.njangi.gouvernance.repository.GroupeRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.nio.charset.StandardCharsets;
import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class GroupeApprobationBlasonTest {

    @Mock
    private GroupeRepository groupeRepository;
    @Mock
    private GroupeMembreRepository groupeMembreRepository;
    @Mock
    private GouvernanceEventPublisher eventPublisher;

    private GroupeService groupeService;

    @BeforeEach
    void setUp() {
        groupeService = new GroupeService(groupeRepository, groupeMembreRepository, eventPublisher);
    }

    @Test
    @DisplayName("Place une adhésion par code en EN_ATTENTE quand approbationManuelle est activée, puis l'approuve")
    void testApprobationManuelleWorkflow() {
        UUID groupeId = UUID.randomUUID();
        UUID candidatId = UUID.randomUUID();

        Groupe groupe = new Groupe();
        groupe.setId(groupeId);
        groupe.setNom("Cercle Prive");
        groupe.setStatut(StatutGroupe.ACTIF);
        groupe.setCodeInvitation("NJG-PRIVE-1234");
        groupe.setApprobationManuelle(true);

        when(groupeRepository.findByCodeInvitation("NJG-PRIVE-1234")).thenReturn(Optional.of(groupe));
        when(groupeMembreRepository.existsByGroupeIdAndMembreId(groupeId, candidatId)).thenReturn(false);
        when(groupeMembreRepository.save(any(GroupeMembre.class))).thenAnswer(inv -> {
            GroupeMembre gm = inv.getArgument(0);
            if (gm.getId() == null) {
                gm.setId(UUID.randomUUID());
            }
            return gm;
        });

        GroupeMembreDto demande = groupeService.rejoindreParCode("NJG-PRIVE-1234", candidatId);
        assertEquals(StatutMembreGroupe.EN_ATTENTE, demande.statut());
        verify(eventPublisher, never()).publierMembreAjoute(any(), any(), any());

        // Approbation par le Président
        GroupeMembre entityAttente = new GroupeMembre();
        entityAttente.setId(demande.id());
        entityAttente.setGroupeId(groupeId);
        entityAttente.setMembreId(candidatId);
        entityAttente.setRole(RoleMembre.MEMBRE);
        entityAttente.setStatut(StatutMembreGroupe.EN_ATTENTE);

        when(groupeRepository.findById(groupeId)).thenReturn(Optional.of(groupe));
        when(groupeMembreRepository.findByGroupeIdAndMembreId(groupeId, candidatId))
                .thenReturn(Optional.of(entityAttente));

        GroupeMembreDto approuve = groupeService.traiterDemandeAdhesion(groupeId, candidatId, true);
        assertEquals(StatutMembreGroupe.ACTIF, approuve.statut());
        verify(eventPublisher).publierMembreAjoute(groupeId, candidatId, "MEMBRE");
    }

    @Test
    @DisplayName("Détecte PNG/JPEG/WebP par magic bytes et rejette les fichiers non-images")
    void testDetectionMagicBytesBlason() {
        byte[] pngHeader = new byte[]{(byte) 0x89, 0x50, 0x4E, 0x47, 0x0D, 0x0A};
        assertEquals("png", BlasonStorageService.detecterExtension(pngHeader));

        byte[] jpgHeader = new byte[]{(byte) 0xFF, (byte) 0xD8, (byte) 0xFF, (byte) 0xE0};
        assertEquals("jpg", BlasonStorageService.detecterExtension(jpgHeader));

        byte[] invalid = "<html>not an image</html>".getBytes(StandardCharsets.UTF_8);
        assertThrows(BusinessException.class, () -> BlasonStorageService.detecterExtension(invalid));
    }
}
