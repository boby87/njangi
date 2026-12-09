package com.njangi.finances.cotisation.service;

import com.njangi.finances.cotisation.dto.*;
import com.njangi.finances.cotisation.entity.CategorieCotisation;
import com.njangi.finances.cotisation.entity.Cotisation;
import com.njangi.finances.cotisation.entity.TypeCotisation;
import com.njangi.finances.cotisation.repository.CotisationRepository;
import com.njangi.finances.cotisation.repository.TypeCotisationRepository;
import com.njangi.finances.event.DomainEvent;
import com.njangi.finances.event.FinancesEventPublisher;
import com.njangi.finances.event.GouvernanceEventsConsumer;
import com.njangi.finances.exception.BusinessException;
import com.njangi.finances.njangiv2.entity.PartMembre;
import com.njangi.finances.njangiv2.repository.PartMembreRepository;
import com.njangi.finances.penalite.service.PenaliteService;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class EvenementielleEtAutoGenTest {

    @Mock
    private CotisationRepository cotisationRepository;
    @Mock
    private TypeCotisationRepository typeCotisationRepository;
    @Mock
    private PenaliteService penaliteService;
    @Mock
    private FinancesEventPublisher eventPublisher;
    @Mock
    private GouvernanceMembresClient gouvernanceMembresClient;
    @Mock
    private PartMembreRepository partMembreRepository;

    @Test
    @DisplayName("Permet une contribution événementielle à montant libre avec contrôle du minimum (F-12)")
    void testContributionEvenementielleMontantLibre() {
        CotisationService cotisationService = new CotisationService(
                cotisationRepository, typeCotisationRepository, penaliteService, eventPublisher);

        UUID groupeId = UUID.randomUUID();
        UUID membreId = UUID.randomUUID();
        UUID typeId = UUID.randomUUID();

        TypeCotisation collecteMariage = new TypeCotisation(
                typeId, groupeId, "Soutien Mariage Paul", "Participation libre",
                CategorieCotisation.EVENEMENTIELLE, BigDecimal.ZERO, false, false, "ACTIF"
        );
        collecteMariage.setEstMontantLibre(true);
        collecteMariage.setEvenementMotif("MARIAGE");
        collecteMariage.setDateEvenement(LocalDate.now().plusDays(15));
        collecteMariage.setMontantMinimum(BigDecimal.valueOf(5000));

        when(typeCotisationRepository.findById(typeId)).thenReturn(Optional.of(collecteMariage));
        when(cotisationRepository.save(any(Cotisation.class))).thenAnswer(inv -> {
            Cotisation c = inv.getArgument(0);
            c.setId(UUID.randomUUID());
            return c;
        });

        // Montant inférieur au minimum -> rejeté
        assertThatThrownBy(() -> cotisationService.contribuerEvenementielle(
                new ContribuerEvenementRequest(groupeId, typeId, membreId, null, BigDecimal.valueOf(2000)),
                membreId
        )).isInstanceOf(BusinessException.class).hasMessageContaining("minimum");

        // Montant libre valide -> accepté
        CotisationDto dto = cotisationService.contribuerEvenementielle(
                new ContribuerEvenementRequest(groupeId, typeId, membreId, null, BigDecimal.valueOf(15000)),
                membreId
        );
        assertThat(dto.montantDu()).isEqualByComparingTo("15000");
        assertThat(dto.membreId()).isEqualTo(membreId);
    }

    @Test
    @DisplayName("Génère automatiquement les cotisations obligatoires sur événement Kafka REUNION_DEMARREE (F-08)")
    void testGenerationAutomatiqueSurReunionDemarree() {
        CotisationService cotisationService = new CotisationService(
                cotisationRepository, typeCotisationRepository, penaliteService, eventPublisher);
        GouvernanceEventsConsumer consumer = new GouvernanceEventsConsumer(cotisationService, gouvernanceMembresClient);

        UUID groupeId = UUID.randomUUID();
        UUID reunionId = UUID.randomUUID();
        UUID membre1 = UUID.randomUUID();
        UUID membre2 = UUID.randomUUID();

        TypeCotisation potType = new TypeCotisation(
                UUID.randomUUID(), groupeId, "Pot mensuel", null,
                CategorieCotisation.ROTATIVE_POT, BigDecimal.valueOf(50000), true, true, "ACTIF"
        );

        when(gouvernanceMembresClient.listerMembresActifsIds(groupeId)).thenReturn(List.of(membre1, membre2));
        when(typeCotisationRepository.findByGroupeIdAndEstObligatoireTrueAndStatut(groupeId, "ACTIF"))
                .thenReturn(List.of(potType));
        when(cotisationRepository.findByReunionIdAndMembreIdAndTypeCotisationId(any(), any(), any()))
                .thenReturn(Optional.empty());
        when(cotisationRepository.save(any(Cotisation.class))).thenAnswer(inv -> {
            Cotisation c = inv.getArgument(0);
            c.setId(UUID.randomUUID());
            return c;
        });

        DomainEvent event = new DomainEvent(
                UUID.randomUUID(), "REUNION_DEMARREE", "ms-gouvernance", groupeId, null,
                Instant.now(), Map.of("reunionId", reunionId.toString(), "titre", "Séance #4")
        );

        consumer.onGouvernanceEvent(event);

        verify(cotisationRepository, times(2)).save(any(Cotisation.class));
        verify(eventPublisher, times(2)).publierCotisationCreee(any(), any(), eq(groupeId), eq(reunionId), eq(BigDecimal.valueOf(50000)));
    }

    @Test
    @DisplayName("Multiplie le pot rotatif par le nombre de parts (0.5 et 2.0) tout en gardant le secours fixe (F-27)")
    void testGenerationCotisationsAvecPartsMultiplesEtDemiPart() {
        CotisationService cotisationService = new CotisationService(
                cotisationRepository, typeCotisationRepository, penaliteService, eventPublisher, partMembreRepository);

        UUID groupeId = UUID.randomUUID();
        UUID reunionId = UUID.randomUUID();
        UUID membreDouble = UUID.randomUUID();
        UUID membreDemi = UUID.randomUUID();

        TypeCotisation potType = new TypeCotisation(
                UUID.randomUUID(), groupeId, "Pot rotatif", null,
                CategorieCotisation.ROTATIVE_POT, BigDecimal.valueOf(50000), true, true, "ACTIF"
        );
        TypeCotisation secoursType = new TypeCotisation(
                UUID.randomUUID(), groupeId, "Secours", null,
                CategorieCotisation.SECOURS_DECES, BigDecimal.valueOf(5000), false, true, "ACTIF"
        );

        PartMembre pDouble = new PartMembre();
        pDouble.setMembreId(membreDouble);
        pDouble.setNombreParts(new BigDecimal("2.00"));
        PartMembre pDemi = new PartMembre();
        pDemi.setMembreId(membreDemi);
        pDemi.setNombreParts(new BigDecimal("0.50"));

        when(typeCotisationRepository.findByGroupeIdAndEstObligatoireTrueAndStatut(groupeId, "ACTIF"))
                .thenReturn(List.of(potType, secoursType));
        when(partMembreRepository.findByGroupeIdOrderByMembreNomAsc(groupeId))
                .thenReturn(List.of(pDouble, pDemi));
        when(cotisationRepository.findByReunionIdAndMembreIdAndTypeCotisationId(any(), any(), any()))
                .thenReturn(Optional.empty());
        when(cotisationRepository.save(any(Cotisation.class))).thenAnswer(inv -> {
            Cotisation c = inv.getArgument(0);
            c.setId(UUID.randomUUID());
            return c;
        });

        List<CotisationDto> generated = cotisationService.genererCotisationsPourReunion(
                new GenererCotisationsReunionRequest(groupeId, reunionId, List.of(membreDouble, membreDemi), LocalDate.now().plusDays(7))
        );

        assertThat(generated).hasSize(4);
        assertThat(generated.stream()
                .filter(c -> c.membreId().equals(membreDouble) && c.typeCotisationId().equals(potType.getId()))
                .findFirst().orElseThrow().montantDu()).isEqualByComparingTo("100000");
        assertThat(generated.stream()
                .filter(c -> c.membreId().equals(membreDemi) && c.typeCotisationId().equals(potType.getId()))
                .findFirst().orElseThrow().montantDu()).isEqualByComparingTo("25000");
        assertThat(generated.stream()
                .filter(c -> c.membreId().equals(membreDouble) && c.typeCotisationId().equals(secoursType.getId()))
                .findFirst().orElseThrow().montantDu()).isEqualByComparingTo("5000");
    }
}
