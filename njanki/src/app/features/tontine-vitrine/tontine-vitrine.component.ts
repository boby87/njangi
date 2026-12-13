import {
  ChangeDetectionStrategy,
  Component,
  DestroyRef,
  PLATFORM_ID,
  computed,
  inject,
  signal,
} from '@angular/core';
import { CommonModule, isPlatformBrowser } from '@angular/common';
import { ActivatedRoute, Router, RouterLink } from '@angular/router';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
import { AuthService } from '@core/services/auth.service';
import { I18nService } from '@core/services/i18n.service';
import { SeoService } from '@core/services/seo.service';
import {
  ActiviteGroupeItem,
  CategorieActivite,
  MediaActiviteItem,
  VisibiliteActivite,
  VitrineGroupe,
  VitrineService,
} from '@core/services/vitrine.service';

const MAX_PHOTO_BYTES = 5 * 1024 * 1024;
const MAX_VIDEO_BYTES = 15 * 1024 * 1024;
const MAX_FILES_PER_POST = 6;

export type FiltreCategorieVitrine = 'TOUTES' | CategorieActivite;

@Component({
  selector: 'app-tontine-vitrine',
  standalone: true,
  imports: [CommonModule, RouterLink],
  templateUrl: './tontine-vitrine.component.html',
  styleUrl: './tontine-vitrine.component.scss',
  changeDetection: ChangeDetectionStrategy.OnPush,
})
export class TontineVitrineComponent {
  private readonly route = inject(ActivatedRoute);
  private readonly router = inject(Router);
  private readonly vitrineService = inject(VitrineService);
  private readonly seoService = inject(SeoService);
  readonly authService = inject(AuthService);
  readonly i18n = inject(I18nService);
  private readonly platformId = inject(PLATFORM_ID);
  private readonly destroyRef = inject(DestroyRef);

  readonly chargement = signal<boolean>(true);
  readonly erreurChargement = signal<string>('');
  readonly vitrine = signal<VitrineGroupe | null>(null);
  readonly filtreCategorie = signal<FiltreCategorieVitrine>('TOUTES');
  readonly lienCopie = signal<boolean>(false);

  // Visionneuse photo plein écran (lightbox)
  readonly photoAgrandie = signal<MediaActiviteItem | null>(null);

  // Formulaire Signal Form pur (Bureau uniquement : Président / Créateur / Secrétaire)
  readonly showFormPublication = signal<boolean>(false);
  readonly titre = signal<string>('');
  readonly description = signal<string>('');
  readonly categorie = signal<CategorieActivite>('SORTIE');
  readonly dateEvenement = signal<string>(new Date().toISOString().substring(0, 10));
  readonly lieu = signal<string>('');
  readonly visibilite = signal<VisibiliteActivite>('PUBLIC');
  readonly videoExterneUrl = signal<string>('');
  readonly fichiersSelectionnes = signal<File[]>([]);
  readonly erreurPublication = signal<string>('');
  readonly messageSucces = signal<string>('');
  readonly publicationEnCours = signal<boolean>(false);
  readonly suppressionId = signal<string | null>(null);

  readonly isFormValid = computed<boolean>(() => {
    const titreOk = this.titre().trim().length >= 3;
    const dateOk = this.dateEvenement().length >= 10;
    const videoRaw = this.videoExterneUrl().trim();
    const videoOk = !videoRaw || videoRaw.startsWith('https://') || videoRaw.startsWith('http://');
    return titreOk && dateOk && videoOk;
  });

  readonly activitesFiltrees = computed<ActiviteGroupeItem[]>(() => {
    const v = this.vitrine();
    if (!v) {
      return [];
    }
    const filtre = this.filtreCategorie();
    if (filtre === 'TOUTES') {
      return v.activites;
    }
    return v.activites.filter((a) => a.categorie === filtre);
  });

  readonly estConnecte = this.authService.estConnecte;

  constructor() {
    this.route.paramMap.pipe(takeUntilDestroyed(this.destroyRef)).subscribe((params) => {
      const slug = params.get('slug') || '';
      if (!slug) {
        this.chargement.set(false);
        this.erreurChargement.set('Lien de tontine invalide.');
        return;
      }
      this.chargerVitrine(slug);
    });
  }

  chargerVitrine(slug: string): void {
    this.chargement.set(true);
    this.erreurChargement.set('');
    this.vitrineService
      .obtenirVitrine(slug)
      .pipe(takeUntilDestroyed(this.destroyRef))
      .subscribe({
        next: (data) => {
          this.vitrine.set(data);
          this.chargement.set(false);
          this.seoService.mettreAJour({
            title: `${data.nom} — Tontine & Activités sur Njangi`,
            description:
              data.description ||
              `Découvrez la page vitrine officielle de ${data.nom} (${data.nombreMembresActifs} membres actifs) : événements, sorties, photos et vidéos sur Njangi.`,
            path: `/tontine/${data.slug || slug}`,
            image: data.logoUrl || undefined,
            robots: 'index, follow',
            jsonLd: {
              '@context': 'https://schema.org',
              '@type': 'Organization',
              name: data.nom,
              description: data.description || `Tontine communautaire gérée sur Njangi.`,
              url: `https://njangi.kopsdev.com/tontine/${data.slug || slug}`,
            },
          });
        },
        error: (err: Error) => {
          this.vitrine.set(null);
          this.chargement.set(false);
          this.erreurChargement.set(
            err.message ||
              (this.i18n.isEn()
                ? 'This tontine showcase page could not be found.'
                : 'Cette page vitrine de tontine est introuvable.')
          );
        },
      });
  }

  choisirFiltre(cat: FiltreCategorieVitrine): void {
    this.filtreCategorie.set(cat);
  }

  ouvrirEspaceMembre(): void {
    const v = this.vitrine();
    if (v?.groupeId) {
      this.authService.setGroupeActif(v.groupeId);
    }
    this.router.navigate(['/dashboard']);
  }

  copierLienVitrine(): void {
    if (!isPlatformBrowser(this.platformId) || !navigator.clipboard) {
      return;
    }
    navigator.clipboard.writeText(window.location.href);
    this.lienCopie.set(true);
    setTimeout(() => this.lienCopie.set(false), 2500);
  }

  // ---- Handlers Signal Form Publication ----

  onTitreInput(event: Event): void {
    this.titre.set((event.target as HTMLInputElement | null)?.value ?? '');
  }

  onDescriptionInput(event: Event): void {
    this.description.set((event.target as HTMLTextAreaElement | null)?.value ?? '');
  }

  onCategorieChange(event: Event): void {
    this.categorie.set(((event.target as HTMLSelectElement | null)?.value || 'SORTIE') as CategorieActivite);
  }

  onDateInput(event: Event): void {
    this.dateEvenement.set((event.target as HTMLInputElement | null)?.value ?? '');
  }

  onLieuInput(event: Event): void {
    this.lieu.set((event.target as HTMLInputElement | null)?.value ?? '');
  }

  onVisibiliteChange(val: VisibiliteActivite): void {
    this.visibilite.set(val);
  }

  onVideoExterneInput(event: Event): void {
    this.videoExterneUrl.set((event.target as HTMLInputElement | null)?.value ?? '');
  }

  onFichiersSelected(event: Event): void {
    const input = event.target as HTMLInputElement | null;
    const files = input?.files ? Array.from(input.files) : [];
    this.erreurPublication.set('');
    if (files.length === 0) {
      return;
    }

    const actuels = this.fichiersSelectionnes();
    const ajouts: File[] = [];
    for (const f of files) {
      if (actuels.length + ajouts.length >= MAX_FILES_PER_POST) {
        this.erreurPublication.set(
          this.i18n.isEn()
            ? `Maximum ${MAX_FILES_PER_POST} photos/videos per activity.`
            : `Maximum ${MAX_FILES_PER_POST} photos/vidéos par publication.`
        );
        break;
      }
      const isVideo = f.type.startsWith('video/') || /\.(mp4|webm|mov)$/i.test(f.name);
      const isPhoto = f.type.startsWith('image/') || /\.(jpe?g|png|webp)$/i.test(f.name);
      if (!isPhoto && !isVideo) {
        this.erreurPublication.set(
          this.i18n.isEn()
            ? `Unsupported file "${f.name}". Use JPEG/PNG/WebP or MP4/WebM.`
            : `Format non supporté pour « ${f.name} » (utilisez JPEG/PNG/WebP ou MP4/WebM).`
        );
        continue;
      }
      const limit = isVideo ? MAX_VIDEO_BYTES : MAX_PHOTO_BYTES;
      if (f.size > limit) {
        this.erreurPublication.set(
          isVideo
            ? `La vidéo « ${f.name} » dépasse 15 Mo (utilisez le champ lien YouTube pour les vidéos longues).`
            : `La photo « ${f.name} » dépasse 5 Mo.`
        );
        continue;
      }
      ajouts.push(f);
    }

    if (ajouts.length > 0) {
      this.fichiersSelectionnes.set([...actuels, ...ajouts]);
    }
    if (input) {
      input.value = '';
    }
  }

  retirerFichier(index: number): void {
    this.fichiersSelectionnes.update((list) => list.filter((_, i) => i !== index));
  }

  publierActivite(event: Event): void {
    event.preventDefault();
    const v = this.vitrine();
    if (!v || !v.peutPublier || !this.isFormValid() || this.publicationEnCours()) {
      return;
    }

    const user = this.authService.utilisateur();
    const auteur = `${user.prenom} ${user.nom}`.trim() || 'Bureau exécutif';
    this.publicationEnCours.set(true);
    this.erreurPublication.set('');
    this.messageSucces.set('');

    this.vitrineService
      .publierActiviteAvecMedias(
        v.groupeId,
        {
          titre: this.titre().trim(),
          description: this.description().trim() || null,
          categorie: this.categorie(),
          dateEvenement: this.dateEvenement(),
          lieu: this.lieu().trim() || null,
          visibilite: this.visibilite(),
          videoExterneUrl: this.videoExterneUrl().trim() || null,
          auteurNom: auteur,
        },
        this.fichiersSelectionnes()
      )
      .pipe(takeUntilDestroyed(this.destroyRef))
      .subscribe({
        next: (created) => {
          this.publicationEnCours.set(false);
          this.vitrine.update((curr) =>
            curr ? { ...curr, activites: [created, ...curr.activites] } : curr
          );
          this.titre.set('');
          this.description.set('');
          this.lieu.set('');
          this.videoExterneUrl.set('');
          this.fichiersSelectionnes.set([]);
          this.showFormPublication.set(false);
          this.messageSucces.set(
            this.i18n.isEn()
              ? 'Activity published on the group showcase!'
              : 'Activité et médias publiés sur la page de la tontine !'
          );
        },
        error: (err: Error) => {
          this.publicationEnCours.set(false);
          this.erreurPublication.set(err.message);
        },
      });
  }

  supprimerActivite(activiteId: string): void {
    const v = this.vitrine();
    if (!v || !v.peutPublier || this.suppressionId() !== null) {
      return;
    }
    this.suppressionId.set(activiteId);
    this.erreurPublication.set('');
    this.vitrineService
      .supprimerActivite(activiteId)
      .pipe(takeUntilDestroyed(this.destroyRef))
      .subscribe({
        next: () => {
          this.suppressionId.set(null);
          this.vitrine.update((curr) =>
            curr
              ? { ...curr, activites: curr.activites.filter((a) => a.id !== activiteId) }
              : curr
          );
          this.messageSucces.set(
            this.i18n.isEn() ? 'Activity removed.' : 'Activité supprimée.'
          );
        },
        error: (err: Error) => {
          this.suppressionId.set(null);
          this.erreurPublication.set(err.message);
        },
      });
  }

  ouvrirPhoto(media: MediaActiviteItem): void {
    this.photoAgrandie.set(media);
  }

  fermerPhoto(): void {
    this.photoAgrandie.set(null);
  }

  photosDe(activite: ActiviteGroupeItem): MediaActiviteItem[] {
    return (activite.medias ?? []).filter((m) => m.typeMedia === 'PHOTO');
  }

  videosDe(activite: ActiviteGroupeItem): MediaActiviteItem[] {
    return (activite.medias ?? []).filter((m) => m.typeMedia === 'VIDEO');
  }

  libelleCategorie(cat: CategorieActivite): string {
    const en = this.i18n.isEn();
    switch (cat) {
      case 'SORTIE':
        return en ? '🎉 Outing / Retreat' : '🎉 Sortie / Détente';
      case 'SEANCE':
        return en ? '🏛️ Meeting / Assembly' : '🏛️ Séance / Réunion';
      case 'SOLIDARITE':
        return en ? '🤝 Solidarity / Social' : '🤝 Solidarité / Entraide';
      case 'CEREMONIE':
        return en ? '🎊 Ceremony / Celebration' : '🎊 Cérémonie / Fête';
      default:
        return en ? '📢 Announcement' : '📢 Annonce / Vie du groupe';
    }
  }
}
