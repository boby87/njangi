import {
  Component,
  DestroyRef,
  PLATFORM_ID,
  computed,
  inject,
  signal,
  ChangeDetectionStrategy,
} from '@angular/core';
import { CommonModule, isPlatformBrowser } from '@angular/common';
import { RouterLink } from '@angular/router';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
import { AuthService } from '@core/services/auth.service';
import { I18nService } from '@core/services/i18n.service';
import { MembreGroupeItem, TontineStateService } from '@core/services/tontine-state.service';
import { RoleMembre } from '@shared/models/membre.model';
import { RoleBadgeComponent } from '@shared/ui/role-badge/role-badge.component';

type FiltreRole = 'TOUS' | 'BUREAU' | 'MEMBRES';

const ROLES_BUREAU: ReadonlyArray<RoleMembre> = ['PRESIDENT', 'TRESORIER', 'SECRETAIRE', 'CREATEUR'];
const ROLES_ASSIGNABLES: ReadonlyArray<RoleMembre> = ['MEMBRE', 'TRESORIER', 'SECRETAIRE', 'AUDITEUR', 'PRESIDENT'];

@Component({
  selector: 'app-membre-list',
  standalone: true,
  imports: [CommonModule, RouterLink, RoleBadgeComponent],
  templateUrl: './membre-list.component.html',
  styleUrl: './membre-list.component.scss',
  changeDetection: ChangeDetectionStrategy.OnPush,
})
export class MembreListComponent {
  private readonly tontineService = inject(TontineStateService);
  private readonly authService = inject(AuthService);
  readonly i18n = inject(I18nService);
  private readonly platformId = inject(PLATFORM_ID);
  private readonly destroyRef = inject(DestroyRef);

  readonly hasGroupes = this.tontineService.hasGroupes;
  readonly groupe = this.tontineService.groupeActif;
  readonly roleActif = this.tontineService.roleActif;
  readonly membres = this.tontineService.membresGroupeActif;
  readonly utilisateurCourant = this.authService.utilisateur;

  readonly rolesAssignables = ROLES_ASSIGNABLES;

  // Filtres réactifs (Signal Forms purs)
  readonly recherche = signal<string>('');
  readonly filtreRole = signal<FiltreRole>('TOUS');
  readonly codeCopie = signal<boolean>(false);
  readonly lienCopie = signal<boolean>(false);

  // Gestion des actions Président / Créateur
  readonly membreEditionId = signal<string | null>(null);
  readonly roleSelectionne = signal<RoleMembre>('MEMBRE');
  readonly membreConfirmationRetraitId = signal<string | null>(null);
  readonly actionEnCoursId = signal<string | null>(null);
  readonly messageSucces = signal<string>('');
  readonly messageErreur = signal<string>('');

  readonly peutGererMembres = computed<boolean>(() => {
    const r = this.roleActif();
    return r === 'PRESIDENT' || r === 'CREATEUR';
  });

  readonly nbBureau = computed<number>(
    () => this.membres().filter((m) => ROLES_BUREAU.includes(m.role)).length
  );

  readonly nbMembresSimples = computed<number>(
    () => this.membres().filter((m) => !ROLES_BUREAU.includes(m.role)).length
  );

  readonly membresFiltres = computed<MembreGroupeItem[]>(() => {
    const q = this.recherche().trim().toLowerCase();
    const filtre = this.filtreRole();

    return this.membres().filter((m) => {
      if (filtre === 'BUREAU' && !ROLES_BUREAU.includes(m.role)) {
        return false;
      }
      if (filtre === 'MEMBRES' && ROLES_BUREAU.includes(m.role)) {
        return false;
      }
      if (!q) {
        return true;
      }
      const haystack = `${m.prenom} ${m.nom} ${m.email} ${m.telephone} ${m.ville} ${m.role}`.toLowerCase();
      return haystack.includes(q);
    });
  });

  onRechercheInput(event: Event): void {
    const value = (event.target as HTMLInputElement | null)?.value ?? '';
    this.recherche.set(value);
  }

  setFiltreRole(filtre: FiltreRole): void {
    this.filtreRole.set(filtre);
  }

  estMoiMeme(membreId: string): boolean {
    return this.utilisateurCourant().id === membreId;
  }

  ouvrirEditionRole(membre: MembreGroupeItem): void {
    this.membreConfirmationRetraitId.set(null);
    this.membreEditionId.set(membre.id);
    this.roleSelectionne.set(membre.role);
    this.messageErreur.set('');
    this.messageSucces.set('');
  }

  annulerEditionRole(): void {
    this.membreEditionId.set(null);
  }

  onRoleSelectChange(event: Event): void {
    const value = (event.target as HTMLSelectElement | null)?.value as RoleMembre | undefined;
    if (value) {
      this.roleSelectionne.set(value);
    }
  }

  enregistrerRole(membreId: string): void {
    const groupeId = this.groupe().id;
    if (!groupeId) {
      return;
    }

    this.actionEnCoursId.set(membreId);
    this.messageErreur.set('');
    this.messageSucces.set('');

    this.tontineService
      .modifierRoleMembre(groupeId, membreId, this.roleSelectionne())
      .pipe(takeUntilDestroyed(this.destroyRef))
      .subscribe((res) => {
        this.actionEnCoursId.set(null);
        if (res.succes) {
          this.membreEditionId.set(null);
          this.messageSucces.set(res.message);
        } else {
          this.messageErreur.set(res.message);
        }
      });
  }

  demanderRetrait(membreId: string): void {
    this.membreEditionId.set(null);
    this.membreConfirmationRetraitId.set(membreId);
    this.messageErreur.set('');
    this.messageSucces.set('');
  }

  annulerRetrait(): void {
    this.membreConfirmationRetraitId.set(null);
  }

  confirmerRetrait(membreId: string): void {
    const groupeId = this.groupe().id;
    if (!groupeId) {
      return;
    }

    this.actionEnCoursId.set(membreId);
    this.messageErreur.set('');
    this.messageSucces.set('');

    this.tontineService
      .retirerMembreDuGroupe(groupeId, membreId)
      .pipe(takeUntilDestroyed(this.destroyRef))
      .subscribe((res) => {
        this.actionEnCoursId.set(null);
        this.membreConfirmationRetraitId.set(null);
        if (res.succes) {
          this.messageSucces.set(res.message);
        } else {
          this.messageErreur.set(res.message);
        }
      });
  }

  copierCodeInvitation(): void {
    const code = this.groupe().codeInvitation;
    if (!code || !isPlatformBrowser(this.platformId) || !navigator.clipboard) {
      return;
    }
    navigator.clipboard.writeText(code);
    this.codeCopie.set(true);
    setTimeout(() => this.codeCopie.set(false), 2500);
  }

  copierLienInvitation(): void {
    const code = this.groupe().codeInvitation;
    if (!code || !isPlatformBrowser(this.platformId) || !navigator.clipboard) {
      return;
    }
    const lien = `${window.location.origin}/rejoindre/${code}`;
    navigator.clipboard.writeText(lien);
    this.lienCopie.set(true);
    setTimeout(() => this.lienCopie.set(false), 2500);
  }

  initiales(m: MembreGroupeItem): string {
    const p = (m.prenom || '').trim().charAt(0);
    const n = (m.nom || '').trim().charAt(0);
    return (p + n).toUpperCase() || 'NJ';
  }
}
