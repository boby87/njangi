import { Injectable, inject } from '@angular/core';
import { HttpClient, HttpParams } from '@angular/common/http';
import { Observable, map, of } from 'rxjs';
import { ApiResponse } from '@shared/models/api-response.model';
import { RoleMembre } from '@shared/models/membre.model';
import { environment } from '../../../environments/environment';
import { AuthService } from './auth.service';

export type TypeMessageGroupe = 'TEXTE' | 'ANNONCE' | 'DOCUMENT';

export interface MessageGroupeItem {
  id: string;
  groupeId: string;
  auteurId: string;
  auteurNom: string;
  auteurRole: RoleMembre;
  typeMessage: TypeMessageGroupe;
  contenu: string;
  pieceJointeUrl?: string | null;
  pieceJointeNom?: string | null;
  estEpingle: boolean;
  createdAt: string;
}

export interface EnvoyerMessagePayload {
  contenu: string;
  auteurNom: string;
  typeMessage?: TypeMessageGroupe;
  pieceJointeUrl?: string;
  pieceJointeNom?: string;
  epingle?: boolean;
}

@Injectable({
  providedIn: 'root',
})
export class ChatService {
  private readonly http = inject(HttpClient);
  private readonly authService = inject(AuthService);

  private readonly groupesUrl = `${environment.apiUrl}/groupes`;

  private demoMessages: MessageGroupeItem[] = [
    {
      id: 'demo-msg-1',
      groupeId: 'grp-1',
      auteurId: 'usr-1',
      auteurNom: 'Jean-Paul Mbarga',
      auteurRole: 'PRESIDENT',
      typeMessage: 'ANNONCE',
      contenu:
        'Bienvenue dans le salon officiel ! La prochaine séance aura lieu dimanche à 15h00. Merci de régulariser vos cotisations avant samedi soir.',
      estEpingle: true,
      createdAt: new Date(Date.now() - 3600_000 * 6).toISOString(),
    },
    {
      id: 'demo-msg-2',
      groupeId: 'grp-1',
      auteurId: 'usr-2',
      auteurNom: 'Clarisse Nkomo',
      auteurRole: 'TRESORIER',
      typeMessage: 'DOCUMENT',
      contenu: 'Voici le bilan mensuel certifié de la caisse principale et de la caisse secours.',
      pieceJointeNom: 'Bilan-Caisse-Njangi.pdf',
      pieceJointeUrl: '/legal',
      estEpingle: false,
      createdAt: new Date(Date.now() - 3600_000 * 2).toISOString(),
    },
  ];

  listerMessages(groupeId: string, apres?: string): Observable<MessageGroupeItem[]> {
    if (this.authService.estModeDemo()) {
      const list = this.demoMessages.filter((m) => m.groupeId === groupeId);
      if (apres) {
        return of(list.filter((m) => m.createdAt > apres));
      }
      return of([...list]);
    }

    let params = new HttpParams();
    if (apres) {
      params = params.set('apres', apres);
    }

    return this.http
      .get<ApiResponse<MessageGroupeItem[]>>(`${this.groupesUrl}/${groupeId}/chat/messages`, { params })
      .pipe(map((res) => (Array.isArray(res?.data) ? res.data : [])));
  }

  listerAnnonces(groupeId: string): Observable<MessageGroupeItem[]> {
    if (this.authService.estModeDemo()) {
      return of(this.demoMessages.filter((m) => m.groupeId === groupeId && m.estEpingle));
    }

    return this.http
      .get<ApiResponse<MessageGroupeItem[]>>(`${this.groupesUrl}/${groupeId}/chat/annonces`)
      .pipe(map((res) => (Array.isArray(res?.data) ? res.data : [])));
  }

  envoyerMessage(groupeId: string, payload: EnvoyerMessagePayload): Observable<MessageGroupeItem> {
    if (this.authService.estModeDemo()) {
      const created: MessageGroupeItem = {
        id: `demo-msg-${Date.now()}`,
        groupeId,
        auteurId: this.authService.utilisateur().id || 'usr-1',
        auteurNom: payload.auteurNom,
        auteurRole: 'PRESIDENT',
        typeMessage: payload.typeMessage || (payload.pieceJointeUrl ? 'DOCUMENT' : 'TEXTE'),
        contenu: payload.contenu,
        pieceJointeUrl: payload.pieceJointeUrl || null,
        pieceJointeNom: payload.pieceJointeNom || null,
        estEpingle: Boolean(payload.epingle),
        createdAt: new Date().toISOString(),
      };
      this.demoMessages = [...this.demoMessages, created];
      return of(created);
    }

    return this.http
      .post<ApiResponse<MessageGroupeItem>>(`${this.groupesUrl}/${groupeId}/chat/messages`, payload)
      .pipe(map((res) => res.data));
  }

  basculerEpingle(groupeId: string, messageId: string): Observable<MessageGroupeItem> {
    if (this.authService.estModeDemo()) {
      let updated: MessageGroupeItem | undefined;
      this.demoMessages = this.demoMessages.map((m) => {
        if (m.id === messageId) {
          updated = { ...m, estEpingle: !m.estEpingle };
          return updated;
        }
        return m;
      });
      return of(updated as MessageGroupeItem);
    }

    return this.http
      .patch<ApiResponse<MessageGroupeItem>>(
        `${this.groupesUrl}/${groupeId}/chat/messages/${messageId}/epingle`,
        {}
      )
      .pipe(map((res) => res.data));
  }

  supprimerMessage(groupeId: string, messageId: string): Observable<boolean> {
    if (this.authService.estModeDemo()) {
      this.demoMessages = this.demoMessages.filter((m) => m.id !== messageId);
      return of(true);
    }

    return this.http
      .delete<ApiResponse<void>>(`${this.groupesUrl}/${groupeId}/chat/messages/${messageId}`)
      .pipe(map((res) => res?.success !== false));
  }
}
