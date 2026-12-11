import { TestBed } from '@angular/core/testing';
import { provideHttpClient } from '@angular/common/http';
import { provideRouter } from '@angular/router';
import { AuthService } from '@core/services/auth.service';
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
});
