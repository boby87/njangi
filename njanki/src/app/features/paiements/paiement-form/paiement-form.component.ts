import {
  Component,
  DestroyRef,
  signal,
  computed,
  inject,
  ChangeDetectionStrategy,
} from '@angular/core';
import { CommonModule } from '@angular/common';
import { HttpClient } from '@angular/common/http';
import { Router } from '@angular/router';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
import { TontineStateService } from '@core/services/tontine-state.service';
import { AuthService } from '@core/services/auth.service';
import { I18nService } from '@core/services/i18n.service';
import { ApiResponse } from '@shared/models/api-response.model';
import { ModePaiement } from '@shared/models/paiement.model';
import { TypeCotisation } from '@shared/models/cotisation.model';
import { ProofPreviewComponent } from '@shared/ui/proof-preview/proof-preview.component';
import { environment } from '../../../../environments/environment';

interface PreuveUploadResponse {
  nomFichier: string;
  url: string;
  contentType: string;
  tailleOctets: number;
}

const MAX_PREUVE_BYTES = 5 * 1024 * 1024;
const ALLOWED_MIME_TYPES = new Set(['image/jpeg', 'image/png', 'image/webp', 'application/pdf']);

@Component({
  selector: 'app-paiement-form',
  standalone: true,
  imports: [CommonModule, ProofPreviewComponent],
  templateUrl: './paiement-form.component.html',
  styleUrl: './paiement-form.component.scss',
  changeDetection: ChangeDetectionStrategy.OnPush,
})
export class PaiementFormComponent {
  private readonly tontineService = inject(TontineStateService);
  private readonly authService = inject(AuthService);
  readonly i18n = inject(I18nService);
  private readonly http = inject(HttpClient);
  private readonly router = inject(Router);
  private readonly destroyRef = inject(DestroyRef);

  readonly groupe = this.tontineService.groupeActif;
  readonly session = this.tontineService.sessionActive;
  readonly membres = this.tontineService.membresGroupeActif;
  readonly estModeDemo = this.authService.estModeDemo;

  // État du formulaire en Signal Forms purs (zéro FormGroup/ngModel)
  readonly membreId = signal<string>(this.authService.utilisateur().id);
  readonly typeCotisation = signal<TypeCotisation>('ROTATIVE_POT');
  readonly montantXaf = signal<number>(
    this.tontineService.sessionActive()?.montantPotParTourXaf ||
      this.tontineService.groupeActif().montantCotisationBaseXaf ||
      0
  );
  readonly modePaiement = signal<ModePaiement>('CASH');
  readonly referenceTransaction = signal<string>('');
  readonly preuveRecuUrl = signal<string>(
    this.authService.estModeDemo()
      ? 'https://images.unsplash.com/photo-1554224155-8d04cb21cd6c?fit=crop&w=600&h=400&q=80'
      : ''
  );
  readonly preuveNomFichier = signal<string>('');
  readonly preuveContentType = signal<string>('');
  readonly uploadEnCours = signal<boolean>(false);
  readonly uploadErreur = signal<string>('');
  readonly messageSucces = signal<string>('');
  readonly commentaire = signal<string>('Règlement séance ordinaire avec remise de reçu');
  readonly showProofModal = signal<boolean>(false);

  // Validation réactive avec computed()
  // RÈGLE OBLIGATOIRE GEMINI.md : pour le CASH, la preuve (reçu signé téléversé) est obligatoire !
  readonly isValid = computed(() => {
    const membreOk = this.membreId().trim().length > 0;
    const montantOk = this.montantXaf() > 0;
    const preuveOk =
      this.modePaiement() !== 'CASH' ||
      (this.preuveRecuUrl().trim().length > 0 && !this.uploadEnCours());
    return membreOk && montantOk && preuveOk;
  });

  readonly isPreuvePdf = computed(() => this.preuveContentType() === 'application/pdf');

  onMembreChange(event: Event): void {
    const val = (event.target as HTMLSelectElement | null)?.value ?? '';
    this.membreId.set(val);
  }

  onTypeCotisationChange(event: Event): void {
    const typ = ((event.target as HTMLSelectElement | null)?.value ?? 'ROTATIVE_POT') as TypeCotisation;
    this.typeCotisation.set(typ);
    if (typ === 'ROTATIVE_POT') {
      this.montantXaf.set(
        this.session()?.montantPotParTourXaf || this.groupe().montantCotisationBaseXaf || 0
      );
    } else if (typ === 'SECOURS_DECES') {
      this.montantXaf.set(this.session()?.montantSecoursXaf || 5000);
    } else {
      this.montantXaf.set(this.session()?.montantReserveXaf || 2000);
    }
  }

  onMontantInput(event: Event): void {
    const val = (event.target as HTMLInputElement | null)?.value ?? '0';
    this.montantXaf.set(parseInt(val, 10) || 0);
  }

  onModePaiementChange(mode: ModePaiement): void {
    this.modePaiement.set(mode);
    this.uploadErreur.set('');
    if (mode === 'MTN_MOMO') {
      this.referenceTransaction.set('MTN-' + Date.now().toString().substring(6));
    } else if (mode === 'ORANGE_MONEY') {
      this.referenceTransaction.set('OM-' + Date.now().toString().substring(6));
    }
  }

  onRefInput(event: Event): void {
    const val = (event.target as HTMLInputElement | null)?.value ?? '';
    this.referenceTransaction.set(val);
  }

  onCommentaireInput(event: Event): void {
    const val = (event.target as HTMLInputElement | null)?.value ?? '';
    this.commentaire.set(val);
  }

  onFileSelected(event: Event): void {
    const input = event.target as HTMLInputElement | null;
    const file = input?.files?.[0];
    if (!file) {
      return;
    }

    this.uploadErreur.set('');
    if (!ALLOWED_MIME_TYPES.has(file.type)) {
      this.uploadErreur.set('Format non supporté. Choisissez une image JPG, PNG, WEBP ou un fichier PDF.');
      return;
    }
    if (file.size > MAX_PREUVE_BYTES) {
      this.uploadErreur.set('Le fichier dépasse la taille maximale autorisée de 5 Mo.');
      return;
    }

    if (this.estModeDemo()) {
      const reader = new FileReader();
      reader.onload = () => {
        this.preuveRecuUrl.set(typeof reader.result === 'string' ? reader.result : '');
        this.preuveNomFichier.set(file.name);
        this.preuveContentType.set(file.type);
      };
      reader.readAsDataURL(file);
      return;
    }

    const formData = new FormData();
    formData.append('fichier', file);
    this.uploadEnCours.set(true);

    this.http
      .post<ApiResponse<PreuveUploadResponse>>(`${environment.apiUrl}/paiements/preuves/upload`, formData)
      .pipe(takeUntilDestroyed(this.destroyRef))
      .subscribe({
        next: (res) => {
          this.uploadEnCours.set(false);
          const data = res.data;
          if (!data?.url) {
            this.uploadErreur.set("Réponse invalide lors de l'enregistrement de la preuve.");
            return;
          }
          const gatewayOrigin = environment.apiUrl.replace(/\/api\/v1\/?$/, '');
          const absoluteUrl = data.url.startsWith('http') ? data.url : `${gatewayOrigin}${data.url}`;
          this.preuveRecuUrl.set(absoluteUrl);
          this.preuveNomFichier.set(file.name);
          this.preuveContentType.set(data.contentType || file.type);
        },
        error: (err: { error?: { detail?: string; message?: string }; message?: string }) => {
          this.uploadEnCours.set(false);
          this.uploadErreur.set(
            err?.error?.detail ||
              err?.error?.message ||
              "Impossible de téléverser la preuve sur le serveur. Réessayez."
          );
        },
      });
  }

  voirPreuve(): void {
    this.showProofModal.set(true);
  }

  fermerPreuve(): void {
    this.showProofModal.set(false);
  }

  onSubmit(): void {
    if (!this.isValid()) {
      return;
    }

    this.tontineService.enregistrerPaiement({
      groupeId: this.groupe().id,
      sessionId: this.session()?.id || 'ses-1',
      membreId: this.membreId(),
      typeCotisation: this.typeCotisation(),
      montantXaf: this.montantXaf(),
      modePaiement: this.modePaiement(),
      referenceTransaction: this.referenceTransaction() || undefined,
      preuveRecuBase64: this.preuveRecuUrl(),
      cleIdempotence: 'idemp-' + Date.now(),
      commentaire: this.commentaire(),
    });

    this.messageSucces.set(
      'Paiement enregistré avec succès ! Quittance et preuve certifiée inscrites au registre.'
    );
    setTimeout(() => this.router.navigate(['/dashboard']), 900);
  }

  onAnnuler(): void {
    this.router.navigate(['/dashboard']);
  }
}
