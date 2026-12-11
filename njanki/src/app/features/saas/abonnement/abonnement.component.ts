import {
  Component,
  ChangeDetectionStrategy,
  DestroyRef,
  computed,
  effect,
  inject,
  signal,
  untracked,
} from '@angular/core';
import { CommonModule } from '@angular/common';
import { RouterLink } from '@angular/router';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
import {
  CodeForfait,
  CycleFacturation,
  EtatAbonnementGroupe,
  PLANS_SAAS_CATALOGUE,
  PlanSaas,
  SaasService,
} from '@core/services/saas.service';
import { I18nService } from '@core/services/i18n.service';
import { TontineStateService } from '@core/services/tontine-state.service';

@Component({
  selector: 'app-abonnement',
  standalone: true,
  imports: [CommonModule, RouterLink],
  templateUrl: './abonnement.component.html',
  styleUrl: './abonnement.component.scss',
  changeDetection: ChangeDetectionStrategy.OnPush,
})
export class AbonnementComponent {
  readonly saasService = inject(SaasService);
  readonly tontineService = inject(TontineStateService);
  readonly i18n = inject(I18nService);
  private readonly destroyRef = inject(DestroyRef);

  readonly hasGroupes = this.tontineService.hasGroupes;
  readonly groupe = this.tontineService.groupeActif;
  readonly membresCount = computed<number>(() => this.tontineService.membresGroupeActif().length);
  readonly roleActif = this.tontineService.roleActif;

  readonly peutGererAbonnement = computed<boolean>(() => {
    const r = this.roleActif();
    return r === 'PRESIDENT' || r === 'TRESORIER' || r === 'CREATEUR' || this.saasService.estSuperAdmin();
  });

  readonly chargement = signal<boolean>(false);
  readonly etat = signal<EtatAbonnementGroupe | null>(null);
  readonly cycleChoisi = signal<CycleFacturation>('ANNUEL');

  // Formulaire Signal Form de souscription
  readonly planSelectionne = signal<CodeForfait | null>(null);
  readonly modePaiement = signal<'MTN_MOMO' | 'ORANGE_MONEY' | 'CARTE_STRIPE' | 'CASH_ADMIN'>('MTN_MOMO');
  readonly referenceExterne = signal<string>('');
  readonly soumissionEnCours = signal<boolean>(false);
  readonly messageSucces = signal<string>('');
  readonly messageErreur = signal<string>('');

  readonly plans = computed<PlanSaas[]>(
    () => this.etat()?.plansDisponibles || PLANS_SAAS_CATALOGUE
  );

  readonly abonnement = computed(() => this.etat()?.abonnement || null);
  readonly factures = computed(() => this.etat()?.factures || []);

  readonly tauxQuotaMembresPct = computed<number>(() => {
    const limite = this.abonnement()?.limiteMembres || 15;
    if (limite <= 0) {
      return 0;
    }
    return Math.min(100, Math.round((this.membresCount() / limite) * 100));
  });

  readonly planEnCoursSouscription = computed<PlanSaas | null>(() => {
    const code = this.planSelectionne();
    if (!code) {
      return null;
    }
    return this.plans().find((p) => p.code === code) || null;
  });

  readonly montantSelectionneXaf = computed<number>(() => {
    const plan = this.planEnCoursSouscription();
    if (!plan) {
      return 0;
    }
    return this.cycleChoisi() === 'ANNUEL' ? plan.prixAnnuelXaf : plan.prixMensuelXaf;
  });

  constructor() {
    effect(() => {
      const g = this.groupe();
      untracked(() => {
        if (g.id) {
          this.charger(g.id, g.nom);
        }
      });
    });
  }

  charger(groupeId: string, groupeNom: string): void {
    this.chargement.set(true);
    this.saasService
      .chargerAbonnementGroupe(groupeId, groupeNom)
      .pipe(takeUntilDestroyed(this.destroyRef))
      .subscribe((res) => {
        this.chargement.set(false);
        this.etat.set(res);
      });
  }

  choisirCycle(cycle: CycleFacturation): void {
    this.cycleChoisi.set(cycle);
  }

  ouvrirSouscription(code: CodeForfait): void {
    this.planSelectionne.set(code);
    this.referenceExterne.set('');
    this.messageSucces.set('');
    this.messageErreur.set('');
  }

  fermerSouscription(): void {
    this.planSelectionne.set(null);
  }

  onModePaiementChange(event: Event): void {
    const val = (event.target as HTMLSelectElement).value as
      | 'MTN_MOMO'
      | 'ORANGE_MONEY'
      | 'CARTE_STRIPE'
      | 'CASH_ADMIN';
    this.modePaiement.set(val);
  }

  onReferenceInput(event: Event): void {
    this.referenceExterne.set((event.target as HTMLInputElement).value);
  }

  activerEssaiGratuit(code: CodeForfait): void {
    this.envoyerSouscription(code, true);
  }

  confirmerSouscription(): void {
    const code = this.planSelectionne();
    if (!code) {
      return;
    }
    this.envoyerSouscription(code, false);
  }

  private envoyerSouscription(planCode: CodeForfait, essaiGratuit: boolean): void {
    const g = this.groupe();
    if (!g.id || !this.peutGererAbonnement() || this.soumissionEnCours()) {
      return;
    }

    this.soumissionEnCours.set(true);
    this.messageSucces.set('');
    this.messageErreur.set('');

    this.saasService
      .souscrireForfait(g.id, {
        planCode,
        cycle: this.cycleChoisi(),
        modePaiement: this.modePaiement(),
        referenceExterne: this.referenceExterne().trim() || undefined,
        groupeNom: g.nom,
        essaiGratuit,
      })
      .pipe(takeUntilDestroyed(this.destroyRef))
      .subscribe((res) => {
        this.soumissionEnCours.set(false);
        if (res.succes) {
          if (res.etat) {
            this.etat.set(res.etat);
          }
          this.planSelectionne.set(null);
          this.messageSucces.set(res.message);
        } else {
          this.messageErreur.set(res.message);
        }
      });
  }
}
