package com.njangi.gouvernance.service;

import com.njangi.gouvernance.dto.EnregistrerPresenceRequest;
import com.njangi.gouvernance.dto.PresenceDto;
import com.njangi.gouvernance.dto.QrEmargementDtos.QrEmargementTokenDto;
import com.njangi.gouvernance.entity.GroupeMembre;
import com.njangi.gouvernance.entity.Reunion;
import com.njangi.gouvernance.entity.RoleMembre;
import com.njangi.gouvernance.entity.StatutMembreGroupe;
import com.njangi.gouvernance.entity.StatutPresence;
import com.njangi.gouvernance.entity.StatutReunion;
import com.njangi.gouvernance.exception.BusinessException;
import com.njangi.gouvernance.exception.ForbiddenException;
import com.njangi.gouvernance.repository.GroupeMembreRepository;
import com.njangi.gouvernance.repository.ReunionRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.LocalDateTime;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class QrEmargementServiceTest {

    @Mock
    private ReunionRepository reunionRepository;
    @Mock
    private GroupeMembreRepository groupeMembreRepository;
    @Mock
    private PresenceService presenceService;

    private QrEmargementService service;

    @BeforeEach
    void setUp() {
        service = new QrEmargementService(
                reunionRepository,
                groupeMembreRepository,
                presenceService,
                "secret-test-qr-emargement-32bytes-njangi"
        );
    }

    @Test
    void genererEtValiderToken_membreActif_enregistrePresencePresent() {
        UUID reunionId = UUID.randomUUID();
        UUID groupeId = UUID.randomUUID();
        UUID membreId = UUID.randomUUID();

        Reunion reunion = new Reunion();
        reunion.setId(reunionId);
        reunion.setGroupeId(groupeId);
        reunion.setStatut(StatutReunion.EN_COURS);

        GroupeMembre gm = new GroupeMembre();
        gm.setGroupeId(groupeId);
        gm.setMembreId(membreId);
        gm.setRole(RoleMembre.MEMBRE);
        gm.setStatut(StatutMembreGroupe.ACTIF);

        PresenceDto expected = new PresenceDto(
                UUID.randomUUID(), reunionId, membreId, StatutPresence.PRESENT,
                LocalDateTime.now(), "Émargement express QR Code", false, null, LocalDateTime.now()
        );

        when(reunionRepository.findById(reunionId)).thenReturn(Optional.of(reunion));
        when(groupeMembreRepository.findByGroupeIdAndMembreId(groupeId, membreId)).thenReturn(Optional.of(gm));
        when(presenceService.enregistrerPresence(eq(reunionId), any(EnregistrerPresenceRequest.class)))
                .thenReturn(expected);

        QrEmargementTokenDto tokenDto = service.genererToken(reunionId, 120);
        assertThat(tokenDto.token()).contains(".");
        assertThat(tokenDto.urlRelative()).startsWith("/reunions/emarger/" + reunionId + "?token=");

        PresenceDto saved = service.validerEmargement(reunionId, membreId, tokenDto.token());
        assertThat(saved.statut()).isEqualTo(StatutPresence.PRESENT);
    }

    @Test
    void validerEmargement_signatureFalsifiee_refusee() {
        UUID reunionId = UUID.randomUUID();
        UUID membreId = UUID.randomUUID();

        assertThatThrownBy(() -> service.validerEmargement(reunionId, membreId, "ZmFrZQ.invalide"))
                .isInstanceOf(BusinessException.class)
                .hasMessageContaining("Signature");
    }

    @Test
    void validerEmargement_nonMembre_refuse403() {
        UUID reunionId = UUID.randomUUID();
        UUID groupeId = UUID.randomUUID();
        UUID intrusId = UUID.randomUUID();

        Reunion reunion = new Reunion();
        reunion.setId(reunionId);
        reunion.setGroupeId(groupeId);
        reunion.setStatut(StatutReunion.EN_COURS);

        when(reunionRepository.findById(reunionId)).thenReturn(Optional.of(reunion));
        when(groupeMembreRepository.findByGroupeIdAndMembreId(groupeId, intrusId)).thenReturn(Optional.empty());

        QrEmargementTokenDto tokenDto = service.genererToken(reunionId, 60);

        assertThatThrownBy(() -> service.validerEmargement(reunionId, intrusId, tokenDto.token()))
                .isInstanceOf(ForbiddenException.class)
                .hasMessageContaining("pas membre");
    }
}
