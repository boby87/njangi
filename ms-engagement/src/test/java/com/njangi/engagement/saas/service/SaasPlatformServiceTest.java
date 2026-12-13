package com.njangi.engagement.saas.service;

import com.njangi.engagement.audit.repository.AuditLogRepository;
import com.njangi.engagement.audit.service.AuditLogService;
import com.njangi.engagement.saas.dto.SaasDtos.DroitsForfaitDto;
import com.njangi.engagement.saas.entity.AbonnementGroupe;
import com.njangi.engagement.saas.entity.CodeForfait;
import com.njangi.engagement.saas.entity.CycleFacturation;
import com.njangi.engagement.saas.entity.StatutAbonnement;
import com.njangi.engagement.saas.repository.AbonnementGroupeRepository;
import com.njangi.engagement.saas.repository.FactureAbonnementRepository;
import com.njangi.engagement.statistique.repository.StatistiqueGroupeRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.web.client.RestClient;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class SaasPlatformServiceTest {

    @Mock
    private AbonnementGroupeRepository abonnementRepository;
    @Mock
    private FactureAbonnementRepository factureRepository;
    @Mock
    private StatistiqueGroupeRepository statistiqueRepository;
    @Mock
    private AuditLogRepository auditLogRepository;
    @Mock
    private AuditLogService auditLogService;
    @Mock
    private RestClient eurekaRestClient;

    private SaasPlatformService service;

    @BeforeEach
    void setUp() {
        service = new SaasPlatformService(
                abonnementRepository,
                factureRepository,
                statistiqueRepository,
                auditLogRepository,
                auditLogService,
                eurekaRestClient,
                "admin@njangi.cm"
        );
    }

    @Test
    void obtenirDroitsForfait_sansAbonnement_retourneGratuit15MembresSansPro() {
        UUID groupeId = UUID.randomUUID();
        when(abonnementRepository.findByGroupeId(groupeId)).thenReturn(Optional.empty());

        DroitsForfaitDto droits = service.obtenirDroitsForfait(groupeId);

        assertThat(droits.planEffectif()).isEqualTo(CodeForfait.GRATUIT);
        assertThat(droits.limiteMembres()).isEqualTo(15);
        assertThat(droits.actif()).isTrue();
        assertThat(droits.estExpire()).isFalse();
        assertThat(droits.accesNjangiV2()).isFalse();
        assertThat(droits.accesVitrine()).isFalse();
        assertThat(droits.accesImportExcel()).isFalse();
        assertThat(droits.accesSondages()).isFalse();
    }

    @Test
    void obtenirDroitsForfait_proEssaiValide_autoriseToutesFonctionnalitesEt60Membres() {
        UUID groupeId = UUID.randomUUID();
        AbonnementGroupe abo = creerAbonnement(groupeId, CodeForfait.PRO, StatutAbonnement.ESSAI, LocalDateTime.now().plusDays(10));
        when(abonnementRepository.findByGroupeId(groupeId)).thenReturn(Optional.of(abo));

        DroitsForfaitDto droits = service.obtenirDroitsForfait(groupeId);

        assertThat(droits.planEffectif()).isEqualTo(CodeForfait.PRO);
        assertThat(droits.limiteMembres()).isEqualTo(60);
        assertThat(droits.actif()).isTrue();
        assertThat(droits.estExpire()).isFalse();
        assertThat(droits.accesNjangiV2()).isTrue();
        assertThat(droits.accesVitrine()).isTrue();
        assertThat(droits.accesImportExcel()).isTrue();
        assertThat(droits.accesSondages()).isTrue();
    }

    @Test
    void obtenirDroitsForfait_proExpire_retombeSurLimitesGratuit() {
        UUID groupeId = UUID.randomUUID();
        AbonnementGroupe abo = creerAbonnement(groupeId, CodeForfait.PRO, StatutAbonnement.ESSAI, LocalDateTime.now().minusDays(1));
        when(abonnementRepository.findByGroupeId(groupeId)).thenReturn(Optional.of(abo));

        DroitsForfaitDto droits = service.obtenirDroitsForfait(groupeId);

        assertThat(droits.planCode()).isEqualTo(CodeForfait.PRO);
        assertThat(droits.planEffectif()).isEqualTo(CodeForfait.GRATUIT);
        assertThat(droits.statut()).isEqualTo(StatutAbonnement.EXPIRE);
        assertThat(droits.estExpire()).isTrue();
        assertThat(droits.actif()).isFalse();
        assertThat(droits.limiteMembres()).isEqualTo(15);
        assertThat(droits.accesNjangiV2()).isFalse();
        assertThat(droits.accesImportExcel()).isFalse();
    }

    @Test
    void obtenirDroitsForfait_federationActif_autorise500Membres() {
        UUID groupeId = UUID.randomUUID();
        AbonnementGroupe abo = creerAbonnement(groupeId, CodeForfait.FEDERATION, StatutAbonnement.ACTIF, LocalDateTime.now().plusDays(200));
        when(abonnementRepository.findByGroupeId(groupeId)).thenReturn(Optional.of(abo));

        DroitsForfaitDto droits = service.obtenirDroitsForfait(groupeId);

        assertThat(droits.planEffectif()).isEqualTo(CodeForfait.FEDERATION);
        assertThat(droits.limiteMembres()).isEqualTo(500);
        assertThat(droits.accesNjangiV2()).isTrue();
    }

    private AbonnementGroupe creerAbonnement(UUID groupeId, CodeForfait plan, StatutAbonnement statut, LocalDateTime dateFin) {
        AbonnementGroupe a = new AbonnementGroupe();
        a.setId(UUID.randomUUID());
        a.setGroupeId(groupeId);
        a.setGroupeNom("Tontine Test");
        a.setPlanCode(plan);
        a.setCycle(CycleFacturation.MENSUEL);
        a.setStatut(statut);
        a.setPrixXaf(BigDecimal.valueOf(plan.getPrixMensuelXaf()));
        a.setLimiteMembres(plan.getLimiteMembres());
        a.setDateDebut(LocalDateTime.now().minusDays(5));
        a.setDateFin(dateFin);
        return a;
    }
}
