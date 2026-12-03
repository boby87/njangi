package com.njangi.finances.cotisation.service;

import com.njangi.finances.cotisation.dto.AttribuerPotRequest;
import com.njangi.finances.cotisation.dto.ConfirmerReceptionPotRequest;
import com.njangi.finances.cotisation.dto.DecaisserPotRequest;
import com.njangi.finances.cotisation.dto.EchangerToursPotRequest;
import com.njangi.finances.cotisation.dto.PlanifierTourPotRequest;
import com.njangi.finances.cotisation.dto.PotSessionDto;
import com.njangi.finances.cotisation.entity.ModeVersement;
import com.njangi.finances.cotisation.entity.PotSession;
import com.njangi.finances.cotisation.entity.StatutPot;
import com.njangi.finances.cotisation.repository.PotSessionRepository;
import com.njangi.finances.event.FinancesEventPublisher;
import com.njangi.finances.exception.BusinessException;
import com.njangi.finances.exception.ForbiddenException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class PotSessionServiceTest {

    @Mock
    private PotSessionRepository potSessionRepository;

    @Mock
    private FinancesEventPublisher eventPublisher;

    @InjectMocks
    private PotSessionService potSessionService;

    private UUID groupeId;
    private UUID sessionId;
    private UUID membreId1;
    private UUID membreId2;
    private UUID membreId3;

    @BeforeEach
    void setUp() {
        groupeId = UUID.randomUUID();
        sessionId = UUID.randomUUID();
        membreId1 = UUID.randomUUID();
        membreId2 = UUID.randomUUID();
        membreId3 = UUID.randomUUID();
    }

    @Test
    @DisplayName("Doit planifier le tour de passage du pot pour une session")
    void doitPlanifierTourPot() {
        PlanifierTourPotRequest request = new PlanifierTourPotRequest(
                groupeId,
                sessionId,
                List.of(membreId1, membreId2, membreId3),
                BigDecimal.valueOf(500000)
        );

        when(potSessionRepository.save(any(PotSession.class)))
                .thenAnswer(invocation -> {
                    PotSession p = invocation.getArgument(0);
                    p.setId(UUID.randomUUID());
                    return p;
                });

        List<PotSessionDto> result = potSessionService.planifierTourPot(request);

        assertThat(result).hasSize(3);
        assertThat(result.get(0).ordrePassage()).isEqualTo(1);
        assertThat(result.get(0).membreBeneficiaireId()).isEqualTo(membreId1);
        assertThat(result.get(0).statut()).isEqualTo(StatutPot.PLANIFIE);

        assertThat(result.get(1).ordrePassage()).isEqualTo(2);
        assertThat(result.get(1).membreBeneficiaireId()).isEqualTo(membreId2);

        assertThat(result.get(2).ordrePassage()).isEqualTo(3);
        assertThat(result.get(2).membreBeneficiaireId()).isEqualTo(membreId3);

        verify(potSessionRepository, times(3)).save(any(PotSession.class));
    }

    @Test
    @DisplayName("Doit attribuer le pot à un bénéficiaire lors d'une réunion")
    void doitAttribuerPot() {
        UUID potId = UUID.randomUUID();
        UUID reunionId = UUID.randomUUID();

        PotSession pot = new PotSession(
                potId, groupeId, sessionId, null, membreId1,
                1, BigDecimal.valueOf(500000), BigDecimal.valueOf(500000), StatutPot.PLANIFIE
        );

        when(potSessionRepository.findById(potId)).thenReturn(Optional.of(pot));
        when(potSessionRepository.save(any(PotSession.class))).thenAnswer(invocation -> invocation.getArgument(0));

        AttribuerPotRequest request = new AttribuerPotRequest(reunionId, BigDecimal.valueOf(490000));

        PotSessionDto result = potSessionService.attribuerPot(potId, request);

        assertThat(result.statut()).isEqualTo(StatutPot.ATTRIBUE);
        assertThat(result.reunionId()).isEqualTo(reunionId);
        assertThat(result.montantNet()).isEqualByComparingTo(BigDecimal.valueOf(490000));
        assertThat(result.dateAttribution()).isNotNull();

        verify(eventPublisher).publierPotAttribue(
                eq(potId), eq(groupeId), eq(sessionId), eq(reunionId), eq(membreId1),
                eq(BigDecimal.valueOf(500000)), eq(BigDecimal.valueOf(490000)));
    }

    @Test
    @DisplayName("Doit enregistrer le décaissement du pot (Cash / Mobile Money)")
    void doitDecaisserPot() {
        UUID potId = UUID.randomUUID();
        UUID reunionId = UUID.randomUUID();

        PotSession pot = new PotSession(
                potId, groupeId, sessionId, reunionId, membreId1,
                1, BigDecimal.valueOf(500000), BigDecimal.valueOf(500000), StatutPot.ATTRIBUE
        );

        when(potSessionRepository.findById(potId)).thenReturn(Optional.of(pot));
        when(potSessionRepository.save(any(PotSession.class))).thenAnswer(invocation -> invocation.getArgument(0));

        DecaisserPotRequest request = new DecaisserPotRequest(
                ModeVersement.MTN_MOMO,
                "TRX-MOMO-2026-9988",
                BigDecimal.valueOf(500000)
        );

        PotSessionDto result = potSessionService.decaisserPot(potId, request);

        assertThat(result.statut()).isEqualTo(StatutPot.DECAISSE);
        assertThat(result.modeVersement()).isEqualTo(ModeVersement.MTN_MOMO);
        assertThat(result.referencePaiement()).isEqualTo("TRX-MOMO-2026-9988");
        assertThat(result.dateVersement()).isNotNull();

        verify(eventPublisher).publierPotVerse(
                eq(potId), eq(groupeId), eq(sessionId), eq(reunionId), eq(membreId1),
                eq(BigDecimal.valueOf(500000)), eq(ModeVersement.MTN_MOMO), eq("TRX-MOMO-2026-9988"));
    }

    @Test
    @DisplayName("Doit lever une exception si le pot a déjà été décaissé")
    void doitEchouerSiPotDejaDecaisse() {
        UUID potId = UUID.randomUUID();

        PotSession pot = new PotSession(
                potId, groupeId, sessionId, UUID.randomUUID(), membreId1,
                1, BigDecimal.valueOf(500000), BigDecimal.valueOf(500000), StatutPot.DECAISSE
        );

        when(potSessionRepository.findById(potId)).thenReturn(Optional.of(pot));

        DecaisserPotRequest request = new DecaisserPotRequest(ModeVersement.CASH, "RECU-123", BigDecimal.valueOf(500000));

        assertThatThrownBy(() -> potSessionService.decaisserPot(potId, request))
                .isInstanceOf(BusinessException.class)
                .hasMessageContaining("Ce pot a deja ete decaisse");

        verify(potSessionRepository, never()).save(any());
    }

    @Test
    @DisplayName("Doit déduire les frais de gestion lors du décaissement et permettre l'accusé de réception au bénéficiaire (F-10)")
    void doitDeduireFraisEtConfirmerReception() {
        UUID potId = UUID.randomUUID();
        PotSession pot = new PotSession(
                potId, groupeId, sessionId, UUID.randomUUID(), membreId1,
                1, BigDecimal.valueOf(500000), BigDecimal.valueOf(500000), StatutPot.ATTRIBUE
        );

        when(potSessionRepository.findById(potId)).thenReturn(Optional.of(pot));
        when(potSessionRepository.save(any(PotSession.class))).thenAnswer(inv -> inv.getArgument(0));

        DecaisserPotRequest decaisserReq = new DecaisserPotRequest(
                ModeVersement.ORANGE_MONEY, "OM-2026-01", null, BigDecimal.valueOf(5000), "482910"
        );
        PotSessionDto decaisse = potSessionService.decaisserPot(potId, decaisserReq);

        assertThat(decaisse.fraisGestion()).isEqualByComparingTo("5000");
        assertThat(decaisse.montantNet()).isEqualByComparingTo("495000");
        assertThat(decaisse.accuseReceptionConfirme()).isFalse();

        // Un autre membre ne peut pas accuser réception
        assertThatThrownBy(() -> potSessionService.confirmerReceptionPot(potId, membreId2, new ConfirmerReceptionPotRequest("OK")))
                .isInstanceOf(ForbiddenException.class);

        // Le bénéficiaire confirme l'accusé de réception
        PotSessionDto confirme = potSessionService.confirmerReceptionPot(
                potId, membreId1, new ConfirmerReceptionPotRequest("Bien reçu sur OM"));
        assertThat(confirme.accuseReceptionConfirme()).isTrue();
        assertThat(confirme.dateAccuseReception()).isNotNull();
        assertThat(confirme.commentaireReception()).isEqualTo("Bien reçu sur OM");
        verify(eventPublisher).publierPotAccuseReception(
                eq(potId), eq(groupeId), eq(sessionId), eq(membreId1), eq(BigDecimal.valueOf(495000)), eq("Bien reçu sur OM"));
    }

    @Test
    @DisplayName("Doit exécuter un tirage au sort cryptographique uniquement sur les tours PLANIFIE et permettre l'échange (F-06)")
    void doitTirerAuSortEtEchangerTours() {
        PotSession pot1 = new PotSession(UUID.randomUUID(), groupeId, sessionId, null, membreId1,
                1, BigDecimal.valueOf(500000), BigDecimal.valueOf(500000), StatutPot.DECAISSE);
        PotSession pot2 = new PotSession(UUID.randomUUID(), groupeId, sessionId, null, membreId2,
                2, BigDecimal.valueOf(500000), BigDecimal.valueOf(500000), StatutPot.PLANIFIE);
        PotSession pot3 = new PotSession(UUID.randomUUID(), groupeId, sessionId, null, membreId3,
                3, BigDecimal.valueOf(500000), BigDecimal.valueOf(500000), StatutPot.PLANIFIE);

        when(potSessionRepository.findBySessionTontineIdOrderByOrdrePassageAsc(sessionId))
                .thenReturn(List.of(pot1, pot2, pot3));
        when(potSessionRepository.save(any(PotSession.class))).thenAnswer(inv -> inv.getArgument(0));

        List<PotSessionDto> apresTirage = potSessionService.tirerAuSortTours(sessionId, membreId1);

        assertThat(apresTirage).hasSize(3);
        // Le tour 1 déjà décaissé reste figé au rang 1
        assertThat(apresTirage.get(0).membreBeneficiaireId()).isEqualTo(membreId1);
        assertThat(apresTirage.get(0).ordrePassage()).isEqualTo(1);
        assertThat(apresTirage.get(1).modeOrdre()).isEqualTo("TIRAGE_AU_SORT");
        assertThat(apresTirage.get(2).modeOrdre()).isEqualTo("TIRAGE_AU_SORT");

        // Échange entre pot2 et pot3
        int avantOrdre2 = pot2.getOrdrePassage();
        int avantOrdre3 = pot3.getOrdrePassage();
        when(potSessionRepository.findById(pot2.getId())).thenReturn(Optional.of(pot2));
        when(potSessionRepository.findById(pot3.getId())).thenReturn(Optional.of(pot3));

        List<PotSessionDto> echanges = potSessionService.echangerTours(
                new EchangerToursPotRequest(pot2.getId(), pot3.getId(), "Urgence médicale"), membreId1);

        assertThat(echanges.get(0).ordrePassage()).isEqualTo(avantOrdre3);
        assertThat(echanges.get(1).ordrePassage()).isEqualTo(avantOrdre2);
        assertThat(echanges.get(0).modeOrdre()).isEqualTo("ECHANGE");
    }
}
