import {
  Component,
  DestroyRef,
  PLATFORM_ID,
  signal,
  computed,
  inject,
  ChangeDetectionStrategy,
} from '@angular/core';
import { CommonModule, isPlatformBrowser } from '@angular/common';
import { Router } from '@angular/router';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
import { I18nService } from '@core/services/i18n.service';
import { TontineStateService } from '@core/services/tontine-state.service';
import { TypeSiege, FrequenceReunion } from '@shared/models/groupe.model';

const MAX_LOGO_BYTES = 2 * 1024 * 1024;
const MAX_PDF_BYTES = 5 * 1024 * 1024;

@Component({
  selector: 'app-groupe-create',
  standalone: true,
  imports: [CommonModule],
  templateUrl: './groupe-create.component.html',
  styleUrl: './groupe-create.component.scss',
  changeDetection: ChangeDetectionStrategy.OnPush,
})
export class GroupeCreateComponent {
  private readonly tontineService = inject(TontineStateService);
  private readonly router = inject(Router);
  private readonly platformId = inject(PLATFORM_ID);
  private readonly destroyRef = inject(DestroyRef);
  readonly i18n = inject(I18nService);

  // État du formulaire via Signals purs (Signal Forms)
  readonly nom = signal<string>('');
  readonly description = signal<string>('');
  readonly typeSiege = signal<TypeSiege>('ROTATIF');
  readonly adresseSiegeFixe = signal<string>('');
  readonly frequenceReunion = signal<FrequenceReunion>('MENSUELLE');
  readonly nombreMembresMax = signal<number>(12);
  readonly montantPotTourXaf = signal<number>(50000);
  readonly montantSecoursXaf = signal<number>(5000);
  readonly montantReserveXaf = signal<number>(2000);
  readonly approbationManuelle = signal<boolean>(false);

  // Logo / Blason, Statuts & Règlement intérieur (optionnels dès la création)
  readonly logoFichier = signal<File | null>(null);
  readonly logoPreviewUrl = signal<string>('');
  readonly statutsPdfFichier = signal<File | null>(null);
  readonly reglementPdfFichier = signal<File | null>(null);
  readonly statutsTexte = signal<string>('');
  readonly reglementInterieur = signal<string>('');
  readonly erreurFichier = signal<string>('');
  readonly submitting = signal<boolean>(false);
  readonly erreurCreation = signal<string>('');

  // Validation réactive avec computed()
  readonly isValid = computed(() => {
    const nomOk = this.nom().trim().length >= 3;
    const descOk = this.description().trim().length >= 5;
    const membresOk = this.nombreMembresMax() >= 3 && this.nombreMembresMax() <= 50;
    const potOk = this.montantPotTourXaf() >= 1000;
    const siegeOk =
      this.typeSiege() === 'ROTATIF' ||
      (this.typeSiege() === 'FIXE' && this.adresseSiegeFixe().trim().length >= 3);
    return nomOk && descOk && membresOk && potOk && siegeOk;
  });

  constructor() {
    this.destroyRef.onDestroy(() => {
      const preview = this.logoPreviewUrl();
      if (preview && preview.startsWith('blob:') && isPlatformBrowser(this.platformId)) {
        URL.revokeObjectURL(preview);
      }
    });
  }

  onNomInput(val: string): void {
    this.nom.set(val);
  }
  onDescriptionInput(val: string): void {
    this.description.set(val);
  }
  onTypeSiegeChange(val: string): void {
    this.typeSiege.set(val as TypeSiege);
  }
  onAdresseInput(val: string): void {
    this.adresseSiegeFixe.set(val);
  }
  onFrequenceChange(val: string): void {
    this.frequenceReunion.set(val as FrequenceReunion);
  }
  onNombreMembresInput(val: string): void {
    this.nombreMembresMax.set(parseInt(val, 10) || 0);
  }
  onMontantPotInput(val: string): void {
    this.montantPotTourXaf.set(parseInt(val, 10) || 0);
  }
  onMontantSecoursInput(val: string): void {
    this.montantSecoursXaf.set(parseInt(val, 10) || 0);
  }
  onMontantReserveInput(val: string): void {
    this.montantReserveXaf.set(parseInt(val, 10) || 0);
  }
  onApprobationManuelleChange(event: Event): void {
    this.approbationManuelle.set((event.target as HTMLInputElement | null)?.checked ?? false);
  }
  onStatutsTexteInput(event: Event): void {
    this.statutsTexte.set((event.target as HTMLTextAreaElement | null)?.value ?? '');
  }
  onReglementTexteInput(event: Event): void {
    this.reglementInterieur.set((event.target as HTMLTextAreaElement | null)?.value ?? '');
  }

  onLogoSelected(event: Event): void {
    const input = event.target as HTMLInputElement | null;
    const fichier = input?.files?.[0];
    this.erreurFichier.set('');
    if (!fichier) {
      return;
    }
    if (fichier.size > MAX_LOGO_BYTES) {
      this.erreurFichier.set(
        this.i18n.isEn()
          ? 'Logo image is too large (max 2 MB, JPEG/PNG/WebP).'
          : 'Le logo est trop volumineux (max 2 Mo, formats JPEG/PNG/WebP).'
      );
      if (input) input.value = '';
      return;
    }
    const previous = this.logoPreviewUrl();
    if (previous && previous.startsWith('blob:') && isPlatformBrowser(this.platformId)) {
      URL.revokeObjectURL(previous);
    }
    this.logoFichier.set(fichier);
    if (isPlatformBrowser(this.platformId)) {
      this.logoPreviewUrl.set(URL.createObjectURL(fichier));
    }
  }

  retirerLogo(): void {
    const previous = this.logoPreviewUrl();
    if (previous && previous.startsWith('blob:') && isPlatformBrowser(this.platformId)) {
      URL.revokeObjectURL(previous);
    }
    this.logoFichier.set(null);
    this.logoPreviewUrl.set('');
  }

  onDocumentPdfSelected(type: 'statuts' | 'reglement', event: Event): void {
    const input = event.target as HTMLInputElement | null;
    const fichier = input?.files?.[0];
    this.erreurFichier.set('');
    if (!fichier) {
      return;
    }
    const isPdf =
      fichier.type === 'application/pdf' || fichier.name.toLowerCase().endsWith('.pdf');
    if (!isPdf) {
      this.erreurFichier.set(
        this.i18n.isEn()
          ? 'Only PDF files (.pdf) are accepted for statutes and internal rules.'
          : 'Seuls les fichiers PDF (.pdf) sont acceptés pour les statuts et le règlement intérieur.'
      );
      if (input) input.value = '';
      return;
    }
    if (fichier.size > MAX_PDF_BYTES) {
      this.erreurFichier.set(
        this.i18n.isEn()
          ? 'PDF file exceeds the 5 MB limit.'
          : 'Le document PDF ne doit pas dépasser 5 Mo.'
      );
      if (input) input.value = '';
      return;
    }
    if (type === 'statuts') {
      this.statutsPdfFichier.set(fichier);
    } else {
      this.reglementPdfFichier.set(fichier);
    }
  }

  retirerDocumentPdf(type: 'statuts' | 'reglement'): void {
    if (type === 'statuts') {
      this.statutsPdfFichier.set(null);
    } else {
      this.reglementPdfFichier.set(null);
    }
  }

  onSubmit(): void {
    if (!this.isValid() || this.submitting()) return;

    this.submitting.set(true);
    this.erreurCreation.set('');

    this.tontineService
      .creerGroupe({
        nom: this.nom(),
        description: this.description(),
        typeSiege: this.typeSiege(),
        adresseSiegeFixe: this.typeSiege() === 'FIXE' ? this.adresseSiegeFixe() : undefined,
        frequenceReunion: this.frequenceReunion(),
        nombreMembresMax: this.nombreMembresMax(),
        montantPotTourXaf: this.montantPotTourXaf(),
        montantSecoursXaf: this.montantSecoursXaf(),
        montantReserveXaf: this.montantReserveXaf(),
        approbationManuelle: this.approbationManuelle(),
        logoFichier: this.logoFichier(),
        logoPreviewUrl: this.logoPreviewUrl() || undefined,
        statutsTexte: this.statutsTexte(),
        reglementInterieur: this.reglementInterieur(),
        statutsPdfFichier: this.statutsPdfFichier(),
        reglementPdfFichier: this.reglementPdfFichier(),
      })
      .pipe(takeUntilDestroyed(this.destroyRef))
      .subscribe((res) => {
        this.submitting.set(false);
        if (res.succes && res.groupeId) {
          this.router.navigate(['/groupes', res.groupeId]);
        } else {
          this.erreurCreation.set(
            res.message ||
              (this.i18n.isEn()
                ? 'Unable to create the group. Please retry.'
                : 'Impossible de créer la réunion. Veuillez réessayer.')
          );
        }
      });
  }

  onAnnuler(): void {
    this.router.navigate(['/groupes']);
  }
}
