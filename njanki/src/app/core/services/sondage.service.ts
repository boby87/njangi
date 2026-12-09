import { Injectable, inject, signal } from '@angular/core';
import { Observable, map, of, throwError } from 'rxjs';
import { ApiService } from './api.service';
import { AuthService } from './auth.service';

export interface OptionResultatSondage {
  index: number;
  libelle: string;
  nombreVotes: number;
  pourcentage: number;
}

export interface SondageItem {
  id: string;
  groupeId: string;
  titre: string;
  description?: string | null;
  statut: 'OUVERT' | 'CLOTURE';
  creeParNom?: string | null;
  dateEcheance?: string | null;
  createdAt: string;
  clotureLe?: string | null;
  totalVotes: number;
  monChoixIndex?: number | null;
  options: OptionResultatSondage[];
}

export interface CreerSondagePayload {
  titre: string;
  description?: string | null;
  options: string[];
  creeParNom?: string | null;
  dateEcheance?: string | null;
}

/**
 * Service Votes & Sondages communautaires (F-29).
 * 100% RxJS / Signals — mode démo autonome + API ms-gouvernance.
 */
@Injectable({
  providedIn: 'root',
})
export class SondageService {
  private readonly api = inject(ApiService);
  private readonly authService = inject(AuthService);

  private readonly demoSondages = signal<SondageItem[]>([
    {
      id: 'snd-demo-1',
      groupeId: 'grp-1',
      titre: 'Aide exceptionnelle pour le mariage de Paul Kamga ?',
      description: 'Proposition du bureau : prélever une aide de solidarité sur la caisse Secours.',
      statut: 'OUVERT',
      creeParNom: 'Jean-Paul Mbarga',
      dateEcheance: '2026-12-20',
      createdAt: '2026-12-08T16:00:00',
      clotureLe: null,
      totalVotes: 3,
      monChoixIndex: null,
      options: [
        { index: 0, libelle: 'Oui — 50 000 XAF sur la caisse Secours', nombreVotes: 2, pourcentage: 67 },
        { index: 1, libelle: 'Oui — 25 000 XAF + collecte libre', nombreVotes: 1, pourcentage: 33 },
        { index: 2, libelle: 'Non — collecte volontaire uniquement', nombreVotes: 0, pourcentage: 0 },
      ],
    },
  ]);

  listerSondages(groupeId: string): Observable<SondageItem[]> {
    if (this.authService.estModeDemo()) {
      return of(this.demoSondages().map((s) => ({ ...s, groupeId })));
    }
    return this.api
      .get<SondageItem[]>(`/groupes/${groupeId}/sondages`)
      .pipe(map((res) => res.data ?? []));
  }

  creerSondage(groupeId: string, payload: CreerSondagePayload): Observable<SondageItem> {
    if (this.authService.estModeDemo()) {
      const cleanOptions = payload.options.map((o) => o.trim()).filter((o) => o.length > 0);
      const created: SondageItem = {
        id: `snd-${Date.now()}`,
        groupeId,
        titre: payload.titre.trim(),
        description: payload.description?.trim() || null,
        statut: 'OUVERT',
        creeParNom: payload.creeParNom?.trim() || 'Bureau exécutif',
        dateEcheance: payload.dateEcheance || null,
        createdAt: new Date().toISOString(),
        clotureLe: null,
        totalVotes: 0,
        monChoixIndex: null,
        options: cleanOptions.map((libelle, index) => ({
          index,
          libelle,
          nombreVotes: 0,
          pourcentage: 0,
        })),
      };
      this.demoSondages.update((list) => [created, ...list]);
      return of(created);
    }
    return this.api
      .post<SondageItem>(`/groupes/${groupeId}/sondages`, payload)
      .pipe(map((res) => res.data));
  }

  voter(sondageId: string, optionIndex: number, membreId: string, membreNom: string): Observable<SondageItem> {
    if (this.authService.estModeDemo()) {
      const existing = this.demoSondages().find((s) => s.id === sondageId);
      if (!existing) {
        return throwError(() => new Error('Sondage introuvable'));
      }
      if (existing.statut !== 'OUVERT') {
        return throwError(() => new Error('Ce sondage est déjà clôturé.'));
      }
      if (existing.monChoixIndex !== null && existing.monChoixIndex !== undefined) {
        return throwError(() => new Error('Vous avez déjà voté pour ce sondage.'));
      }
      const newTotal = existing.totalVotes + 1;
      const updatedOptions = existing.options.map((opt) => {
        const count = opt.index === optionIndex ? opt.nombreVotes + 1 : opt.nombreVotes;
        return {
          ...opt,
          nombreVotes: count,
          pourcentage: Math.round((count * 100) / newTotal),
        };
      });
      const updated: SondageItem = {
        ...existing,
        totalVotes: newTotal,
        monChoixIndex: optionIndex,
        options: updatedOptions,
      };
      this.demoSondages.update((list) => list.map((s) => (s.id === sondageId ? updated : s)));
      return of(updated);
    }
    return this.api
      .post<SondageItem>(`/groupes/sondages/${sondageId}/voter`, {
        optionIndex,
        membreId,
        membreNom,
      })
      .pipe(map((res) => res.data));
  }

  cloturerSondage(sondageId: string): Observable<SondageItem> {
    if (this.authService.estModeDemo()) {
      const existing = this.demoSondages().find((s) => s.id === sondageId);
      if (!existing) {
        return throwError(() => new Error('Sondage introuvable'));
      }
      const closed: SondageItem = {
        ...existing,
        statut: 'CLOTURE',
        clotureLe: new Date().toISOString(),
      };
      this.demoSondages.update((list) => list.map((s) => (s.id === sondageId ? closed : s)));
      return of(closed);
    }
    return this.api
      .put<SondageItem>(`/groupes/sondages/${sondageId}/cloturer`, {})
      .pipe(map((res) => res.data));
  }
}
