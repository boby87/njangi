package com.njangi.finances.njangiv2.service;

import com.njangi.finances.exception.BusinessException;
import com.njangi.finances.njangiv2.dto.NjangiV2Dtos.*;
import com.njangi.finances.njangiv2.entity.*;
import com.njangi.finances.njangiv2.repository.*;
import com.njangi.finances.security.FinancesRbacService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class NjangiV2ServiceTest {

    @Mock private PartMembreRepository partRepository;
    @Mock private PretCaisseRepository pretRepository;
    @Mock private EncherePotRepository enchereRepository;
    @Mock private OffreEnchereRepository offreRepository;
    @Mock private FinancesRbacService rbacService;

    private NjangiV2Service service;

    @BeforeEach
    void setUp() {
        service = new NjangiV2Service(partRepository, pretRepository, enchereRepository, offreRepository, rbacService);
    }

    @Test
    @DisplayName("F-27 : Accepte demi-part (0.5) et parts multiples (2.0), rejette 1.3")
    void testPartsMultiplesEtDemiPart() {
        UUID groupeId = UUID.randomUUID();
        UUID membreId = UUID.randomUUID();
        when(partRepository.findByGroupeIdAndMembreId(groupeId, membreId)).thenReturn(Optional.empty());
        when(partRepository.save(any(PartMembre.class))).thenAnswer(inv -> {
            PartMembre p = inv.getArgument(0);
            p.setId(UUID.randomUUID());
            return p;
        });

        PartMembreDto demi = service.definirPartMembre(groupeId, new DefinirPartMembreRequest(
                membreId, "Alice Mbarga", null, new BigDecimal("0.50"), "Paul Kamga", "Demi-part partagée"
        ), UUID.randomUUID());
        assertEquals(new BigDecimal("0.50"), demi.nombreParts());
        assertEquals("Paul Kamga", demi.coTitulaireNom());

        assertThrows(BusinessException.class, () -> service.definirPartMembre(groupeId, new DefinirPartMembreRequest(
                membreId, "Alice Mbarga", null, new BigDecimal("1.30"), null, null
        ), UUID.randomUUID()));
    }

    @Test
    @DisplayName("F-26 : Calcule les intérêts d'un prêt, solde après remboursement et répartit la Cassation au prorata des parts")
    void testPretEtCassation() {
        UUID groupeId = UUID.randomUUID();
        UUID emprunteurId = UUID.randomUUID();
        when(pretRepository.save(any(PretCaisse.class))).thenAnswer(inv -> {
            PretCaisse p = inv.getArgument(0);
            if (p.getId() == null) p.setId(UUID.randomUUID());
            return p;
        });

        PretCaisseDto pretDto = service.accorderPret(new AccorderPretRequest(
                groupeId, null, emprunteurId, "Paul Kamga", "Jean-Paul Mbarga",
                new BigDecimal("100000"), new BigDecimal("5.00"), 3, "Fonds de commerce"
        ), UUID.randomUUID());

        assertEquals(new BigDecimal("15000"), pretDto.montantInteretsXaf());
        assertEquals(new BigDecimal("115000"), pretDto.montantTotalDuXaf());
        assertEquals("ACTIF", pretDto.statut());

        PretCaisse savedPret = new PretCaisse();
        savedPret.setId(pretDto.id());
        savedPret.setGroupeId(groupeId);
        savedPret.setEmprunteurId(emprunteurId);
        savedPret.setEmprunteurNom("Paul Kamga");
        savedPret.setMontantPrincipalXaf(new BigDecimal("100000"));
        savedPret.setMontantInteretsXaf(new BigDecimal("15000"));
        savedPret.setMontantTotalDuXaf(new BigDecimal("115000"));
        savedPret.setMontantRembourseXaf(BigDecimal.ZERO);
        savedPret.setStatut(StatutPret.ACTIF);

        when(pretRepository.findById(pretDto.id())).thenReturn(Optional.of(savedPret));
        PretCaisseDto solde = service.rembourserPret(pretDto.id(), new RembourserPretRequest(new BigDecimal("115000")), UUID.randomUUID());
        assertEquals("REMBOURSE", solde.statut());
        assertEquals(BigDecimal.ZERO, solde.resteAPayerXaf());

        // Simulation Cassation : 15 000 XAF intérêts prêts + 25 000 XAF enchère adjugée = 40 000 XAF répartis entre 1 part et 3 parts (total 4 parts)
        EncherePot adj = new EncherePot();
        adj.setId(UUID.randomUUID());
        adj.setGroupeId(groupeId);
        adj.setStatut(StatutEnchere.ADJUGEE);
        adj.setMeilleureOffreXaf(new BigDecimal("25000"));

        PartMembre p1 = new PartMembre();
        p1.setMembreId(UUID.randomUUID());
        p1.setMembreNom("Membre A");
        p1.setNombreParts(new BigDecimal("1.00"));

        PartMembre p2 = new PartMembre();
        p2.setMembreId(UUID.randomUUID());
        p2.setMembreNom("Membre B (3 noms)");
        p2.setNombreParts(new BigDecimal("3.00"));

        when(pretRepository.findByGroupeIdOrderByCreatedAtDesc(groupeId)).thenReturn(List.of(savedPret));
        when(enchereRepository.findByGroupeIdOrderByOuverteLeDesc(groupeId)).thenReturn(List.of(adj));
        when(partRepository.findByGroupeIdOrderByMembreNomAsc(groupeId)).thenReturn(List.of(p1, p2));

        BilanCassationDto cassation = service.calculerBilanCassation(groupeId);
        assertEquals(new BigDecimal("40000"), cassation.totalBeneficesDistribuablesXaf());
        assertEquals(new BigDecimal("4.00"), cassation.totalPartsGroupe());
        assertEquals(new BigDecimal("10000"), cassation.repartitionMembres().get(0).beneficeAttribueXaf());
        assertEquals(new BigDecimal("30000"), cassation.repartitionMembres().get(1).beneficeAttribueXaf());
    }

    @Test
    @DisplayName("F-28 : Valide les enchères croissantes (« vente de la bouffe ») et calcule le net versé au gagnant")
    void testVenteEncheresPot() {
        UUID enchereId = UUID.randomUUID();
        UUID groupeId = UUID.randomUUID();
        EncherePot enchere = new EncherePot();
        enchere.setId(enchereId);
        enchere.setGroupeId(groupeId);
        enchere.setLibelle("Vente Séance #4");
        enchere.setMontantPotXaf(new BigDecimal("500000"));
        enchere.setMiseMinimaleXaf(new BigDecimal("10000"));
        enchere.setMeilleureOffreXaf(BigDecimal.ZERO);
        enchere.setStatut(StatutEnchere.OUVERTE);

        when(enchereRepository.findById(enchereId)).thenReturn(Optional.of(enchere));
        when(enchereRepository.save(any(EncherePot.class))).thenAnswer(inv -> inv.getArgument(0));
        when(offreRepository.save(any(OffreEnchere.class))).thenAnswer(inv -> inv.getArgument(0));
        when(offreRepository.findByEnchereIdOrderByMontantOffreXafDescDateOffreAsc(enchereId)).thenReturn(List.of());

        UUID membre1 = UUID.randomUUID();
        EncherePotDto afterBid = service.placerOffre(enchereId, new PlacerOffreEnchereRequest(
                membre1, "Clarisse Nkomo", new BigDecimal("35000")
        ), membre1);

        assertEquals(new BigDecimal("35000"), afterBid.meilleureOffreXaf());
        assertEquals(new BigDecimal("465000"), afterBid.montantNetGagnantXaf());

        // Offre inférieure ou égale rejetée
        assertThrows(BusinessException.class, () -> service.placerOffre(enchereId, new PlacerOffreEnchereRequest(
                UUID.randomUUID(), "Autre", new BigDecimal("35000")
        ), UUID.randomUUID()));

        EncherePotDto adjugee = service.adjugerEnchere(enchereId, UUID.randomUUID());
        assertEquals("ADJUGEE", adjugee.statut());
        assertEquals(new BigDecimal("465000"), adjugee.montantNetGagnantXaf());
    }
}
