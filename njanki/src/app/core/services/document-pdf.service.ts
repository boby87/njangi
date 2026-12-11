import { Injectable, PLATFORM_ID, inject } from '@angular/core';
import { isPlatformBrowser } from '@angular/common';
import { HttpClient } from '@angular/common/http';
import { Observable, catchError, map, of } from 'rxjs';
import { ApiResponse } from '@shared/models/api-response.model';
import { environment } from '../../../environments/environment';

export interface RelanceEmailPayload {
  destinataireId: string;
  groupeId?: string;
  email?: string;
  sujet: string;
  message: string;
  typeObjet?: string;
  referenceObjet?: string;
}

export interface AuditLogEntry {
  id: string;
  eventId?: string | null;
  sourceService: string;
  eventType: string;
  groupeId?: string | null;
  acteurId?: string | null;
  entiteType?: string | null;
  entiteId?: string | null;
  resume: string;
  payloadJson?: string | null;
  hashPrecedent: string;
  hashEntree: string;
  occurredAt: string;
  createdAt: string;
}

export interface AuditIntegriteReport {
  integre: boolean;
  totalEntrees: number;
  premierHash: string;
  dernierHash: string;
  anomalie?: string | null;
}

@Injectable({
  providedIn: 'root',
})
export class DocumentPdfService {
  private readonly http = inject(HttpClient);
  private readonly platformId = inject(PLATFORM_ID);

  telechargerRecuPaiement(
    paiementId: string,
    reference?: string
  ): Observable<{ succes: boolean; message: string }> {
    const filename = `recu-njangi-${reference || paiementId.substring(0, 8)}.pdf`;
    return this.telechargerBlob(
      `${environment.apiUrl}/paiements/${paiementId}/recu-pdf`,
      filename
    );
  }

  telechargerPvReunion(
    reunionId: string,
    numeroOrdre?: number
  ): Observable<{ succes: boolean; message: string }> {
    const suffix = numeroOrdre ? `seance-${numeroOrdre}` : reunionId.substring(0, 8);
    const filename = `pv-njangi-${suffix}.pdf`;
    return this.telechargerBlob(
      `${environment.apiUrl}/reunions/${reunionId}/pv-pdf`,
      filename
    );
  }

  telechargerBonSecoursPdf(
    aideId: string,
    reference?: string | null
  ): Observable<{ succes: boolean; message: string }> {
    const suffix = reference || aideId.substring(0, 8);
    const filename = `bon-secours-${suffix}.pdf`;
    return this.telechargerBlob(
      `${environment.apiUrl}/cotisations/secours/${aideId}/recu-pdf`,
      filename
    );
  }

  telechargerBilanPdf(
    groupeId: string,
    sessionId?: string
  ): Observable<{ succes: boolean; message: string }> {
    const query = sessionId ? `?sessionId=${encodeURIComponent(sessionId)}` : '';
    const filename = `bilan-njangi-${groupeId.substring(0, 8)}.pdf`;
    return this.telechargerBlob(
      `${environment.apiUrl}/statistiques/groupe/${groupeId}/export/pdf${query}`,
      filename
    );
  }

  telechargerBilanCsv(
    groupeId: string,
    sessionId?: string
  ): Observable<{ succes: boolean; message: string }> {
    const query = sessionId ? `?sessionId=${encodeURIComponent(sessionId)}` : '';
    const filename = `bilan-njangi-${groupeId.substring(0, 8)}.csv`;
    return this.telechargerBlob(
      `${environment.apiUrl}/statistiques/groupe/${groupeId}/export/csv${query}`,
      filename
    );
  }

  telechargerDocumentGroupe(
    groupeId: string,
    type: 'statuts' | 'reglement',
    nomGroupe?: string
  ): Observable<{ succes: boolean; message: string }> {
    const slug = (nomGroupe || groupeId.substring(0, 8))
      .toLowerCase()
      .replace(/[^a-z0-9]+/g, '-')
      .replace(/^-|-$/g, '')
      .substring(0, 32);
    const filename =
      type === 'statuts' ? `statuts-${slug || 'tontine'}.pdf` : `reglement-interieur-${slug || 'tontine'}.pdf`;
    return this.telechargerBlob(
      `${environment.apiUrl}/groupes/${groupeId}/documents/${type}`,
      filename
    );
  }

  chargerJournalAudit(groupeId: string, limit = 50): Observable<AuditLogEntry[]> {
    return this.http
      .get<ApiResponse<AuditLogEntry[]>>(
        `${environment.apiUrl}/statistiques/audit/groupe/${groupeId}?limit=${limit}`
      )
      .pipe(
        map((res) => (Array.isArray(res?.data) ? res.data : [])),
        catchError(() => of([]))
      );
  }

  verifierIntegriteAudit(): Observable<AuditIntegriteReport | null> {
    return this.http
      .get<ApiResponse<AuditIntegriteReport>>(`${environment.apiUrl}/statistiques/audit/integrite`)
      .pipe(
        map((res) => res?.data ?? null),
        catchError(() => of(null))
      );
  }

  envoyerRelanceEmail(
    payload: RelanceEmailPayload
  ): Observable<{ succes: boolean; message: string }> {
    return this.http
      .post<ApiResponse<unknown>>(`${environment.apiUrl}/notifications/relance-email`, payload)
      .pipe(
        map((res) => ({
          succes: Boolean(res?.success ?? true),
          message: res?.message || 'Relance envoyée avec succès.',
        })),
        catchError((err: { error?: { detail?: string; message?: string }; message?: string }) =>
          of({
            succes: false,
            message:
              err?.error?.detail ||
              err?.error?.message ||
              "Impossible d'envoyer la relance par email.",
          })
        )
      );
  }

  private telechargerBlob(
    url: string,
    filename: string
  ): Observable<{ succes: boolean; message: string }> {
    return this.http.get(url, { responseType: 'blob' }).pipe(
      map((blob) => {
        if (isPlatformBrowser(this.platformId)) {
          const objectUrl = URL.createObjectURL(blob);
          const link = document.createElement('a');
          link.href = objectUrl;
          link.download = filename;
          document.body.appendChild(link);
          link.click();
          document.body.removeChild(link);
          setTimeout(() => URL.revokeObjectURL(objectUrl), 2000);
        }
        return { succes: true, message: `Document ${filename} téléchargé.` };
      }),
      catchError(() =>
        of({
          succes: false,
          message: 'Impossible de générer le PDF pour cet élément (vérifiez la connexion serveur).',
        })
      )
    );
  }
}
