import { TestBed } from '@angular/core/testing';
import { provideHttpClient } from '@angular/common/http';
import { provideRouter } from '@angular/router';
import { AuthService } from '@core/services/auth.service';
import { SaasService } from '@core/services/saas.service';
import { AbonnementComponent } from './abonnement/abonnement.component';
import { SuperAdminComponent } from './super-admin/super-admin.component';

describe('Monétisation SaaS & Console Super-Admin (F-35)', () => {
  beforeEach(() => {
    TestBed.configureTestingModule({
      imports: [AbonnementComponent, SuperAdminComponent],
      providers: [
        provideHttpClient(),
        provideRouter([{ path: 'dashboard', redirectTo: '' }]),
      ],
    });
    const authService = TestBed.inject(AuthService);
    authService.connexionDemo();
  });

  it('permet de basculer Mensuel/Annuel, calculer le prix et souscrire un forfait sur /abonnements', () => {
    const fixture = TestBed.createComponent(AbonnementComponent);
    fixture.detectChanges();
    const comp = fixture.componentInstance;

    expect(comp.plans().length).toBe(3);
    expect(comp.cycleChoisi()).toBe('ANNUEL');

    comp.ouvrirSouscription('PRO');
    expect(comp.montantSelectionneXaf()).toBe(48000);

    comp.choisirCycle('MENSUEL');
    expect(comp.montantSelectionneXaf()).toBe(5000);

    comp.confirmerSouscription();
    fixture.detectChanges();

    expect(comp.abonnement()?.planCode).toBe('PRO');
    expect(comp.abonnement()?.statut).toBe('EN_ATTENTE_PAIEMENT');
    expect(comp.factures().length).toBeGreaterThanOrEqual(1);
  });

  it('charge la vue globale Super-Admin, filtre les tontines et valide une facture SaaS', () => {
    const fixture = TestBed.createComponent(SuperAdminComponent);
    fixture.detectChanges();
    const comp = fixture.componentInstance;

    const vue = comp.vue();
    expect(vue).not.toBeNull();
    expect(vue!.totalTontines).toBeGreaterThanOrEqual(3);
    expect(vue!.auditIntegre).toBe(true);

    // Filtre par forfait
    comp.choisirFiltreForfait('FEDERATION');
    expect(comp.tontinesFiltrees().every((t) => t.abonnement.planCode === 'FEDERATION')).toBe(true);
    comp.choisirFiltreForfait('TOUS');

    // Validation d'une facture en attente
    const enAttente = comp.facturesEnAttente();
    expect(enAttente.length).toBeGreaterThanOrEqual(1);
    comp.traiterFacture(enAttente[0], true);
    fixture.detectChanges();

    expect(comp.messageSucces()).toContain('validée');
  });

  it('calcule les droits et quotas effectifs selon le forfait et retombe en GRATUIT apres expiration (F-35b)', () => {
    const saasService = TestBed.inject(SaasService);

    // Forfait GRATUIT -> 15 membres max, fonctionnalités Pro verrouillées
    const droitsGratuit = saasService.calculerDroitsDepuisAbonnement({
      id: null,
      groupeId: 'grp-1',
      groupeNom: 'Tontine Test',
      planCode: 'GRATUIT',
      planLibelle: 'Découverte',
      cycle: 'MENSUEL',
      statut: 'ACTIF',
      prixXaf: 0,
      limiteMembres: 15,
      autoRenouvellement: false,
    });
    expect(droitsGratuit.planEffectif).toBe('GRATUIT');
    expect(droitsGratuit.limiteMembres).toBe(15);
    expect(droitsGratuit.accesNjangiV2).toBe(false);
    expect(droitsGratuit.accesImportExcel).toBe(false);
    expect(droitsGratuit.accesVitrine).toBe(false);
    expect(droitsGratuit.accesSondages).toBe(false);

    // Forfait PRO actif -> 60 membres, toutes les fonctionnalités Pro débloquées
    const droitsPro = saasService.calculerDroitsDepuisAbonnement({
      id: 'abo-2',
      groupeId: 'grp-1',
      groupeNom: 'Tontine Test',
      planCode: 'PRO',
      planLibelle: 'Association Pro',
      cycle: 'ANNUEL',
      statut: 'ACTIF',
      prixXaf: 48000,
      limiteMembres: 60,
      dateFin: new Date(Date.now() + 30 * 86400000).toISOString(),
      autoRenouvellement: true,
    });
    expect(droitsPro.planEffectif).toBe('PRO');
    expect(droitsPro.limiteMembres).toBe(60);
    expect(droitsPro.accesNjangiV2).toBe(true);
    expect(droitsPro.accesImportExcel).toBe(true);
    expect(droitsPro.estExpire).toBe(false);

    // Forfait PRO expiré -> retombe automatiquement sur les limites GRATUIT (15 membres, Pro bloqué)
    const droitsExpire = saasService.calculerDroitsDepuisAbonnement({
      id: 'abo-3',
      groupeId: 'grp-1',
      groupeNom: 'Tontine Test',
      planCode: 'PRO',
      planLibelle: 'Association Pro',
      cycle: 'MENSUEL',
      statut: 'ESSAI',
      prixXaf: 5000,
      limiteMembres: 60,
      dateFin: new Date(Date.now() - 86400000).toISOString(),
      autoRenouvellement: false,
    });
    expect(droitsExpire.planEffectif).toBe('GRATUIT');
    expect(droitsExpire.estExpire).toBe(true);
    expect(droitsExpire.limiteMembres).toBe(15);
    expect(droitsExpire.accesNjangiV2).toBe(false);
  });
});
