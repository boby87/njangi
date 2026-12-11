import {
  Component,
  ChangeDetectionStrategy,
  DestroyRef,
  computed,
  inject,
  signal,
} from '@angular/core';
import { CommonModule } from '@angular/common';
import { RouterLink } from '@angular/router';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
import {
  CodeForfait,
  CycleFacturation,
  FactureSaas,
  SaasService,
  StatutAbonnement,
  SuperAdminVueGlobale,
  TontineSuperAdminItem,
} from '@core/services/saas.service';
import { I18nService } from '@core/services/i18n.service';

@Component({
  selector: 'app-super-admin',
  standalone: true,
  imports: [CommonModule, RouterLink],
  templateUrl: './super-admin.component.html',
  styleUrl: './super-admin.component.scss',
  changeDetection: ChangeDetectionStrategy.OnPush,
})
export class SuperAdminComponent {
  readonly saasService = inject(SaasService);
  readonly i18n = inject(I18nService);
  private readonly destroyRef = inject(DestroyRef);

  readonly chargement = signal<boolean>(false);
  readonly vue = signal<SuperAdminVueGlobale | null>(null);
  readonly erreurAcces = signal<string>('');
  readonly onglet = signal<'TONTINES' | 'FACTURES' | 'SANTE'>('TONTINES');

  // Filtres Signal Form sur les tontines
  readonly filtresForfait: ReadonlyArray<'TOUS' | CodeForfait | 'SUSPENDU'> = [
    'TOUS',
    'GRATUIT',
    'PRO',
    'FEDERATION',
    'SUSPENDU',
  ];
  readonly recherche = signal<string>('');
  readonly filtreForfait = signal<'TOUS' | CodeForfait | 'SUSPENDU'>('TOUS');

  // Action en cours & feedback inline
  readonly actionEnCoursId = signal<string | null>(null);
  readonly messageSucces = signal<string>('');
  readonly messageErreur = signal<string>('');

  readonly tontinesFiltrees = computed<TontineSuperAdminItem[]>(() => {
    const list = this.vue()?.tontines || [];
    const q = this.recherche().trim().toLowerCase();
    const f = this.filtreForfait();

    return list.filter((t) => {
      const matchSearch =
        !q ||
        t.nom.toLowerCase().includes(q) ||
        (t.codeInvitation || '').toLowerCase().includes(q);
      if (!matchSearch) {
        return false;
      }
      if (f === 'TOUS') {
        return true;
      }
      if (f === 'SUSPENDU') {
        return t.abonnement.statut === 'SUSPENDU' || t.abonnement.statut === 'EXPIRE';
      }
      return t.abonnement.planCode === f;
    });
  });

  readonly facturesEnAttente = computed<FactureSaas[]>(() =>
    (this.vue()?.factures || []).filter((f) => f.statut === 'EN_ATTENTE')
  );

  constructor() {
    this.recharger();
  }

  recharger(): void {
    this.chargement.set(true);
    this.erreurAcces.set('');
    this.saasService
      .chargerVueGlobaleSuperAdmin()
      .pipe(takeUntilDestroyed(this.destroyRef))
      .subscribe((res) => {
        this.chargement.set(false);
        if (res.succes && res.vue) {
          this.vue.set(res.vue);
        } else {
          this.erreurAcces.set(
            res.message ||
              'Accès réservé aux Super-Administrateurs de la plateforme Njangi.'
          );
        }
      });
  }

  choisirOnglet(tab: 'TONTINES' | 'FACTURES' | 'SANTE'): void {
    this.onglet.set(tab);
  }

  onRechercheInput(event: Event): void {
    this.recherche.set((event.target as HTMLInputElement).value);
  }

  choisirFiltreForfait(filtre: 'TOUS' | CodeForfait | 'SUSPENDU'): void {
    this.filtreForfait.set(filtre);
  }

  appliquerForfaitRapide(
    tontine: TontineSuperAdminItem,
    planCode: CodeForfait,
    cycle: CycleFacturation,
    statut: StatutAbonnement,
    dureeJours: number
  ): void {
    if (this.actionEnCoursId()) {
      return;
    }
    this.actionEnCoursId.set(tontine.groupeId);
    this.messageSucces.set('');
    this.messageErreur.set('');

    this.saasService
      .modifierAbonnementParAdmin(tontine.groupeId, {
        planCode,
        cycle,
        statut,
        dureeJours,
        groupeNom: tontine.nom,
        notesAdmin: `Action Super-Admin (${planCode} / ${statut})`,
      })
      .pipe(takeUntilDestroyed(this.destroyRef))
      .subscribe((res) => {
        this.actionEnCoursId.set(null);
        if (res.succes) {
          this.messageSucces.set(res.message);
          this.recharger();
        } else {
          this.messageErreur.set(res.message);
        }
      });
  }

  traiterFacture(facture: FactureSaas, approuvee: boolean): void {
    if (this.actionEnCoursId()) {
      return;
    }
    this.actionEnCoursId.set(facture.id);
    this.messageSucces.set('');
    this.messageErreur.set('');

    this.saasService
      .validerFactureParAdmin(
        facture.id,
        approuvee,
        approuvee ? 'Paiement vérifié par Super-Admin' : 'Annulée par Super-Admin'
      )
      .pipe(takeUntilDestroyed(this.destroyRef))
      .subscribe((res) => {
        this.actionEnCoursId.set(null);
        if (res.succes) {
          this.messageSucces.set(res.message);
          this.recharger();
        } else {
          this.messageErreur.set(res.message);
        }
      });
  }
}
