import { Injectable, PLATFORM_ID, inject, signal } from '@angular/core';
import { isPlatformBrowser } from '@angular/common';
import { Observable, catchError, forkJoin, map, of, switchMap, throwError } from 'rxjs';
import { ApiService } from './api.service';
import { AuthService } from './auth.service';
import { environment } from '../../../environments/environment';

export type CategorieActivite = 'SORTIE' | 'SEANCE' | 'SOLIDARITE' | 'CEREMONIE' | 'ANNONCE';
export type VisibiliteActivite = 'PUBLIC' | 'MEMBRES';
export type TypeMediaActivite = 'PHOTO' | 'VIDEO';

export interface MediaActiviteItem {
  id: string;
  activiteId: string;
  typeMedia: TypeMediaActivite;
  nomFichier: string;
  contentType: string;
  tailleOctets: number;
  url: string;
  legende?: string | null;
  createdAt: string;
}

export interface ActiviteGroupeItem {
  id: string;
  groupeId: string;
  titre: string;
  description?: string | null;
  categorie: CategorieActivite;
  dateEvenement: string;
  lieu?: string | null;
  visibilite: VisibiliteActivite;
  videoExterneUrl?: string | null;
  auteurNom: string;
  createdAt: string;
  medias: MediaActiviteItem[];
}

export interface VitrineGroupe {
  groupeId: string;
  slug: string;
  nom: string;
  description?: string | null;
  logoUrl?: string | null;
  typeSiege: string;
  frequenceReunion: string;
  codeInvitation: string;
  nombreMembresActifs: number;
  estMembre: boolean;
  peutPublier: boolean;
  activites: ActiviteGroupeItem[];
}

export interface CreerActivitePayload {
  titre: string;
  description?: string | null;
  categorie: CategorieActivite;
  dateEvenement: string;
  lieu?: string | null;
  visibilite: VisibiliteActivite;
  videoExterneUrl?: string | null;
  auteurNom?: string | null;
}

/**
 * Service Vitrine & Galerie d'Activités (Photos/Vidéos) par tontine (F-30).
 * 100% RxJS / Signals — zéro Promise.
 */
@Injectable({
  providedIn: 'root',
})
export class VitrineService {
  private readonly api = inject(ApiService);
  private readonly authService = inject(AuthService);
  private readonly platformId = inject(PLATFORM_ID);

  private readonly demoActivites = signal<ActiviteGroupeItem[]>([
    {
      id: 'act-demo-1',
      groupeId: 'grp-1',
      titre: 'Sortie communautaire — Plage de Kribi',
      description:
        'Journée détente annuelle des membres et familles après la clôture de la session précédente : barbecue, remise des prix et bilan fraternel.',
      categorie: 'SORTIE',
      dateEvenement: '2026-11-22',
      lieu: 'Chutes de la Lobé, Kribi',
      visibilite: 'PUBLIC',
      videoExterneUrl: null,
      auteurNom: 'Jean-Paul Mbarga',
      createdAt: '2026-11-23T10:00:00',
      medias: [
        {
          id: 'med-demo-1',
          activiteId: 'act-demo-1',
          typeMedia: 'PHOTO',
          nomFichier: 'sortie-kribi.jpg',
          contentType: 'image/jpeg',
          tailleOctets: 185000,
          url: 'https://images.unsplash.com/photo-1529156069898-49953e39b3ac?auto=format&fit=crop&w=900&q=80',
          legende: 'Photo de famille des membres',
          createdAt: '2026-11-23T10:01:00',
        },
      ],
    },
    {
      id: 'act-demo-2',
      groupeId: 'grp-1',
      titre: 'Séance mensuelle #12 & Remise officielle du pot',
      description:
        'Réunion tenue au siège de Bonapriso avec quorum complet (100%). Félicitations à la bénéficiaire du tour de pot !',
      categorie: 'SEANCE',
      dateEvenement: '2026-12-06',
      lieu: 'Bonapriso, Douala',
      visibilite: 'PUBLIC',
      videoExterneUrl: null,
      auteurNom: 'Chantal Ngo Bikoï',
      createdAt: '2026-12-06T20:30:00',
      medias: [],
    },
  ]);

  obtenirVitrine(slugOuCode: string): Observable<VitrineGroupe> {
    if (this.authService.estModeDemo()) {
      return of({
        groupeId: 'grp-1',
        slug: slugOuCode,
        nom: 'Njangi Solidarité Douala',
        description:
          "Association d'épargne rotative, solidarité communautaire et entraide fraternelle.",
        logoUrl: null,
        typeSiege: 'ROTATIF',
        frequenceReunion: 'MENSUELLE',
        codeInvitation: 'NJG-DEMO-0001',
        nombreMembresActifs: 12,
        estMembre: true,
        peutPublier: true,
        activites: this.demoActivites(),
      });
    }

    return this.api
      .get<VitrineGroupe>(`/groupes/vitrine/${encodeURIComponent(slugOuCode)}`)
      .pipe(map((res) => this.normaliserVitrine(res.data)));
  }

  publierActiviteAvecMedias(
    groupeId: string,
    payload: CreerActivitePayload,
    fichiers: File[]
  ): Observable<ActiviteGroupeItem> {
    if (this.authService.estModeDemo()) {
      const activiteId = `act-${Date.now()}`;
      const medias: MediaActiviteItem[] = fichiers.map((f, idx) => ({
        id: `med-${Date.now()}-${idx}`,
        activiteId,
        typeMedia: f.type.startsWith('video/') ? 'VIDEO' : 'PHOTO',
        nomFichier: f.name,
        contentType: f.type || 'image/jpeg',
        tailleOctets: f.size,
        url: isPlatformBrowser(this.platformId) ? URL.createObjectURL(f) : '',
        legende: null,
        createdAt: new Date().toISOString(),
      }));
      const created: ActiviteGroupeItem = {
        id: activiteId,
        groupeId,
        titre: payload.titre.trim(),
        description: payload.description?.trim() || null,
        categorie: payload.categorie,
        dateEvenement: payload.dateEvenement,
        lieu: payload.lieu?.trim() || null,
        visibilite: payload.visibilite,
        videoExterneUrl: payload.videoExterneUrl?.trim() || null,
        auteurNom: payload.auteurNom?.trim() || 'Bureau exécutif',
        createdAt: new Date().toISOString(),
        medias,
      };
      this.demoActivites.update((list) => [created, ...list]);
      return of(created);
    }

    return this.api.post<ActiviteGroupeItem>(`/groupes/${groupeId}/activites`, payload).pipe(
      switchMap((res) => {
        const activite = res.data;
        if (!activite?.id) {
          return throwError(() => new Error("Réponse invalide lors de la création de l'activité."));
        }
        if (fichiers.length === 0) {
          return of(this.normaliserActivite(activite));
        }
        const uploads = fichiers.map((file) => {
          const fd = new FormData();
          fd.append('fichier', file);
          return this.api
            .postFormData<MediaActiviteItem>(`/groupes/activites/${activite.id}/medias`, fd)
            .pipe(
              map((mRes) => mRes.data),
              catchError(() => of(null))
            );
        });
        return forkJoin(uploads).pipe(
          map((uploaded) => {
            const valides = uploaded.filter((m): m is MediaActiviteItem => m !== null);
            return this.normaliserActivite({
              ...activite,
              medias: [...(activite.medias ?? []), ...valides],
            });
          })
        );
      })
    );
  }

  supprimerActivite(activiteId: string): Observable<boolean> {
    if (this.authService.estModeDemo()) {
      this.demoActivites.update((list) => list.filter((a) => a.id !== activiteId));
      return of(true);
    }
    return this.api.delete<unknown>(`/groupes/activites/${activiteId}`).pipe(map(() => true));
  }

  private normaliserVitrine(v: VitrineGroupe): VitrineGroupe {
    return {
      ...v,
      logoUrl: this.resoudreUrl(v.logoUrl) ?? null,
      activites: (v.activites ?? []).map((a) => this.normaliserActivite(a)),
    };
  }

  private normaliserActivite(a: ActiviteGroupeItem): ActiviteGroupeItem {
    return {
      ...a,
      medias: (a.medias ?? []).map((m) => ({
        ...m,
        url: this.resoudreUrl(m.url) ?? m.url,
      })),
    };
  }

  private resoudreUrl(raw?: string | null): string | undefined {
    if (!raw) {
      return undefined;
    }
    if (raw.startsWith('http://') || raw.startsWith('https://') || raw.startsWith('blob:') || raw.startsWith('data:')) {
      return raw;
    }
    const baseOrigin = environment.apiUrl.replace(/\/api\/v1\/?$/, '');
    return `${baseOrigin}${raw.startsWith('/') ? '' : '/'}${raw}`;
  }
}
