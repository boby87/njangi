package com.njangi.finances.paiement.service;

import com.njangi.finances.event.FinancesEventPublisher;
import com.njangi.finances.exception.BusinessException;
import com.njangi.finances.paiement.dto.CheckoutCarteResponseDto;
import com.njangi.finances.paiement.dto.DevisCarteDiasporaDto;
import com.njangi.finances.paiement.dto.InitierPaiementCarteRequest;
import com.njangi.finances.paiement.dto.PaiementDto;
import com.njangi.finances.paiement.entity.ModePaiement;
import com.njangi.finances.paiement.entity.Paiement;
import com.njangi.finances.paiement.entity.StatutPaiement;
import com.njangi.finances.paiement.repository.PaiementRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import tools.jackson.databind.ObjectMapper;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class StripeDiasporaServiceTest {

    @Mock
    private PaiementRepository paiementRepository;
    @Mock
    private PaiementService paiementService;
    @Mock
    private FinancesEventPublisher eventPublisher;

    private StripeDiasporaService stripeDiasporaService;

    @BeforeEach
    void setUp() {
        stripeDiasporaService = new StripeDiasporaService(
                paiementRepository,
                paiementService,
                eventPublisher,
                new ObjectMapper(),
                "",
                "whsec_test_secret_123456",
                "https://api.stripe.com",
                "https://njangi.kopsdev.com",
                new BigDecimal("605.0000"),
                new BigDecimal("770.0000"),
                new BigDecimal("440.0000")
        );
    }

    @Test
    @DisplayName("Calcule la conversion fixe EUR -> XAF (parité BEAC 655.957) et rejette devise inconnue")
    void testCalculDevisDiaspora() {
        DevisCarteDiasporaDto eur = stripeDiasporaService.calculerDevis(new BigDecimal("65596"), "EUR");
        assertEquals("EUR", eur.deviseOrigine());
        assertEquals(new BigDecimal("100.00"), eur.montantDeviseOrigine());
        assertFalse(eur.stripeActif());

        DevisCarteDiasporaDto usd = stripeDiasporaService.calculerDevis(new BigDecimal("60500"), "usd");
        assertEquals("USD", usd.deviseOrigine());
        assertEquals(new BigDecimal("100.00"), usd.montantDeviseOrigine());

        assertThrows(BusinessException.class, () ->
                stripeDiasporaService.calculerDevis(new BigDecimal("10000"), "JPY"));
    }

    @Test
    @DisplayName("Initie un paiement carte Diaspora idempotent en mode simulation si STRIPE_SECRET_KEY est vide")
    void testInitierCheckoutSimulation() {
        UUID cotId = UUID.randomUUID();
        UUID memId = UUID.randomUUID();
        UUID grpId = UUID.randomUUID();

        when(paiementRepository.findByCleIdempotence("idem-card-1")).thenReturn(Optional.empty());
        when(paiementRepository.save(any(Paiement.class))).thenAnswer(inv -> {
            Paiement p = inv.getArgument(0);
            p.setId(UUID.randomUUID());
            return p;
        });
        when(paiementService.toDto(any(Paiement.class))).thenAnswer(inv -> {
            Paiement p = inv.getArgument(0);
            return new PaiementDto(
                    p.getId(), p.getCotisationId(), p.getMembreId(), p.getGroupeId(),
                    p.getMontant(), p.getModePaiement(), p.getCleIdempotence(), p.getReference(),
                    null, null, p.getOperateur(), p.getStatut(), null, null, p.getCommentaire(), null, null
            );
        });

        CheckoutCarteResponseDto res = stripeDiasporaService.initierCheckoutCarte(new InitierPaiementCarteRequest(
                cotId, memId, grpId, new BigDecimal("50000"), "EUR", "idem-card-1",
                "diaspora@njangi.cm", null, null, null
        ));

        assertTrue(res.modeSimulation());
        assertEquals("EUR", res.deviseOrigine());
        assertEquals(new BigDecimal("76.22"), res.montantDeviseOrigine());
        assertEquals(ModePaiement.CARTE_BANCAIRE, res.paiement().modePaiement());
        assertEquals(StatutPaiement.EN_COURS, res.paiement().statut());
        verify(eventPublisher).publierPaiementInitie(any(), eq(cotId), eq(memId), eq(grpId), any(), eq(ModePaiement.CARTE_BANCAIRE), any());
    }

    @Test
    @DisplayName("Vérifie la signature HMAC-SHA256 Stripe-Signature et rejette toute falsification")
    void testVerificationSignatureStripe() {
        String payload = "{\"type\":\"checkout.session.completed\",\"data\":{\"object\":{\"id\":\"cs_test_1\"}}}";
        long now = Instant.now().getEpochSecond();
        String sig = StripeDiasporaService.calculerHmacSha256Hex(now + "." + payload, "whsec_test_secret_123456");

        assertDoesNotThrow(() ->
                stripeDiasporaService.verifierSignatureStripe(payload, "t=" + now + ",v1=" + sig));

        assertThrows(BusinessException.class, () ->
                stripeDiasporaService.verifierSignatureStripe(payload, "t=" + now + ",v1=0000000000000000"));

        assertThrows(BusinessException.class, () ->
                stripeDiasporaService.verifierSignatureStripe(payload, null));
    }
}
