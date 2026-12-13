import { Injectable, PLATFORM_ID, inject } from '@angular/core';
import { isPlatformBrowser } from '@angular/common';
import * as QRCode from 'qrcode';

export interface QrMatrixSvg {
  size: number;
  viewBoxSize: number;
  quietZone: number;
  pathD: string;
}

export interface CarteMembrePngParams {
  groupeNom: string;
  membreNom: string;
  roleLibelle: string;
  identifiantCourt: string;
  telephone?: string;
  ville?: string;
  scoreFiabilite?: number;
  qrPayload: string;
}

@Injectable({
  providedIn: 'root',
})
export class QrCodeService {
  private readonly platformId = inject(PLATFORM_ID);

  /**
   * Génère de façon 100% synchrone (zéro Promise, zéro appel réseau) la matrice QR
   * et un unique chemin SVG compact (<path d="...">) haute netteté.
   */
  genererMatriceSvg(contenu: string, quietZone = 4): QrMatrixSvg | null {
    const clean = (contenu || '').trim();
    if (!clean) {
      return null;
    }

    try {
      const qr = QRCode.create(clean, { errorCorrectionLevel: 'M' });
      const size = qr.modules.size;
      const data = qr.modules.data;
      const chunks: string[] = [];

      for (let y = 0; y < size; y++) {
        for (let x = 0; x < size; x++) {
          if (data[y * size + x]) {
            chunks.push(`M${x + quietZone},${y + quietZone}h1v1h-1z`);
          }
        }
      }

      return {
        size,
        quietZone,
        viewBoxSize: size + quietZone * 2,
        pathD: chunks.join(''),
      };
    } catch {
      return null;
    }
  }

  /**
   * Dessine et télécharge un QR Code PNG haute résolution (560x660) avec cadre Njangi,
   * prêt à être imprimé sur flyer, projeté en salle ou partagé sur WhatsApp.
   */
  telechargerQrPng(
    contenu: string,
    titre: string,
    sousTitre: string,
    nomFichier: string
  ): boolean {
    if (!isPlatformBrowser(this.platformId)) {
      return false;
    }
    const mat = this.genererMatriceSvg(contenu, 3);
    if (!mat) {
      return false;
    }

    const canvas = document.createElement('canvas');
    const width = 560;
    const height = 660;
    canvas.width = width;
    canvas.height = height;
    const ctx = canvas.getContext('2d');
    if (!ctx) {
      return false;
    }

    // Fond émeraude foncé brandé Njangi
    ctx.fillStyle = '#022c22';
    ctx.fillRect(0, 0, width, height);

    // Bordure dorée subtile
    ctx.strokeStyle = '#f59e0b';
    ctx.lineWidth = 4;
    ctx.strokeRect(12, 12, width - 24, height - 24);

    // En-tête texte
    ctx.fillStyle = '#fbbf24';
    ctx.font = 'bold 16px sans-serif';
    ctx.textAlign = 'center';
    ctx.fillText('PLATEFORME NJANGI · QR OFFICIEL', width / 2, 48);

    ctx.fillStyle = '#ffffff';
    ctx.font = 'bold 24px sans-serif';
    ctx.fillText(this.tronquer(titre, 34), width / 2, 82);

    // Carré blanc pour le QR Code (contraste maximal)
    const boxSize = 420;
    const boxX = (width - boxSize) / 2;
    const boxY = 104;
    ctx.fillStyle = '#ffffff';
    ctx.fillRect(boxX, boxY, boxSize, boxSize);

    // Modules QR haute précision
    const qr = QRCode.create(contenu.trim(), { errorCorrectionLevel: 'M' });
    const size = qr.modules.size;
    const data = qr.modules.data;
    const margin = 28;
    const cell = (boxSize - margin * 2) / size;

    ctx.fillStyle = '#0f172a';
    for (let y = 0; y < size; y++) {
      for (let x = 0; x < size; x++) {
        if (data[y * size + x]) {
          ctx.fillRect(
            Math.floor(boxX + margin + x * cell),
            Math.floor(boxY + margin + y * cell),
            Math.ceil(cell),
            Math.ceil(cell)
          );
        }
      }
    }

    // Pied de page
    ctx.fillStyle = '#a7f3d0';
    ctx.font = '600 16px sans-serif';
    ctx.fillText(this.tronquer(sousTitre, 46), width / 2, 566);

    ctx.fillStyle = '#94a3b8';
    ctx.font = '13px sans-serif';
    ctx.fillText('Scannez avec l’appareil photo de votre smartphone', width / 2, 602);
    ctx.fillText('njangi.kopsdev.com', width / 2, 628);

    this.declencherTelechargementCanvas(canvas, nomFichier);
    return true;
  }

  /**
   * Dessine et télécharge la Carte de Membre Numérique officielle au format HD (900x540 PNG).
   */
  telechargerCarteMembrePng(params: CarteMembrePngParams, nomFichier: string): boolean {
    if (!isPlatformBrowser(this.platformId)) {
      return false;
    }

    const canvas = document.createElement('canvas');
    const width = 900;
    const height = 540;
    canvas.width = width;
    canvas.height = height;
    const ctx = canvas.getContext('2d');
    if (!ctx) {
      return false;
    }

    // Dégradé émeraude premium
    const grad = ctx.createLinearGradient(0, 0, width, height);
    grad.addColorStop(0, '#022c22');
    grad.addColorStop(0.55, '#064e3b');
    grad.addColorStop(1, '#0f172a');
    ctx.fillStyle = grad;
    ctx.fillRect(0, 0, width, height);

    // Cadre or fin
    ctx.strokeStyle = 'rgba(251, 191, 36, 0.55)';
    ctx.lineWidth = 4;
    ctx.strokeRect(16, 16, width - 32, height - 32);

    // Bandeau supérieur
    ctx.fillStyle = '#fbbf24';
    ctx.font = 'bold 16px sans-serif';
    ctx.textAlign = 'left';
    ctx.fillText('CARTE DE MEMBRE OFFICIELLE · NJANGI', 48, 64);

    ctx.fillStyle = '#ffffff';
    ctx.font = 'bold 34px sans-serif';
    ctx.fillText(this.tronquer(params.groupeNom, 26), 48, 114);

    // Ligne de séparation
    ctx.fillStyle = 'rgba(16, 185, 129, 0.45)';
    ctx.fillRect(48, 136, 520, 2);

    // Identité du membre
    ctx.fillStyle = '#a7f3d0';
    ctx.font = 'bold 14px sans-serif';
    ctx.fillText('TITULAIRE', 48, 182);

    ctx.fillStyle = '#ffffff';
    ctx.font = 'bold 36px sans-serif';
    ctx.fillText(this.tronquer(params.membreNom, 24), 48, 228);

    // Badge Rôle & Indice Njangi
    ctx.fillStyle = 'rgba(251, 191, 36, 0.18)';
    ctx.fillRect(48, 254, 240, 42);
    ctx.strokeStyle = 'rgba(251, 191, 36, 0.6)';
    ctx.lineWidth = 1.5;
    ctx.strokeRect(48, 254, 240, 42);
    ctx.fillStyle = '#fde68a';
    ctx.font = 'bold 17px sans-serif';
    ctx.fillText(this.tronquer(params.roleLibelle.toUpperCase(), 20), 64, 281);

    if (params.scoreFiabilite !== undefined) {
      ctx.fillStyle = 'rgba(16, 185, 129, 0.2)';
      ctx.fillRect(304, 254, 246, 42);
      ctx.strokeStyle = 'rgba(52, 211, 153, 0.6)';
      ctx.strokeRect(304, 254, 246, 42);
      ctx.fillStyle = '#6ee7b7';
      ctx.fillText(`INDICE NJANGI : ${params.scoreFiabilite}/100`, 320, 281);
    }

    // Détails bas gauche
    ctx.fillStyle = '#cbd5e1';
    ctx.font = '600 18px sans-serif';
    ctx.fillText(`ID Membre : ${params.identifiantCourt}`, 48, 356);
    if (params.telephone) {
      ctx.fillText(`Téléphone : ${params.telephone}`, 48, 392);
    }
    if (params.ville) {
      ctx.fillText(`Ville : ${params.ville}`, 48, 428);
    }

    ctx.fillStyle = '#94a3b8';
    ctx.font = '14px sans-serif';
    ctx.fillText('Carte vérifiable générée par la Plateforme Njangi · njangi.kopsdev.com', 48, 488);

    // Bloc QR Code à droite
    const qrBox = 240;
    const qrX = width - qrBox - 52;
    const qrY = 148;
    ctx.fillStyle = '#ffffff';
    ctx.fillRect(qrX, qrY, qrBox, qrBox);

    try {
      const qr = QRCode.create(params.qrPayload.trim(), { errorCorrectionLevel: 'M' });
      const size = qr.modules.size;
      const data = qr.modules.data;
      const pad = 16;
      const cell = (qrBox - pad * 2) / size;
      ctx.fillStyle = '#0f172a';
      for (let y = 0; y < size; y++) {
        for (let x = 0; x < size; x++) {
          if (data[y * size + x]) {
            ctx.fillRect(
              Math.floor(qrX + pad + x * cell),
              Math.floor(qrY + pad + y * cell),
              Math.ceil(cell),
              Math.ceil(cell)
            );
          }
        }
      }
    } catch {
      // ignore
    }

    ctx.fillStyle = '#e2e8f0';
    ctx.font = 'bold 13px sans-serif';
    ctx.textAlign = 'center';
    ctx.fillText('SCANNER POUR VÉRIFIER', qrX + qrBox / 2, qrY + qrBox + 28);

    this.declencherTelechargementCanvas(canvas, nomFichier);
    return true;
  }

  private declencherTelechargementCanvas(canvas: HTMLCanvasElement, nomFichier: string): void {
    const dataUrl = canvas.toDataURL('image/png');
    const a = document.createElement('a');
    a.href = dataUrl;
    a.download = nomFichier.endsWith('.png') ? nomFichier : `${nomFichier}.png`;
    document.body.appendChild(a);
    a.click();
    document.body.removeChild(a);
  }

  private tronquer(txt: string, max: number): string {
    const clean = (txt || '').trim();
    return clean.length <= max ? clean : `${clean.slice(0, max - 1)}…`;
  }
}
