import {
  ChangeDetectionStrategy,
  Component,
  DestroyRef,
  computed,
  effect,
  inject,
  input,
  signal,
  untracked,
} from '@angular/core';
import { CommonModule } from '@angular/common';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
import { AuthService } from '@core/services/auth.service';
import { DocumentPdfService } from '@core/services/document-pdf.service';
import { I18nService } from '@core/services/i18n.service';
import {
  AideSecoursItem,
  BilanCaisseSecours,
  NjangiV2Service,
  TYPES_EVENEMENT_SECOURS,
  TypeEvenementSecours,
} from '@core/services/njangi-v2.service';

export interface MembreSecoursOption {
  id: string;
  nomComplet: string;
}

@Component({
  selector: 'app-secours-tab',
  standalone: true,
  imports: [CommonModule],
  templateUrl: './secours-tab.component.html',
  styleUrl: './secours-tab.component.scss',
  changeDetection: ChangeDetectionStrategy.OnPush,
})
export class SecoursTabComponent {
  private readonly njangiV2Service = inject(NjangiV2Service);
  private readonly documentPdfService = inject(DocumentPdfService);
  private readonly authService = inject(AuthService);
  readonly i18n = inject(I18nService);
  private readonly destroyRef = inject(DestroyRef);

  readonly groupeId = input.required<string>();
  readonly sessionId = input<string | undefined>(undefined);
  readonly membres = input<MembreSecoursOption[]>([]);
  readonly peutGererBureau = input<boolean>(false);

  readonly typesEvenement = TYPES_EVENEMENT_SECOURS;

  readonly chargement = signal<boolean>(false);
  readonly bilan = signal<BilanCaisseSecours | null>(null);
  readonly actionEnCours = signal<boolean>(false);
  readonly messageSucces = signal<string>('');
  readonly messageErreur = signal<string>('');

  // Signal Form : Déclarer un événement & Demander une aide secours
  readonly afficherFormDemande = signal<boolean>(false);
  readonly beneficiaireId = signal<string>('');
  readonly typeEvenement = signal<TypeEvenementSecours>('DECES_PROCHE');
  readonly montantDemandeStr = signal<string>('50000');
  readonly dateEvenement = signal<string>(new Date().toISOString().substring(0, 10));
  readonly description = signal<string>('');
  readonly justificatifUrl = signal<string>('');
  readonly justificatifNom = signal<string>('');
  readonly uploadEnCours = signal<boolean>(false);

  readonly montantDemandeNum = computed<number>(() => {
    const n = Number(this.montantDemandeStr());
    return Number.isFinite(n) && n >= 1000 ? Math.round(n) : 0;
  });

  readonly formDemandeValide = computed<boolean>(
    () => Boolean(this.beneficiaireId()) && this.montantDemandeNum() >= 1000
  );

  // Panneau inline Décision Bureau (Approuver / Rejeter)
  readonly aideDecisionId = signal<string | null>(null);
  readonly decisionApprouvee = signal<boolean>(true);
  readonly decisionMontantStr = signal<string>('');
  readonly decisionMotif = signal<string>('');

  // Panneau inline Décaissement Trésorier
  readonly aideVersementId = signal<string | null>(null);
  readonly versementMode = signal<'CASH' | 'MTN_MOMO' | 'ORANGE_MONEY' | 'CARTE_BANCAIRE'>('CASH');
  readonly versementMontantStr = signal<string>('');
  readonly versementReference = signal<string>('');
  readonly versementCommentaire = signal<string>('');

  readonly pdfEnCoursId = signal<string | null>(null);

  readonly aides = computed<AideSecoursItem[]>(() => this.bilan()?.aides ?? []);

  constructor() {
    effect(() => {
      const gid = this.groupeId();
      untracked(() => {
        if (gid) {
          this.recharger(gid);
        }
      });
    });

    effect(() => {
      const list = this.membres();
      const courant = this.authService.utilisateur().id;
      untracked(() => {
        if (!this.beneficiaireId() && list.length > 0) {
          const moi = list.find((m) => m.id === courant);
          this.beneficiaireId.set(moi ? moi.id : list[0].id);
        }
      });
    });
  }

  recharger(groupeId: string): void {
    this.chargement.set(true);
    this.njangiV2Service
      .chargerBilanSecours(groupeId)
      .pipe(takeUntilDestroyed(this.destroyRef))
      .subscribe({
        next: (data) => {
          this.chargement.set(false);
          this.bilan.set(data);
        },
        error: (err: Error) => {
          this.chargement.set(false);
          this.messageErreur.set(err.message || 'Impossible de charger la Caisse Secours.');
        },
      });
  }

  basculerFormDemande(): void {
    this.afficherFormDemande.update((v) => !v);
    this.messageSucces.set('');
    this.messageErreur.set('');
  }

  onBeneficiaireChange(event: Event): void {
    this.beneficiaireId.set((event.target as HTMLSelectElement).value);
  }

  onTypeEvenementChange(event: Event): void {
    this.typeEvenement.set((event.target as HTMLSelectElement).value as TypeEvenementSecours);
  }

  onMontantDemandeInput(event: Event): void {
    this.montantDemandeStr.set((event.target as HTMLInputElement).value);
  }

  onDateEvenementInput(event: Event): void {
    this.dateEvenement.set((event.target as HTMLInputElement).value);
  }

  onDescriptionInput(event: Event): void {
    this.description.set((event.target as HTMLTextAreaElement).value);
  }

  onJustificatifSelected(event: Event): void {
    const inputEl = event.target as HTMLInputElement;
    const fichier = inputEl.files?.[0];
    if (!fichier) {
      return;
    }
    if (fichier.size > 5 * 1024 * 1024) {
      this.messageErreur.set('Le justificatif ne doit pas dépasser 5 Mo.');
      return;
    }
    this.uploadEnCours.set(true);
    this.messageErreur.set('');
    this.njangiV2Service
      .televerserJustificatifSecours(fichier)
      .pipe(takeUntilDestroyed(this.destroyRef))
      .subscribe({
        next: (res) => {
          this.uploadEnCours.set(false);
          this.justificatifUrl.set(res.url);
          this.justificatifNom.set(fichier.name);
        },
        error: (err: Error) => {
          this.uploadEnCours.set(false);
          this.messageErreur.set(err.message || 'Échec de l’envoi du justificatif.');
        },
      });
    inputEl.value = '';
  }

  soumettreDemande(): void {
    const gid = this.groupeId();
    if (!gid || !this.formDemandeValide() || this.actionEnCours()) {
      return;
    }
    const benef = this.membres().find((m) => m.id === this.beneficiaireId());
    const user = this.authService.utilisateur();
    const benefNom = benef?.nomComplet || `${user.prenom} ${user.nom}`.trim() || 'Membre';

    this.actionEnCours.set(true);
    this.messageSucces.set('');
    this.messageErreur.set('');

    this.njangiV2Service
      .demanderAideSecours({
        groupeId: gid,
        sessionId: this.sessionId() || null,
        beneficiaireId: this.beneficiaireId(),
        beneficiaireNom: benefNom,
        typeEvenement: this.typeEvenement(),
        description: this.description().trim() || null,
        montantDemandeXaf: this.montantDemandeNum(),
        dateEvenement: this.dateEvenement() || null,
        justificatifUrl: this.justificatifUrl() || null,
      })
      .pipe(takeUntilDestroyed(this.destroyRef))
      .subscribe({
        next: () => {
          this.actionEnCours.set(false);
          this.afficherFormDemande.set(false);
          this.description.set('');
          this.justificatifUrl.set('');
          this.justificatifNom.set('');
          this.messageSucces.set('Demande d’aide secours enregistrée et transmise au bureau.');
          this.recharger(gid);
        },
        error: (err: Error) => {
          this.actionEnCours.set(false);
          this.messageErreur.set(err.message || 'Impossible de soumettre la demande d’aide.');
        },
      });
  }

  ouvrirDecision(aide: AideSecoursItem, approuvee: boolean): void {
    this.aideVersementId.set(null);
    this.aideDecisionId.set(aide.id);
    this.decisionApprouvee.set(approuvee);
    this.decisionMontantStr.set(String(aide.montantDemandeXaf));
    this.decisionMotif.set('');
  }

  annulerDecision(): void {
    this.aideDecisionId.set(null);
  }

  onDecisionMontantInput(event: Event): void {
    this.decisionMontantStr.set((event.target as HTMLInputElement).value);
  }

  onDecisionMotifInput(event: Event): void {
    this.decisionMotif.set((event.target as HTMLInputElement).value);
  }

  confirmerDecision(aide: AideSecoursItem): void {
    if (this.actionEnCours()) {
      return;
    }
    const approuvee = this.decisionApprouvee();
    const montant = Number(this.decisionMontantStr());

    this.actionEnCours.set(true);
    this.messageSucces.set('');
    this.messageErreur.set('');

    this.njangiV2Service
      .deciderAideSecours(aide.id, {
        approuvee,
        montantAccordeXaf: approuvee && Number.isFinite(montant) && montant >= 1000 ? Math.round(montant) : null,
        motifDecision: this.decisionMotif().trim() || null,
      })
      .pipe(takeUntilDestroyed(this.destroyRef))
      .subscribe({
        next: () => {
          this.actionEnCours.set(false);
          this.aideDecisionId.set(null);
          this.messageSucces.set(
            approuvee ? 'Aide secours approuvée par le bureau.' : 'Demande d’aide rejetée.'
          );
          this.recharger(this.groupeId());
        },
        error: (err: Error) => {
          this.actionEnCours.set(false);
          this.messageErreur.set(err.message || 'Impossible de traiter cette décision.');
        },
      });
  }

  ouvrirVersement(aide: AideSecoursItem): void {
    this.aideDecisionId.set(null);
    this.aideVersementId.set(aide.id);
    this.versementMode.set('CASH');
    this.versementMontantStr.set(String(aide.montantAccordeXaf ?? aide.montantDemandeXaf));
    this.versementReference.set('');
    this.versementCommentaire.set('');
  }

  annulerVersement(): void {
    this.aideVersementId.set(null);
  }

  onVersementModeChange(event: Event): void {
    this.versementMode.set(
      (event.target as HTMLSelectElement).value as 'CASH' | 'MTN_MOMO' | 'ORANGE_MONEY' | 'CARTE_BANCAIRE'
    );
  }

  onVersementMontantInput(event: Event): void {
    this.versementMontantStr.set((event.target as HTMLInputElement).value);
  }

  onVersementReferenceInput(event: Event): void {
    this.versementReference.set((event.target as HTMLInputElement).value);
  }

  onVersementCommentaireInput(event: Event): void {
    this.versementCommentaire.set((event.target as HTMLInputElement).value);
  }

  confirmerVersement(aide: AideSecoursItem): void {
    if (this.actionEnCours()) {
      return;
    }
    const montant = Number(this.versementMontantStr());
    this.actionEnCours.set(true);
    this.messageSucces.set('');
    this.messageErreur.set('');

    this.njangiV2Service
      .verserAideSecours(aide.id, {
        modeVersement: this.versementMode(),
        referenceVersement: this.versementReference().trim() || null,
        montantVerseXaf: Number.isFinite(montant) && montant >= 1000 ? Math.round(montant) : null,
        commentaire: this.versementCommentaire().trim() || null,
      })
      .pipe(takeUntilDestroyed(this.destroyRef))
      .subscribe({
        next: () => {
          this.actionEnCours.set(false);
          this.aideVersementId.set(null);
          this.messageSucces.set('Décaissement de la Caisse Secours enregistré et audité (SHA-256).');
          this.recharger(this.groupeId());
        },
        error: (err: Error) => {
          this.actionEnCours.set(false);
          this.messageErreur.set(err.message || 'Impossible de décaisser cette aide.');
        },
      });
  }

  telechargerBonPdf(aide: AideSecoursItem): void {
    if (this.pdfEnCoursId()) {
      return;
    }
    if (this.authService.estModeDemo()) {
      window.print();
      return;
    }
    this.pdfEnCoursId.set(aide.id);
    this.documentPdfService
      .telechargerBonSecoursPdf(aide.id, aide.referenceVersement)
      .pipe(takeUntilDestroyed(this.destroyRef))
      .subscribe((res) => {
        this.pdfEnCoursId.set(null);
        if (res.succes) {
          this.messageSucces.set(res.message);
        } else {
          this.messageErreur.set(res.message);
        }
      });
  }
}
