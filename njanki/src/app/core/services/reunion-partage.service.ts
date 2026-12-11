import { Injectable, PLATFORM_ID, inject } from '@angular/core';
import { isPlatformBrowser } from '@angular/common';
import { Reunion } from '@shared/models/reunion.model';
import { Groupe } from '@shared/models/groupe.model';

export interface QuorumResumePartage {
  presents: number;
  retards: number;
  excuses: number;
  absents: number;
  procurations?: number;
  totalMembres: number;
  pourcentage: number;
  quorumAtteint: boolean;
}

export interface ParamsPartageReunion {
  groupe: Groupe;
  reunion: Reunion;
  ordreDuJour: string[];
  quorum?: QuorumResumePartage;
  compteRendu?: string;
  totalCollecteXaf?: number;
  beneficiairePotNom?: string;
  prochaineSeanceDate?: string;
  prochaineSeanceLieu?: string;
  isEn?: boolean;
  baseUrl?: string;
}

@Injectable({
  providedIn: 'root',
})
export class ReunionPartageService {
  private readonly platformId = inject(PLATFORM_ID);

  genererMessageConvocationWhatsApp(params: ParamsPartageReunion): string {
    const { groupe, reunion, ordreDuJour, isEn } = params;
    const dateFmt = this.formaterDateLisible(reunion.dateReunion);
    const heure = reunion.heureDebut || '17:30';
    const lien = this.construireLienPortail(groupe, params.baseUrl);
    const hoteLigne =
      reunion.hoteNom && reunion.hoteNom !== 'Membre' && reunion.hoteNom !== groupe.nom
        ? isEn
          ? `🏠 *Host:* ${reunion.hoteNom}`
          : `🏠 *Hôte de séance :* ${reunion.hoteNom}`
        : null;

    const points =
      ordreDuJour.length > 0
        ? ordreDuJour
            .map((pt, i) => `${i + 1}. ${pt.replace(/^\d+\.\s*/, '')}`)
            .join('\n')
        : isEn
          ? '1. Roll call & quorum\n2. Contributions & rotating pot\n3. Any other business'
          : '1. Appel nominal et vérification du quorum\n2. Encaissement des cotisations et tour de pot\n3. Divers';

    if (isEn) {
      return [
        `📢 *MEETING INVITATION — ${groupe.nom.toUpperCase()}*`,
        '',
        `🗓️ *Session:* ${reunion.titre}`,
        `📅 *Date & Time:* ${dateFmt} at ${heure}`,
        `📍 *Venue:* ${reunion.lieuAdresse}`,
        ...(hoteLigne ? [hoteLigne] : []),
        '',
        `📋 *Agenda:*`,
        points,
        '',
        `✅ Please be on time and check your status on Njangi:`,
        lien,
      ].join('\n');
    }

    return [
      `📢 *CONVOCATION DE SÉANCE — ${groupe.nom.toUpperCase()}*`,
      '',
      `🗓️ *Séance :* ${reunion.titre}`,
      `📅 *Date & Heure :* ${dateFmt} à ${heure}`,
      `📍 *Lieu / Siège :* ${reunion.lieuAdresse}`,
      ...(hoteLigne ? [hoteLigne] : []),
      '',
      `📋 *Ordre du jour :*`,
      points,
      '',
      `✅ Merci de respecter l’heure d’appel et de vérifier vos cotisations sur Njangi :`,
      lien,
    ].join('\n');
  }

  genererMessageBilanWhatsApp(params: ParamsPartageReunion): string {
    const { groupe, reunion, quorum, isEn } = params;
    const dateFmt = this.formaterDateLisible(reunion.dateReunion);
    const lien = this.construireLienPortail(groupe, params.baseUrl);
    const collecte = Math.max(0, Math.round(params.totalCollecteXaf ?? reunion.totalCollecteSeanceXaf ?? 0));
    const collecteFmt = collecte.toLocaleString('fr-FR').replace(/\u202f/g, ' ');
    const extraitPv = this.extraireResumePv(params.compteRendu ?? reunion.compteRenduRedige ?? '');

    const procSuffix =
      quorum && (quorum.procurations ?? 0) > 0
        ? isEn
          ? `, ${quorum.procurations} by proxy`
          : `, ${quorum.procurations} par procuration`
        : '';

    const lignesQuorum = quorum
      ? isEn
        ? `👥 *Attendance & Quorum:* ${quorum.presents} present, ${quorum.retards} late${procSuffix}, ${quorum.excuses} excused, ${quorum.absents} absent (*${quorum.pourcentage}%* — ${quorum.quorumAtteint ? 'Quorum reached ✅' : 'Pending'})`
        : `👥 *Présences & Quorum :* ${quorum.presents} présent(s), ${quorum.retards} retard(s)${procSuffix}, ${quorum.excuses} excusé(s), ${quorum.absents} absent(s) (*${quorum.pourcentage} %* — ${quorum.quorumAtteint ? 'Quorum atteint ✅' : 'Non atteint'})`
      : null;

    const lignePot = params.beneficiairePotNom
      ? isEn
        ? `🏆 *Pot Beneficiary:* ${params.beneficiairePotNom}`
        : `🏆 *Bénéficiaire du pot :* ${params.beneficiairePotNom}`
      : null;

    const ligneProchaine = params.prochaineSeanceDate
      ? isEn
        ? `⏭️ *Next Meeting:* ${this.formaterDateLisible(params.prochaineSeanceDate)}${params.prochaineSeanceLieu ? ' — ' + params.prochaineSeanceLieu : ''}`
        : `⏭️ *Prochaine séance :* ${this.formaterDateLisible(params.prochaineSeanceDate)}${params.prochaineSeanceLieu ? ' — ' + params.prochaineSeanceLieu : ''}`
      : null;

    if (isEn) {
      return [
        `📊 *MEETING SUMMARY — ${groupe.nom.toUpperCase()}*`,
        '',
        `🗓️ *Session:* ${reunion.titre} (${dateFmt})`,
        `📍 *Venue:* ${reunion.lieuAdresse}`,
        ...(lignesQuorum ? [lignesQuorum] : []),
        `💰 *Collected:* ${collecteFmt} XAF`,
        ...(lignePot ? [lignePot] : []),
        ...(extraitPv ? ['', `📝 *Key Minutes:*`, extraitPv] : []),
        ...(ligneProchaine ? ['', ligneProchaine] : []),
        '',
        `📄 Download the official PDF minutes on Njangi:`,
        lien,
      ].join('\n');
    }

    return [
      `📊 *BILAN DE SÉANCE — ${groupe.nom.toUpperCase()}*`,
      '',
      `🗓️ *Séance :* ${reunion.titre} (${dateFmt})`,
      `📍 *Lieu :* ${reunion.lieuAdresse}`,
      ...(lignesQuorum ? [lignesQuorum] : []),
      `💰 *Total encaissé :* ${collecteFmt} XAF`,
      ...(lignePot ? [lignePot] : []),
      ...(extraitPv ? ['', `📝 *Points clés du rapport (Secrétaire) :*`, extraitPv] : []),
      ...(ligneProchaine ? ['', ligneProchaine] : []),
      '',
      `📄 Téléchargez le PV officiel PDF sur Njangi :`,
      lien,
    ].join('\n');
  }

  genererContenuIcs(params: ParamsPartageReunion): string {
    const { groupe, reunion, ordreDuJour } = params;
    const dateBase = /^\d{4}-\d{2}-\d{2}$/.test(reunion.dateReunion || '')
      ? reunion.dateReunion
      : new Date().toISOString().substring(0, 10);
    const heureBase = /^\d{2}:\d{2}/.test(reunion.heureDebut || '')
      ? reunion.heureDebut.substring(0, 5)
      : '17:30';

    const [yyyy, mm, dd] = dateBase.split('-').map((n) => Number.parseInt(n, 10));
    const [hh, min] = heureBase.split(':').map((n) => Number.parseInt(n, 10));

    const startDate = new Date(yyyy, mm - 1, dd, hh, min, 0);
    const endDate = new Date(startDate.getTime() + 2 * 60 * 60 * 1000);
    const nowUtc = this.formaterDateUtcIcs(new Date());

    const uid = `njangi-reunion-${reunion.id}@njangi.kopsdev.com`;
    const summary = this.echapperIcs(`${groupe.nom} — ${reunion.titre}`);
    const location = this.echapperIcs(
      reunion.hoteNom && reunion.hoteNom !== 'Membre' && reunion.hoteNom !== groupe.nom
        ? `${reunion.hoteNom} — ${reunion.lieuAdresse}`
        : reunion.lieuAdresse
    );

    const lien = this.construireLienPortail(groupe, params.baseUrl);
    const descLignes = [
      `Séance de tontine : ${groupe.nom}`,
      `Titre : ${reunion.titre}`,
      ...(ordreDuJour.length > 0
        ? ['', 'Ordre du jour :', ...ordreDuJour.map((pt, i) => `${i + 1}. ${pt.replace(/^\d+\.\s*/, '')}`)]
        : []),
      '',
      `Portail Njangi : ${lien}`,
    ];
    const description = this.echapperIcs(descLignes.join('\n'));

    return [
      'BEGIN:VCALENDAR',
      'VERSION:2.0',
      'PRODID:-//Njangi Platform//Reunion Tontine//FR',
      'CALSCALE:GREGORIAN',
      'METHOD:PUBLISH',
      'BEGIN:VEVENT',
      `UID:${uid}`,
      `DTSTAMP:${nowUtc}`,
      `DTSTART:${this.formaterDateLocaleIcs(startDate)}`,
      `DTEND:${this.formaterDateLocaleIcs(endDate)}`,
      `SUMMARY:${summary}`,
      `LOCATION:${location}`,
      `DESCRIPTION:${description}`,
      'STATUS:CONFIRMED',
      'BEGIN:VALARM',
      'TRIGGER:-P1D',
      'ACTION:DISPLAY',
      `DESCRIPTION:${this.echapperIcs(`Rappel J-1 : ${reunion.titre} (${groupe.nom})`)}`,
      'END:VALARM',
      'BEGIN:VALARM',
      'TRIGGER:-PT1H',
      'ACTION:DISPLAY',
      `DESCRIPTION:${this.echapperIcs(`La séance commence dans 1 heure : ${reunion.titre}`)}`,
      'END:VALARM',
      'END:VEVENT',
      'END:VCALENDAR',
    ].join('\r\n');
  }

  ouvrirDansWhatsApp(message: string): void {
    if (!isPlatformBrowser(this.platformId)) {
      return;
    }
    const url = `https://wa.me/?text=${encodeURIComponent(message)}`;
    window.open(url, '_blank', 'noopener,noreferrer');
  }

  copierTexte(message: string): boolean {
    if (!isPlatformBrowser(this.platformId)) {
      return false;
    }
    const textarea = document.createElement('textarea');
    textarea.value = message;
    textarea.setAttribute('readonly', 'true');
    textarea.style.position = 'fixed';
    textarea.style.opacity = '0';
    document.body.appendChild(textarea);
    textarea.select();
    let ok = false;
    try {
      ok = document.execCommand('copy');
    } catch {
      ok = false;
    }
    document.body.removeChild(textarea);
    return ok;
  }

  telechargerFichierIcs(params: ParamsPartageReunion): string {
    const contenu = this.genererContenuIcs(params);
    const slug = (params.groupe.nom || 'njangi')
      .toLowerCase()
      .replace(/[^a-z0-9]+/g, '-')
      .replace(/^-|-$/g, '')
      .substring(0, 24);
    const datePart = params.reunion.dateReunion || new Date().toISOString().substring(0, 10);
    const filename = `seance-${slug || 'njangi'}-${datePart}.ics`;

    if (isPlatformBrowser(this.platformId)) {
      const blob = new Blob([contenu], { type: 'text/calendar;charset=utf-8' });
      const objectUrl = URL.createObjectURL(blob);
      const link = document.createElement('a');
      link.href = objectUrl;
      link.download = filename;
      document.body.appendChild(link);
      link.click();
      document.body.removeChild(link);
      setTimeout(() => URL.revokeObjectURL(objectUrl), 2000);
    }

    return filename;
  }

  private construireLienPortail(groupe: Groupe, baseUrl?: string): string {
    const origin =
      baseUrl ||
      (isPlatformBrowser(this.platformId) ? window.location.origin : 'https://njangi.kopsdev.com');
    const slug = groupe.slug || groupe.codeInvitation;
    return slug ? `${origin}/tontine/${encodeURIComponent(slug)}` : `${origin}/reunions`;
  }

  private formaterDateLisible(isoDate?: string): string {
    if (!isoDate || !/^\d{4}-\d{2}-\d{2}/.test(isoDate)) {
      return isoDate || 'À confirmer';
    }
    const [y, m, d] = isoDate.substring(0, 10).split('-');
    return `${d}/${m}/${y}`;
  }

  private extraireResumePv(texte: string): string {
    const propre = texte.trim();
    if (!propre) {
      return '';
    }
    return propre.length > 320 ? `${propre.substring(0, 317)}...` : propre;
  }

  private formaterDateLocaleIcs(date: Date): string {
    const pad = (n: number): string => String(n).padStart(2, '0');
    return `${date.getFullYear()}${pad(date.getMonth() + 1)}${pad(date.getDate())}T${pad(date.getHours())}${pad(date.getMinutes())}00`;
  }

  private formaterDateUtcIcs(date: Date): string {
    const pad = (n: number): string => String(n).padStart(2, '0');
    return `${date.getUTCFullYear()}${pad(date.getUTCMonth() + 1)}${pad(date.getUTCDate())}T${pad(date.getUTCHours())}${pad(date.getUTCMinutes())}${pad(date.getUTCSeconds())}Z`;
  }

  private echapperIcs(texte: string): string {
    return (texte || '')
      .replace(/\\/g, '\\\\')
      .replace(/\r?\n/g, '\\n')
      .replace(/;/g, '\\;')
      .replace(/,/g, '\\,');
  }
}
