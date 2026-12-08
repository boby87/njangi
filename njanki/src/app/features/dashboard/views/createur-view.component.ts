import { Component, PLATFORM_ID, inject, signal, computed, effect, ChangeDetectionStrategy } from '@angular/core';
import { CommonModule, isPlatformBrowser } from '@angular/common';
import { RouterLink } from '@angular/router';
import { TontineStateService } from '@core/services/tontine-state.service';
import { I18nService } from '@core/services/i18n.service';

@Component({
  selector: 'app-createur-view',
  standalone: true,
  imports: [CommonModule, RouterLink],
  templateUrl: './createur-view.component.html',
  styleUrl: './createur-view.component.scss',
  changeDetection: ChangeDetectionStrategy.OnPush,
})
export class CreateurViewComponent {
  readonly tontineService = inject(TontineStateService);
  readonly i18n = inject(I18nService);
  private readonly platformId = inject(PLATFORM_ID);

  readonly groupe = this.tontineService.groupeActif;
  readonly session = this.tontineService.sessionActive;
  readonly membres = this.tontineService.membresGroupeActif;
  readonly premierBureauElu = computed(() => this.groupe().premierBureauElu);
  readonly peutElireBureau = computed(() => this.membres().length >= 3);

  // Checklist d'onboarding pilote en 4 étapes (pilotée par Signals)
  readonly etapeBlasonFait = computed<boolean>(() => Boolean(this.groupe().logoUrl));
  readonly etapeMembresFait = computed<boolean>(() => this.membres().length >= 3);
  readonly etapeBureauFait = computed<boolean>(() => Boolean(this.groupe().premierBureauElu));
  readonly etapeSessionFait = computed<boolean>(() => Boolean(this.session()));

  readonly progressionOnboarding = computed<{ completes: number; total: number; pourcentage: number }>(() => {
    const checks = [
      this.etapeBlasonFait(),
      this.etapeMembresFait(),
      this.etapeBureauFait(),
      this.etapeSessionFait(),
    ];
    const completes = checks.filter(Boolean).length;
    return {
      completes,
      total: checks.length,
      pourcentage: Math.round((completes / checks.length) * 100),
    };
  });

  // Formulaire d'élection du premier bureau (Signal Forms purs — zéro ID mocké)
  readonly presidentId = signal<string>('');
  readonly tresorierId = signal<string>('');
  readonly secretaireId = signal<string>('');
  readonly feedbackMessage = signal<string>('');
  readonly errorMessage = signal<string>('');

  constructor() {
    effect(() => {
      const list = this.membres();
      if (list.length >= 3) {
        if (!list.some((m) => m.id === this.presidentId())) {
          this.presidentId.set(list[0].id);
        }
        if (!list.some((m) => m.id === this.tresorierId())) {
          this.tresorierId.set(list[1].id);
        }
        if (!list.some((m) => m.id === this.secretaireId())) {
          this.secretaireId.set(list[2].id);
        }
      }
    });
  }

  onPresidentChange(event: Event): void {
    this.presidentId.set((event.target as HTMLSelectElement | null)?.value ?? '');
  }

  onTresorierChange(event: Event): void {
    this.tresorierId.set((event.target as HTMLSelectElement | null)?.value ?? '');
  }

  onSecretaireChange(event: Event): void {
    this.secretaireId.set((event.target as HTMLSelectElement | null)?.value ?? '');
  }

  copierCodeInvitation(): void {
    const code = this.groupe().codeInvitation || this.groupe().id;
    const lien = isPlatformBrowser(this.platformId)
      ? `${window.location.origin}/rejoindre/${code}`
      : `/rejoindre/${code}`;
    const texte = `Rejoignez notre tontine "${this.groupe().nom}" sur Njangi : ${lien} (code : ${code})`;
    if (isPlatformBrowser(this.platformId) && navigator.clipboard) {
      navigator.clipboard.writeText(lien);
    }
    this.errorMessage.set('');
    this.feedbackMessage.set(
      this.i18n.isEn()
        ? `Invite link copied! Share it on WhatsApp: ${lien} (code: ${code})`
        : `Lien d'invitation copié ! ${texte}`
    );
  }

  elirePremierBureau(): void {
    this.errorMessage.set('');
    this.feedbackMessage.set('');

    if (!this.peutElireBureau()) {
      this.errorMessage.set(
        this.i18n.isEn()
          ? 'At least 3 members are required in the group to elect the first executive board.'
          : 'Il faut au moins 3 membres dans la tontine pour élire un bureau exécutif.'
      );
      return;
    }

    const p = this.presidentId();
    const t = this.tresorierId();
    const s = this.secretaireId();

    if (!p || !t || !s || p === t || p === s || t === s) {
      this.errorMessage.set(
        this.i18n.isEn()
          ? 'President, Treasurer and Secretary must be three distinct members.'
          : 'Le Président, le Trésorier et le Secrétaire doivent être trois membres distincts.'
      );
      return;
    }

    this.tontineService.elireBureau(this.groupe().id, p, t, s);
    this.feedbackMessage.set(
      this.i18n.isEn()
        ? 'First executive board elected! Technical founder rights have been transferred to the President.'
        : 'Premier bureau exécutif élu avec succès ! Les droits techniques provisoires de Créateur ont été transférés au Président.'
    );
  }
}
