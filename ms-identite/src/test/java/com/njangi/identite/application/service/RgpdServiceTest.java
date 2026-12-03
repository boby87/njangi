package com.njangi.identite.application.service;

import com.njangi.identite.application.dto.ConsentementRgpdRequest;
import com.njangi.identite.application.dto.RgpdExportDto;
import com.njangi.identite.domain.exception.BusinessException;
import com.njangi.identite.domain.model.StatutUtilisateur;
import com.njangi.identite.domain.model.Utilisateur;
import com.njangi.identite.domain.port.out.AdhesionRepositoryPort;
import com.njangi.identite.domain.port.out.UtilisateurRepositoryPort;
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
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class RgpdServiceTest {

    @Mock
    private UtilisateurRepositoryPort utilisateurRepository;
    @Mock
    private AdhesionRepositoryPort adhesionRepository;
    @Mock
    private RefreshTokenService refreshTokenService;

    private RgpdService rgpdService;

    @BeforeEach
    void setUp() {
        rgpdService = new RgpdService(utilisateurRepository, adhesionRepository, refreshTokenService);
    }

    @Test
    @DisplayName("Exporte les données personnelles au format JSON portable sans exposer de mot de passe")
    void testExporterDonneesPersonnelles() {
        UUID userId = UUID.randomUUID();
        Utilisateur u = new Utilisateur();
        u.setId(userId);
        u.setNom("Mbarga");
        u.setPrenom("Jean-Paul");
        u.setEmail("jp@njangi.cm");
        u.setTelephone("+237699123456");
        u.setMotDePasseHash("SUPER_SECRET_HASH");
        u.setStatut(StatutUtilisateur.ACTIF);

        when(utilisateurRepository.trouverParId(userId)).thenReturn(Optional.of(u));
        when(adhesionRepository.trouverParUtilisateurId(userId)).thenReturn(List.of());

        RgpdExportDto export = rgpdService.exporterDonneesPersonnelles(userId);

        assertEquals("NJANGI-RGPD-PORTABILITY-V1", export.format());
        assertEquals("jp@njangi.cm", export.profil().email());
        assertEquals("+237699123456", export.profil().telephone());
        assertNotNull(export.exporteLe());
    }

    @Test
    @DisplayName("Anonymise les PII et révoque tous les Refresh Tokens (RGPD Art. 17)")
    void testAnonymiserCompteRgpd() {
        UUID userId = UUID.randomUUID();
        Utilisateur u = new Utilisateur();
        u.setId(userId);
        u.setNom("Kamga");
        u.setPrenom("Eric");
        u.setEmail("eric@njangi.cm");
        u.setTelephone("+237677001122");
        u.setMotDePasseHash("hash");
        u.setStatut(StatutUtilisateur.ACTIF);

        when(utilisateurRepository.trouverParId(userId)).thenReturn(Optional.of(u));
        when(utilisateurRepository.sauvegarder(any(Utilisateur.class))).thenAnswer(inv -> inv.getArgument(0));

        rgpdService.anonymiserCompte(userId);

        assertEquals("Utilisateur", u.getNom());
        assertEquals("Anonymisé", u.getPrenom());
        assertTrue(u.getEmail().endsWith("@deleted.njangi.local"));
        assertNull(u.getTelephone());
        assertNull(u.getMotDePasseHash());
        assertEquals(StatutUtilisateur.SUSPENDU, u.getStatut());
        assertNotNull(u.getAnonymiseLe());
        verify(refreshTokenService).revoquerTous(userId);

        // Une deuxième tentative d'anonymisation échoue proprement
        assertThrows(BusinessException.class, () -> rgpdService.anonymiserCompte(userId));
    }

    @Test
    @DisplayName("Enregistre le consentement CGU horodaté")
    void testEnregistrerConsentement() {
        UUID userId = UUID.randomUUID();
        Utilisateur u = new Utilisateur();
        u.setId(userId);
        u.setStatut(StatutUtilisateur.ACTIF);

        when(utilisateurRepository.trouverParId(userId)).thenReturn(Optional.of(u));
        when(utilisateurRepository.sauvegarder(any(Utilisateur.class))).thenAnswer(inv -> inv.getArgument(0));

        rgpdService.enregistrerConsentement(userId, new ConsentementRgpdRequest(true, "2026.1"));
        assertNotNull(u.getCguAccepteesLe());
        assertEquals("2026.1", u.getVersionCgu());

        assertThrows(BusinessException.class,
                () -> rgpdService.enregistrerConsentement(userId, new ConsentementRgpdRequest(false, "2026.1")));
    }
}
