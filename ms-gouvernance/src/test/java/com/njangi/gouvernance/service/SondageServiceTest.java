package com.njangi.gouvernance.service;

import com.njangi.gouvernance.dto.SondageDtos.*;
import com.njangi.gouvernance.entity.SondageGroupe;
import com.njangi.gouvernance.entity.StatutSondage;
import com.njangi.gouvernance.entity.VoteSondage;
import com.njangi.gouvernance.exception.BusinessException;
import com.njangi.gouvernance.repository.GroupeRepository;
import com.njangi.gouvernance.repository.SondageGroupeRepository;
import com.njangi.gouvernance.repository.VoteSondageRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class SondageServiceTest {

    @Mock private SondageGroupeRepository sondageRepository;
    @Mock private VoteSondageRepository voteRepository;
    @Mock private GroupeRepository groupeRepository;
    @Mock private RbacGouvernanceService rbacService;

    private SondageService service;

    @BeforeEach
    void setUp() {
        service = new SondageService(sondageRepository, voteRepository, groupeRepository, rbacService);
    }

    @Test
    @DisplayName("F-29 : Crée un sondage, enregistre un vote unique et bloque le double vote")
    void testCreationVoteUniqueEtCloture() {
        UUID groupeId = UUID.randomUUID();
        UUID sondageId = UUID.randomUUID();
        UUID membreId = UUID.randomUUID();

        when(groupeRepository.existsById(groupeId)).thenReturn(true);
        when(sondageRepository.save(any(SondageGroupe.class))).thenAnswer(inv -> {
            SondageGroupe s = inv.getArgument(0);
            if (s.getId() == null) s.setId(sondageId);
            return s;
        });
        when(voteRepository.findBySondageIdOrderByDateVoteAsc(sondageId)).thenReturn(List.of());

        SondageDto cree = service.creerSondage(groupeId, new CreerSondageRequest(
                "Aide exceptionnelle mariage Paul ?",
                "Montant proposé : 50 000 XAF sur la caisse secours",
                List.of("Pour (50 000 XAF)", "Pour (25 000 XAF)", "Contre"),
                "Jean-Paul Mbarga",
                null
        ), membreId);

        assertEquals(3, cree.options().size());
        assertEquals("OUVERT", cree.statut());

        SondageGroupe entity = new SondageGroupe();
        entity.setId(sondageId);
        entity.setGroupeId(groupeId);
        entity.setTitre(cree.titre());
        entity.setOptionsTexte("Pour (50 000 XAF)\nPour (25 000 XAF)\nContre");
        entity.setStatut(StatutSondage.OUVERT);

        when(sondageRepository.findById(sondageId)).thenReturn(Optional.of(entity));
        when(voteRepository.existsBySondageIdAndMembreId(sondageId, membreId)).thenReturn(false);
        VoteSondage savedVote = new VoteSondage();
        savedVote.setSondageId(sondageId);
        savedVote.setMembreId(membreId);
        savedVote.setMembreNom("Clarisse Nkomo");
        savedVote.setOptionIndex(0);
        when(voteRepository.save(any(VoteSondage.class))).thenReturn(savedVote);
        when(voteRepository.findBySondageIdOrderByDateVoteAsc(sondageId)).thenReturn(List.of(savedVote));

        SondageDto apresVote = service.voter(sondageId, new VoterSondageRequest(0, membreId, "Clarisse Nkomo"), membreId);
        assertEquals(1, apresVote.totalVotes());
        assertEquals(0, apresVote.monChoixIndex());
        assertEquals(100, apresVote.options().get(0).pourcentage());

        // Double vote bloqué
        when(voteRepository.existsBySondageIdAndMembreId(sondageId, membreId)).thenReturn(true);
        assertThrows(BusinessException.class, () -> service.voter(
                sondageId, new VoterSondageRequest(1, membreId, "Clarisse Nkomo"), membreId
        ));

        SondageDto cloture = service.cloturerSondage(sondageId, membreId);
        assertEquals("CLOTURE", cloture.statut());
    }
}
