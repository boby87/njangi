import { Injectable, PLATFORM_ID, inject } from '@angular/core';
import { isPlatformBrowser } from '@angular/common';
import { HttpClient } from '@angular/common/http';
import { Observable, catchError, map, of } from 'rxjs';
import { ApiResponse } from '@shared/models/api-response.model';
import { environment } from '../../../environments/environment';
import { AuthService } from './auth.service';

export type TypeDocumentKyc = 'CNI' | 'PASSEPORT' | 'PERMIS_SEJOUR';
export type StatutKyc = 'EN_ATTENTE' | 'APPROUVE' | 'REJETE';

export interface DossierKyc {
  id: string;
  utilisateurId: string;
  typeDocument: TypeDocumentKyc;
  numeroDocumentMasque?: string | null;
  nomFichier: string;
  contentType: string;
  tailleOctets: number;
  empreinteSha256: string;
  statut: StatutKyc;
  motifRejet?: string | null;
  verifiePar?: string | null;
  soumisLe: string;
  verifieLe?: string | null;
}

@Injectable({
  providedIn: 'root',
})
export class KycService {
  private readonly http = inject(HttpClient);
  private readonly authService = inject(AuthService);
  private readonly platformId = inject(PLATFORM_ID);

  private readonly kycUrl = `${environment.apiUrl}/membres/kyc`;

  private demoDossier: DossierKyc | null = {
    id: 'demo-kyc-1',
    utilisateurId: 'usr-1',
    typeDocument: 'CNI',
    numeroDocumentMasque: '****8421',
    nomFichier: 'cni-jean-paul-mbarga.pdf',
    contentType: 'application/pdf',
    tailleOctets: 421_800,
    empreinteSha256: '9f86d081884c7d659a2feaa0c55ad015a3bf4f1b2b0b822cd15d6c15b0f00a08',
    statut: 'APPROUVE',
    soumisLe: '2026-01-18T10:15:00',
    verifieLe: '2026-01-18T14:30:00',
  };

  obtenirMonDossier(): Observable<DossierKyc | null> {
    if (this.authService.estModeDemo()) {
      return of(this.demoDossier);
    }

    return this.http.get<ApiResponse<DossierKyc | null>>(`${this.kycUrl}/mon-dossier`).pipe(
      map((res) => res?.data ?? null),
      catchError(() => of(null))
    );
  }

  soumettreDocument(
    fichier: File,
    typeDocument: TypeDocumentKyc,
    numeroDocument?: string
  ): Observable<DossierKyc> {
    if (this.authService.estModeDemo()) {
      const clean = (numeroDocument || '').trim();
      const masked = clean.length > 4 ? `****${clean.slice(-4)}` : '****';
      const created: DossierKyc = {
        id: `demo-kyc-${Date.now()}`,
        utilisateurId: this.authService.utilisateur().id || 'usr-1',
        typeDocument,
        numeroDocumentMasque: masked,
        nomFichier: fichier.name,
        contentType: fichier.type || 'application/octet-stream',
        tailleOctets: fichier.size,
        empreinteSha256: 'e3b0c44298fc1c149afbf4c8996fb92427ae41e4649b934ca495991b7852b855',
        statut: 'EN_ATTENTE',
        soumisLe: new Date().toISOString(),
      };
      this.demoDossier = created;
      return of(created);
    }

    const formData = new FormData();
    formData.append('fichier', fichier, fichier.name);
    formData.append('typeDocument', typeDocument);
    if (numeroDocument && numeroDocument.trim().length > 0) {
      formData.append('numeroDocument', numeroDocument.trim());
    }

    return this.http
      .post<ApiResponse<DossierKyc>>(`${this.kycUrl}/soumettre`, formData)
      .pipe(map((res) => res.data));
  }

  listerEnAttente(): Observable<DossierKyc[]> {
    if (this.authService.estModeDemo()) {
      return of(this.demoDossier?.statut === 'EN_ATTENTE' ? [this.demoDossier] : []);
    }

    return this.http.get<ApiResponse<DossierKyc[]>>(`${this.kycUrl}/en-attente`).pipe(
      map((res) => (Array.isArray(res?.data) ? res.data : [])),
      catchError(() => of([]))
    );
  }

  decider(dossierId: string, approuve: boolean, motifRejet?: string): Observable<DossierKyc> {
    if (this.authService.estModeDemo() && this.demoDossier) {
      this.demoDossier = {
        ...this.demoDossier,
        statut: approuve ? 'APPROUVE' : 'REJETE',
        motifRejet: approuve ? null : motifRejet || 'Pièce non conforme',
        verifieLe: new Date().toISOString(),
      };
      return of(this.demoDossier);
    }

    return this.http
      .put<ApiResponse<DossierKyc>>(`${this.kycUrl}/${dossierId}/decision`, {
        approuve,
        motifRejet: motifRejet || null,
      })
      .pipe(map((res) => res.data));
  }

  telechargerDocument(dossierId: string, nomFichier: string): Observable<boolean> {
    if (!isPlatformBrowser(this.platformId) || this.authService.estModeDemo()) {
      return of(false);
    }

    return this.http.get(`${this.kycUrl}/${dossierId}/document`, { responseType: 'blob' }).pipe(
      map((blob) => {
        const url = URL.createObjectURL(blob);
        const a = document.createElement('a');
        a.href = url;
        a.download = nomFichier || 'piece-kyc';
        a.click();
        URL.revokeObjectURL(url);
        return true;
      }),
      catchError(() => of(false))
    );
  }
}
