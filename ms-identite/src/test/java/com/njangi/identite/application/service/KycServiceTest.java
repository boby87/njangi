package com.njangi.identite.application.service;

import com.njangi.identite.application.dto.DecisionKycRequest;
import com.njangi.identite.application.dto.DossierKycDto;
import com.njangi.identite.domain.exception.BusinessException;
import com.njangi.identite.domain.model.AdhesionGroupe;
import com.njangi.identite.domain.model.DossierKyc;
import com.njangi.identite.domain.model.RoleMembre;
import com.njangi.identite.domain.model.StatutKyc;
import com.njangi.identite.domain.model.StatutMembre;
import com.njangi.identite.domain.model.StatutUtilisateur;
import com.njangi.identite.domain.model.TypeDocumentKyc;
import com.njangi.identite.domain.model.Utilisateur;
import com.njangi.identite.domain.port.out.AdhesionRepositoryPort;
import com.njangi.identite.domain.port.out.DossierKycRepositoryPort;
import com.njangi.identite.domain.port.out.KycStoragePort;
import com.njangi.identite.domain.port.out.UtilisateurRepositoryPort;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.nio.charset.StandardCharsets;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class KycServiceTest {

    @Mock
    private DossierKycRepositoryPort kycRepository;
    @Mock
    private KycStoragePort storagePort;
    @Mock
    private UtilisateurRepositoryPort utilisateurRepository;
    @Mock
    private AdhesionRepositoryPort adhesionRepository;

    private KycService kycService;

    @BeforeEach
    void setUp() {
        kycService = new KycService(kycRepository, storagePort, utilisateurRepository, adhesionRepository);
    }

    @Test
    @DisplayName("Soumet un document PDF valide, masque le numéro CNI et calcule le SHA-256")
    void testSoumettreDocumentPdfValide() {
        UUID userId = UUID.randomUUID();
        Utilisateur u = new Utilisateur();
        u.setId(userId);
        u.setStatut(StatutUtilisateur.EN_ATTENTE_VERIFICATION);

        byte[] pdfBytes = "%PDF-1.7 test content".getBytes(StandardCharsets.UTF_8);

        when(utilisateurRepository.trouverParId(userId)).thenReturn(Optional.of(u));
        when(storagePort.stocker(eq(userId), any(), eq("pdf"))).thenReturn("user/kyc-1.pdf");
        when(kycRepository.sauvegarder(any(DossierKyc.class))).thenAnswer(inv -> {
            DossierKyc d = inv.getArgument(0);
            d.setId(UUID.randomUUID());
            return d;
        });

        DossierKycDto dto = kycService.soumettreDocument(
                userId, TypeDocumentKyc.CNI, "112233445566", "ma_cni.pdf", pdfBytes
        );

        assertEquals(StatutKyc.EN_ATTENTE, dto.statut());
        assertEquals("****5566", dto.numeroDocumentMasque());
        assertEquals("application/pdf", dto.contentType());
        assertEquals(64, dto.empreinteSha256().length());
    }

    @Test
    @DisplayName("Rejette un fichier dont les magic bytes ne correspondent ni à JPEG, PNG ni PDF")
    void testRejetFichierInvalide() {
        UUID userId = UUID.randomUUID();
        Utilisateur u = new Utilisateur();
        u.setId(userId);
        when(utilisateurRepository.trouverParId(userId)).thenReturn(Optional.of(u));

        byte[] fakeExe = "MZ-NOT-A-VALID-DOC".getBytes(StandardCharsets.UTF_8);

        assertThrows(BusinessException.class, () ->
                kycService.soumettreDocument(userId, TypeDocumentKyc.PASSEPORT, "AB123456", "virus.exe", fakeExe)
        );
    }

    @Test
    @DisplayName("Permet à un Président d'approuver un dossier KYC et interdit l'auto-validation")
    void testApprobationParPresidentEtInterdictionAutoValidation() {
        UUID dossierId = UUID.randomUUID();
        UUID userId = UUID.randomUUID();
        UUID presidentId = UUID.randomUUID();

        DossierKyc dossier = new DossierKyc();
        dossier.setId(dossierId);
        dossier.setUtilisateurId(userId);
        dossier.setStatut(StatutKyc.EN_ATTENTE);

        LocalDateTime now = LocalDateTime.now();
        AdhesionGroupe adhPres = new AdhesionGroupe(
                UUID.randomUUID(), presidentId, UUID.randomUUID(),
                RoleMembre.PRESIDENT, StatutMembre.ACTIF, now, now
        );

        Utilisateur u = new Utilisateur();
        u.setId(userId);
        u.setStatut(StatutUtilisateur.EN_ATTENTE_VERIFICATION);

        when(adhesionRepository.trouverParUtilisateurId(presidentId)).thenReturn(List.of(adhPres));
        when(kycRepository.trouverParId(dossierId)).thenReturn(Optional.of(dossier));
        when(utilisateurRepository.trouverParId(userId)).thenReturn(Optional.of(u));
        when(kycRepository.sauvegarder(any(DossierKyc.class))).thenAnswer(inv -> inv.getArgument(0));

        DossierKycDto approved = kycService.decider(dossierId, presidentId, new DecisionKycRequest(true, null));
        assertEquals(StatutKyc.APPROUVE, approved.statut());
        assertEquals(StatutUtilisateur.ACTIF, u.getStatut());

        // Auto-validation interdite même pour un président
        AdhesionGroupe adhSelf = new AdhesionGroupe(
                UUID.randomUUID(), userId, UUID.randomUUID(),
                RoleMembre.PRESIDENT, StatutMembre.ACTIF, now, now
        );
        when(adhesionRepository.trouverParUtilisateurId(userId)).thenReturn(List.of(adhSelf));

        assertThrows(BusinessException.class, () ->
                kycService.decider(dossierId, userId, new DecisionKycRequest(true, null))
        );
    }
}
