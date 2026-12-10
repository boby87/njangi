import { Injectable, PLATFORM_ID, inject } from '@angular/core';
import { isPlatformBrowser } from '@angular/common';
import { Observable, catchError, map, of, switchMap } from 'rxjs';
import { strFromU8, strToU8, unzipSync, zipSync } from 'fflate';
import { ApiService } from './api.service';
import { AuthService } from './auth.service';
import { Membre, RoleMembre } from '@shared/models/membre.model';

export type TypeImportOnglet = 'membres' | 'paiements' | 'prets';

export interface LigneMembreImport {
  ligneIndex: number;
  prenom: string;
  nom: string;
  telephone: string;
  email: string;
  role: RoleMembre;
  nombreParts: number;
  ville: string;
  coTitulaireNom: string;
  valide: boolean;
  erreurs: string[];
}

export interface LignePaiementImport {
  ligneIndex: number;
  telephoneMembre: string;
  caisse: 'POT' | 'SECOURS' | 'RESERVE' | 'EVENEMENTIELLE';
  montantXaf: number;
  modePaiement: 'CASH' | 'MTN_MOMO' | 'ORANGE_MONEY' | 'CARTE_BANCAIRE';
  datePaiement: string;
  statut: 'PAYE' | 'EN_ATTENTE';
  reference: string;
  commentaire: string;
  valide: boolean;
  erreurs: string[];
}

export interface LignePretImport {
  ligneIndex: number;
  telephoneEmprunteur: string;
  emprunteurNom: string;
  montantPrincipalXaf: number;
  tauxInteretMensuel: number;
  dureeMois: number;
  montantDejaRembourseXaf: number;
  garantNom: string;
  motif: string;
  valide: boolean;
  erreurs: string[];
}

export interface ClasseurImportParse {
  nomFichier: string;
  format: 'XLSX' | 'CSV';
  feuillesDetectees: string[];
  membres: LigneMembreImport[];
  paiements: LignePaiementImport[];
  prets: LignePretImport[];
  erreurLecture?: string;
}

export interface BilanImportComplet {
  succes: boolean;
  message: string;
  membresCrees: number;
  membresExistantsRattaches: number;
  membresAjoutesGroupe: number;
  partsImportees: number;
  paiementsImportes: number;
  paiementsDoublonsIgnores: number;
  pretsImportes: number;
  pretsDoublonsIgnores: number;
  montantTotalReprisXaf: number;
  avertissements: string[];
}

interface BackendIdentiteImportResult {
  ligneIndex: number;
  nomComplet: string;
  telephone: string;
  email?: string;
  utilisateurId?: string;
  membreId?: string;
  cree: boolean;
  erreur?: string;
}

interface BackendIdentiteImportBilan {
  totalRecus: number;
  crees: number;
  existantsRattaches: number;
  erreurs: number;
  resultats: BackendIdentiteImportResult[];
}

interface BackendGouvernanceImportBilan {
  totalTraites: number;
  ajoutes: number;
  misAJour: number;
  ignores: number;
}

interface BackendFinancesImportBilan {
  partsImportees: number;
  paiementsImportes: number;
  paiementsDoublonsIgnores: number;
  pretsImportes: number;
  pretsDoublonsIgnores: number;
  montantTotalReprisXaf: number;
  avertissements: string[];
}

@Injectable({
  providedIn: 'root',
})
export class ExcelImportService {
  private readonly apiService = inject(ApiService);
  private readonly authService = inject(AuthService);
  private readonly platformId = inject(PLATFORM_ID);

  lireFichier(file: File, cibleCsvParDefaut?: TypeImportOnglet): Observable<ClasseurImportParse> {
    return new Observable<ArrayBuffer>((subscriber) => {
      const reader = new FileReader();
      reader.onload = () => {
        if (reader.result instanceof ArrayBuffer) {
          subscriber.next(reader.result);
          subscriber.complete();
        } else {
          subscriber.error(new Error('Impossible de lire le contenu binaire du fichier.'));
        }
      };
      reader.onerror = () => {
        subscriber.error(new Error('Erreur de lecture du fichier sélectionné.'));
      };
      reader.readAsArrayBuffer(file);
    }).pipe(
      map((buffer) => this.analyserBuffer(buffer, file.name, cibleCsvParDefaut)),
      catchError((err: Error) => {
        const format: 'XLSX' | 'CSV' = file.name.toLowerCase().endsWith('.xlsx') ? 'XLSX' : 'CSV';
        const vide: ClasseurImportParse = {
          nomFichier: file.name,
          format,
          feuillesDetectees: [],
          membres: [],
          paiements: [],
          prets: [],
          erreurLecture: err.message || 'Fichier illisible.',
        };
        return of(vide);
      })
    );
  }

  analyserBuffer(
    buffer: ArrayBuffer,
    nomFichier: string,
    cibleCsvParDefaut?: TypeImportOnglet
  ): ClasseurImportParse {
    const bytes = new Uint8Array(buffer);
    const estZip = bytes.length >= 2 && bytes[0] === 0x50 && bytes[1] === 0x4b;
    const estXlsx = estZip || nomFichier.toLowerCase().endsWith('.xlsx');

    if (estXlsx) {
      const feuilles = this.extraireFeuillesXlsx(bytes);
      return this.construireClasseurDepuisFeuilles(nomFichier, 'XLSX', feuilles);
    }

    const texte = new TextDecoder('utf-8').decode(bytes).replace(/^\uFEFF/, '');
    const lignes = this.parserCsv(texte);
    const nomFeuille = cibleCsvParDefaut || this.detecterTypeFeuilleParEntetes(lignes[0] || []);
    return this.construireClasseurDepuisFeuilles(nomFichier, 'CSV', [
      { nom: nomFeuille, lignes },
    ]);
  }

  analyserTexteCsv(texte: string, nomFichier: string, cibleParDefaut?: TypeImportOnglet): ClasseurImportParse {
    const lignes = this.parserCsv(texte.replace(/^\uFEFF/, ''));
    const nomFeuille = cibleParDefaut || this.detecterTypeFeuilleParEntetes(lignes[0] || []);
    return this.construireClasseurDepuisFeuilles(nomFichier, 'CSV', [
      { nom: nomFeuille, lignes },
    ]);
  }

  executerImportComplet(
    groupeId: string,
    sessionId: string | undefined,
    classeur: ClasseurImportParse,
    membresExistants: Membre[]
  ): Observable<BilanImportComplet> {
    const membresValides = classeur.membres.filter((m) => m.valide);
    const paiementsValides = classeur.paiements.filter((p) => p.valide);
    const pretsValides = classeur.prets.filter((p) => p.valide);

    if (membresValides.length === 0 && paiementsValides.length === 0 && pretsValides.length === 0) {
      return of({
        succes: false,
        message: 'Aucune ligne valide à importer. Corrigez les erreurs signalées dans le tableau.',
        membresCrees: 0,
        membresExistantsRattaches: 0,
        membresAjoutesGroupe: 0,
        partsImportees: 0,
        paiementsImportes: 0,
        paiementsDoublonsIgnores: 0,
        pretsImportes: 0,
        pretsDoublonsIgnores: 0,
        montantTotalReprisXaf: 0,
        avertissements: [],
      });
    }

    if (this.authService.estModeDemo()) {
      const montantTotal = paiementsValides
        .filter((p) => p.statut === 'PAYE')
        .reduce((acc, p) => acc + p.montantXaf, 0);
      return of({
        succes: true,
        message: `Import simulé avec succès (mode démo) : ${membresValides.length} membre(s), ${paiementsValides.length} paiement(s), ${pretsValides.length} prêt(s).`,
        membresCrees: membresValides.length,
        membresExistantsRattaches: 0,
        membresAjoutesGroupe: membresValides.length,
        partsImportees: membresValides.filter((m) => m.nombreParts !== 1).length,
        paiementsImportes: paiementsValides.length,
        paiementsDoublonsIgnores: 0,
        pretsImportes: pretsValides.length,
        pretsDoublonsIgnores: 0,
        montantTotalReprisXaf: montantTotal,
        avertissements: [],
      });
    }

    const avertissements: string[] = [];
    const mapTelVersUserId = new Map<string, string>();
    const mapTelVersNom = new Map<string, string>();

    for (const m of membresExistants) {
      const telNorm = this.normaliserTelephone(m.telephone);
      if (telNorm) {
        mapTelVersUserId.set(telNorm, m.id);
        mapTelVersNom.set(telNorm, `${m.prenom} ${m.nom}`.trim());
      }
    }

    // Étape 1 : Créer / résoudre les membres dans ms-identite
    const etapeIdentite$: Observable<BackendIdentiteImportBilan> =
      membresValides.length > 0
        ? this.apiService
            .post<BackendIdentiteImportBilan>('/membres/import-batch', {
              membres: membresValides.map((m) => ({
                ligneIndex: m.ligneIndex,
                nom: m.nom,
                prenom: m.prenom,
                telephone: m.telephone,
                email: m.email || null,
                ville: m.ville || null,
              })),
            })
            .pipe(
              map((res) =>
                res?.data ?? {
                  totalRecus: membresValides.length,
                  crees: 0,
                  existantsRattaches: 0,
                  erreurs: 0,
                  resultats: [],
                }
              )
            )
        : of({
            totalRecus: 0,
            crees: 0,
            existantsRattaches: 0,
            erreurs: 0,
            resultats: [],
          });

    return etapeIdentite$.pipe(
      switchMap((bilanIdentite) => {
        for (const r of bilanIdentite.resultats || []) {
          if (r.erreur) {
            avertissements.push(`Ligne ${r.ligneIndex} (${r.nomComplet || r.telephone}) : ${r.erreur}`);
          } else if (r.utilisateurId && r.telephone) {
            const telNorm = this.normaliserTelephone(r.telephone);
            if (telNorm) {
              mapTelVersUserId.set(telNorm, r.utilisateurId);
              mapTelVersNom.set(telNorm, r.nomComplet);
            }
          }
        }

        // Étape 2 : Rattacher les membres au groupe dans ms-gouvernance
        const membresARattacher = membresValides
          .map((m) => ({
            membreId: mapTelVersUserId.get(m.telephone),
            role: m.role,
          }))
          .filter((item): item is { membreId: string; role: RoleMembre } => Boolean(item.membreId));

        const etapeGouvernance$: Observable<BackendGouvernanceImportBilan> =
          membresARattacher.length > 0
            ? this.apiService
                .post<BackendGouvernanceImportBilan>(`/groupes/${groupeId}/membres/import-batch`, {
                  membres: membresARattacher,
                })
                .pipe(
                  map((res) =>
                    res?.data ?? { totalTraites: 0, ajoutes: 0, misAJour: 0, ignores: 0 }
                  )
                )
            : of({ totalTraites: 0, ajoutes: 0, misAJour: 0, ignores: 0 });

        return etapeGouvernance$.pipe(
          switchMap((bilanGouv) => {
            // Étape 3 : Reprise financière ACID dans ms-finances (Parts + Paiements + Prêts)
            const partsPayload = membresValides
              .map((m) => {
                const uid = mapTelVersUserId.get(m.telephone);
                if (!uid) {
                  return null;
                }
                return {
                  membreId: uid,
                  membreNom: `${m.prenom} ${m.nom}`.trim(),
                  nombreParts: m.nombreParts,
                  coTitulaireNom: m.coTitulaireNom || null,
                  observations: 'Import Excel/CSV',
                };
              })
              .filter((x): x is NonNullable<typeof x> => x !== null);

            const paiementsPayload: Array<{
              membreId: string;
              caisse: string;
              montantXaf: number;
              modePaiement: string;
              datePaiement: string;
              reference: string | null;
              statut: string;
              commentaire: string | null;
            }> = [];

            for (const p of paiementsValides) {
              const uid = mapTelVersUserId.get(p.telephoneMembre);
              if (!uid) {
                avertissements.push(
                  `Paiement ligne ${p.ligneIndex} ignoré : aucun membre trouvé pour ${p.telephoneMembre}.`
                );
                continue;
              }
              paiementsPayload.push({
                membreId: uid,
                caisse: p.caisse,
                montantXaf: p.montantXaf,
                modePaiement: p.modePaiement,
                datePaiement: p.datePaiement,
                reference: p.reference || null,
                statut: p.statut,
                commentaire: p.commentaire || null,
              });
            }

            const pretsPayload: Array<{
              emprunteurId: string;
              emprunteurNom: string;
              montantPrincipalXaf: number;
              tauxInteretMensuel: number;
              dureeMois: number;
              montantDejaRembourseXaf: number;
              garantNom: string | null;
              motif: string | null;
            }> = [];

            for (const pr of pretsValides) {
              const uid = mapTelVersUserId.get(pr.telephoneEmprunteur);
              if (!uid) {
                avertissements.push(
                  `Prêt ligne ${pr.ligneIndex} ignoré : aucun membre trouvé pour ${pr.telephoneEmprunteur}.`
                );
                continue;
              }
              pretsPayload.push({
                emprunteurId: uid,
                emprunteurNom:
                  pr.emprunteurNom || mapTelVersNom.get(pr.telephoneEmprunteur) || 'Membre',
                montantPrincipalXaf: pr.montantPrincipalXaf,
                tauxInteretMensuel: pr.tauxInteretMensuel,
                dureeMois: pr.dureeMois,
                montantDejaRembourseXaf: pr.montantDejaRembourseXaf,
                garantNom: pr.garantNom || null,
                motif: pr.motif || null,
              });
            }

            const aDonneesFinances =
              partsPayload.length > 0 || paiementsPayload.length > 0 || pretsPayload.length > 0;

            const etapeFinances$: Observable<BackendFinancesImportBilan> = aDonneesFinances
              ? this.apiService
                  .post<BackendFinancesImportBilan>(`/cotisations/import-reprise/${groupeId}`, {
                    sessionId: sessionId || null,
                    reunionId: null,
                    parts: partsPayload,
                    paiements: paiementsPayload,
                    prets: pretsPayload,
                  })
                  .pipe(
                    map((res) =>
                      res?.data ?? {
                        partsImportees: 0,
                        paiementsImportes: 0,
                        paiementsDoublonsIgnores: 0,
                        pretsImportes: 0,
                        pretsDoublonsIgnores: 0,
                        montantTotalReprisXaf: 0,
                        avertissements: [],
                      }
                    )
                  )
              : of({
                  partsImportees: 0,
                  paiementsImportes: 0,
                  paiementsDoublonsIgnores: 0,
                  pretsImportes: 0,
                  pretsDoublonsIgnores: 0,
                  montantTotalReprisXaf: 0,
                  avertissements: [],
                });

            return etapeFinances$.pipe(
              map((bilanFin) => {
                const tousAvertissements = [...avertissements, ...(bilanFin.avertissements || [])];
                return {
                  succes: true,
                  message: `Import terminé : ${bilanGouv.ajoutes} membre(s) ajouté(s), ${bilanFin.partsImportees} part(s), ${bilanFin.paiementsImportes} paiement(s), ${bilanFin.pretsImportes} prêt(s).`,
                  membresCrees: bilanIdentite.crees,
                  membresExistantsRattaches: bilanIdentite.existantsRattaches,
                  membresAjoutesGroupe: bilanGouv.ajoutes,
                  partsImportees: bilanFin.partsImportees,
                  paiementsImportes: bilanFin.paiementsImportes,
                  paiementsDoublonsIgnores: bilanFin.paiementsDoublonsIgnores,
                  pretsImportes: bilanFin.pretsImportes,
                  pretsDoublonsIgnores: bilanFin.pretsDoublonsIgnores,
                  montantTotalReprisXaf: Number(bilanFin.montantTotalReprisXaf || 0),
                  avertissements: tousAvertissements,
                };
              })
            );
          })
        );
      }),
      catchError((err: Error) =>
        of({
          succes: false,
          message: err.message || 'Échec lors de l’importation des données sur le serveur.',
          membresCrees: 0,
          membresExistantsRattaches: 0,
          membresAjoutesGroupe: 0,
          partsImportees: 0,
          paiementsImportes: 0,
          paiementsDoublonsIgnores: 0,
          pretsImportes: 0,
          pretsDoublonsIgnores: 0,
          montantTotalReprisXaf: 0,
          avertissements,
        })
      )
    );
  }

  // Génère et télécharge un vrai classeur Excel (.xlsx) 3 onglets prêt à remplir
  genererModeleXlsxBytes(): Uint8Array {
    const sheets: Array<{ name: string; rows: string[][] }> = [
      {
        name: 'Membres',
        rows: [
          ['prenom', 'nom', 'telephone', 'email', 'role', 'nombre_parts', 'ville', 'co_titulaire'],
          ['Jean-Paul', 'Kamga', '+237699112233', 'jp.kamga@exemple.cm', 'PRESIDENT', '1', 'Douala', ''],
          ['Clarisse', 'Ngo Bika', '+237677445566', 'clarisse@exemple.cm', 'TRESORIER', '2', 'Yaoundé', ''],
          ['Patrick', 'Tchoupo', '655889900', '', 'SECRETAIRE', '1', 'Bafoussam', ''],
          ['Aminata', 'Bello', '+33612345678', 'aminata@diaspora.fr', 'MEMBRE', '0.5', 'Paris', 'Mireille Fotso'],
        ],
      },
      {
        name: 'Paiements',
        rows: [
          ['telephone_membre', 'caisse', 'montant_xaf', 'mode_paiement', 'date_paiement', 'statut', 'reference', 'commentaire'],
          ['+237699112233', 'POT', '50000', 'MTN_MOMO', '2026-10-05', 'PAYE', 'REP-2026-001', 'Reprise séance Octobre'],
          ['+237677445566', 'POT', '100000', 'CASH', '2026-10-05', 'PAYE', 'REP-2026-002', '2 parts - reçu papier #14'],
          ['+237677445566', 'SECOURS', '5000', 'CASH', '2026-10-05', 'PAYE', 'REP-2026-003', 'Fonds de secours'],
          ['+33612345678', 'RESERVE', '25000', 'ORANGE_MONEY', '2026-10-06', 'PAYE', 'REP-2026-004', 'Épargne diaspora'],
        ],
      },
      {
        name: 'Prets',
        rows: [
          ['telephone_emprunteur', 'emprunteur_nom', 'montant_principal_xaf', 'taux_interet_mensuel', 'duree_mois', 'montant_deja_rembourse_xaf', 'garant_nom', 'motif'],
          ['+237655889900', 'Patrick Tchoupo', '200000', '5', '4', '60000', 'Jean-Paul Kamga', 'Reprise prêt rentrée scolaire'],
        ],
      },
    ];

    return this.construireArchiveXlsx(sheets);
  }

  telechargerModeleXlsx(nomGroupe?: string): void {
    if (!isPlatformBrowser(this.platformId)) {
      return;
    }
    const bytes = this.genererModeleXlsxBytes();
    const arrayBuffer = new ArrayBuffer(bytes.byteLength);
    new Uint8Array(arrayBuffer).set(bytes);
    const blob = new Blob([arrayBuffer], {
      type: 'application/vnd.openxmlformats-officedocument.spreadsheetml.sheet',
    });
    const slug = (nomGroupe || 'njangi')
      .toLowerCase()
      .replace(/[^a-z0-9]+/g, '-')
      .replace(/^-|-$/g, '')
      .substring(0, 28);
    this.declencherTelechargementBlob(blob, `modele-import-${slug || 'njangi'}.xlsx`);
  }

  telechargerModeleCsv(type: TypeImportOnglet): void {
    if (!isPlatformBrowser(this.platformId)) {
      return;
    }
    let contenu = '';
    if (type === 'membres') {
      contenu = [
        'prenom;nom;telephone;email;role;nombre_parts;ville;co_titulaire',
        'Jean-Paul;Kamga;+237699112233;jp.kamga@exemple.cm;PRESIDENT;1;Douala;',
        'Clarisse;Ngo Bika;+237677445566;clarisse@exemple.cm;TRESORIER;2;Yaounde;',
        'Patrick;Tchoupo;655889900;;SECRETAIRE;1;Bafoussam;',
      ].join('\r\n');
    } else if (type === 'paiements') {
      contenu = [
        'telephone_membre;caisse;montant_xaf;mode_paiement;date_paiement;statut;reference;commentaire',
        '+237699112233;POT;50000;MTN_MOMO;2026-10-05;PAYE;REP-2026-001;Reprise historique',
        '+237677445566;SECOURS;5000;CASH;2026-10-05;PAYE;REP-2026-002;Caisse secours',
      ].join('\r\n');
    } else {
      contenu = [
        'telephone_emprunteur;emprunteur_nom;montant_principal_xaf;taux_interet_mensuel;duree_mois;montant_deja_rembourse_xaf;garant_nom;motif',
        '+237655889900;Patrick Tchoupo;200000;5;4;60000;Jean-Paul Kamga;Reprise pret en cours',
      ].join('\r\n');
    }

    const blob = new Blob(['\uFEFF' + contenu], { type: 'text/csv;charset=utf-8;' });
    this.declencherTelechargementBlob(blob, `modele-njangi-${type}.csv`);
  }

  normaliserTelephone(brut: string): string {
    const clean = (brut || '').trim().replace(/[\s().-]+/g, '');
    if (!clean) {
      return '';
    }
    if (clean.startsWith('00')) {
      return `+${clean.substring(2)}`;
    }
    if (/^[236][0-9]{8}$/.test(clean)) {
      return `+237${clean}`;
    }
    if (/^237[236][0-9]{8}$/.test(clean)) {
      return `+${clean}`;
    }
    if (/^\+[1-9][0-9]{6,14}$/.test(clean)) {
      return clean;
    }
    return '';
  }

  // =========================================================================
  // PARSEUR XLSX NATIF SYNCHRONE (fflate unzipSync + XML) & CSV
  // =========================================================================

  private extraireFeuillesXlsx(bytes: Uint8Array): Array<{ nom: string; lignes: string[][] }> {
    const files = unzipSync(bytes);
    const sharedStrings = files['xl/sharedStrings.xml']
      ? this.parserSharedStringsXml(strFromU8(files['xl/sharedStrings.xml']))
      : [];

    const sheetMeta = this.extraireMetaFeuilles(files);
    const feuilles: Array<{ nom: string; lignes: string[][] }> = [];

    for (const meta of sheetMeta) {
      const sheetBytes = files[meta.path];
      if (!sheetBytes) {
        continue;
      }
      const xml = strFromU8(sheetBytes);
      const lignes = this.parserWorksheetXml(xml, sharedStrings);
      if (lignes.length > 0) {
        feuilles.push({ nom: meta.nom, lignes });
      }
    }

    return feuilles;
  }

  private extraireMetaFeuilles(
    files: Record<string, Uint8Array>
  ): Array<{ nom: string; path: string }> {
    const relsMap = new Map<string, string>();
    if (files['xl/_rels/workbook.xml.rels']) {
      const relsXml = strFromU8(files['xl/_rels/workbook.xml.rels']);
      const relRegex = /<Relationship\b[^>]*>/g;
      let match: RegExpExecArray | null = relRegex.exec(relsXml);
      while (match !== null) {
        const tag = match[0];
        const id = this.lireAttributXml(tag, 'Id');
        const target = this.lireAttributXml(tag, 'Target');
        if (id && target) {
          const cleanPath = target.startsWith('/')
            ? target.substring(1)
            : target.startsWith('xl/')
              ? target
              : `xl/${target}`;
          relsMap.set(id, cleanPath);
        }
        match = relRegex.exec(relsXml);
      }
    }

    const result: Array<{ nom: string; path: string }> = [];
    if (files['xl/workbook.xml']) {
      const wbXml = strFromU8(files['xl/workbook.xml']);
      const sheetRegex = /<sheet\b[^>]*>/g;
      let match: RegExpExecArray | null = sheetRegex.exec(wbXml);
      let idx = 1;
      while (match !== null) {
        const tag = match[0];
        const nom = this.decoderEntitesXml(this.lireAttributXml(tag, 'name') || `Feuille${idx}`);
        const rId = this.lireAttributXml(tag, 'r:id') || this.lireAttributXml(tag, 'id');
        const path = (rId && relsMap.get(rId)) || `xl/worksheets/sheet${idx}.xml`;
        result.push({ nom, path });
        idx++;
        match = sheetRegex.exec(wbXml);
      }
    }

    if (result.length === 0) {
      const fallbackKeys = Object.keys(files)
        .filter((k) => /^xl\/worksheets\/sheet\d+\.xml$/i.test(k))
        .sort();
      fallbackKeys.forEach((path, i) => result.push({ nom: `Feuille${i + 1}`, path }));
    }

    return result;
  }

  private parserSharedStringsXml(xml: string): string[] {
    const strings: string[] = [];
    const siRegex = /<si\b[^>]*>([\s\S]*?)<\/si>/g;
    let siMatch: RegExpExecArray | null = siRegex.exec(xml);
    while (siMatch !== null) {
      const bloc = siMatch[1];
      const tRegex = /<t\b[^>]*>([\s\S]*?)<\/t>/g;
      let acc = '';
      let tMatch: RegExpExecArray | null = tRegex.exec(bloc);
      while (tMatch !== null) {
        acc += this.decoderEntitesXml(tMatch[1]);
        tMatch = tRegex.exec(bloc);
      }
      strings.push(acc);
      siMatch = siRegex.exec(xml);
    }
    return strings;
  }

  private parserWorksheetXml(xml: string, sharedStrings: string[]): string[][] {
    const rows: string[][] = [];
    const rowRegex = /<row\b[^>]*>([\s\S]*?)<\/row>/g;
    let rowMatch: RegExpExecArray | null = rowRegex.exec(xml);

    while (rowMatch !== null) {
      const rowContent = rowMatch[1];
      const cells: string[] = [];
      const cellRegex = /<c\b([^>]*)(?:\/>|>([\s\S]*?)<\/c>)/g;
      let cellMatch: RegExpExecArray | null = cellRegex.exec(rowContent);
      let nextColIdx = 0;

      while (cellMatch !== null) {
        const attrs = cellMatch[1] || '';
        const body = cellMatch[2] || '';
        const ref = this.lireAttributXml(attrs, 'r');
        const colIdx = ref ? this.colonneRefVersIndex(ref) : nextColIdx;
        nextColIdx = colIdx + 1;

        while (cells.length < colIdx) {
          cells.push('');
        }

        const type = this.lireAttributXml(attrs, 't');
        let val = '';

        if (type === 'inlineStr') {
          const tRegex = /<t\b[^>]*>([\s\S]*?)<\/t>/g;
          let tMatch: RegExpExecArray | null = tRegex.exec(body);
          while (tMatch !== null) {
            val += this.decoderEntitesXml(tMatch[1]);
            tMatch = tRegex.exec(body);
          }
        } else {
          const vMatch = /<v\b[^>]*>([\s\S]*?)<\/v>/.exec(body);
          const raw = vMatch ? this.decoderEntitesXml(vMatch[1]) : '';
          if (type === 's') {
            const idx = Number.parseInt(raw, 10);
            val = Number.isFinite(idx) && sharedStrings[idx] !== undefined ? sharedStrings[idx] : '';
          } else if (type === 'b') {
            val = raw === '1' ? 'TRUE' : 'FALSE';
          } else {
            val = raw;
          }
        }

        cells[colIdx] = val.trim();
        cellMatch = cellRegex.exec(rowContent);
      }

      if (cells.some((c) => c.trim().length > 0)) {
        rows.push(cells);
      }
      rowMatch = rowRegex.exec(xml);
    }

    return rows;
  }

  private parserCsv(texte: string): string[][] {
    const lignesBrutes = texte.split(/\r?\n/).filter((l) => l.trim().length > 0);
    if (lignesBrutes.length === 0) {
      return [];
    }
    const entete = lignesBrutes[0];
    const nbPointVirgule = (entete.match(/;/g) || []).length;
    const nbVirgule = (entete.match(/,/g) || []).length;
    const nbTab = (entete.match(/\t/g) || []).length;
    const sep =
      nbPointVirgule >= nbVirgule && nbPointVirgule >= nbTab && nbPointVirgule > 0
        ? ';'
        : nbTab > nbVirgule
          ? '\t'
          : ',';

    return lignesBrutes.map((ligne) => this.decouperLigneCsv(ligne, sep));
  }

  private decouperLigneCsv(ligne: string, sep: string): string[] {
    const res: string[] = [];
    let courant = '';
    let dansGuillemets = false;

    for (let i = 0; i < ligne.length; i++) {
      const ch = ligne[i];
      if (ch === '"') {
        if (dansGuillemets && ligne[i + 1] === '"') {
          courant += '"';
          i++;
        } else {
          dansGuillemets = !dansGuillemets;
        }
      } else if (ch === sep && !dansGuillemets) {
        res.push(courant.trim());
        courant = '';
      } else {
        courant += ch;
      }
    }
    res.push(courant.trim());
    return res;
  }

  // =========================================================================
  // MAPPING & VALIDATION MÉTIER PAR ONGLET
  // =========================================================================

  private construireClasseurDepuisFeuilles(
    nomFichier: string,
    format: 'XLSX' | 'CSV',
    feuilles: Array<{ nom: string; lignes: string[][] }>
  ): ClasseurImportParse {
    const membres: LigneMembreImport[] = [];
    const paiements: LignePaiementImport[] = [];
    const prets: LignePretImport[] = [];
    const feuillesDetectees: string[] = [];

    for (const f of feuilles) {
      if (f.lignes.length < 2) {
        continue;
      }
      feuillesDetectees.push(f.nom);
      const entetes = f.lignes[0].map((h) => this.normaliserCle(h));
      const type = this.detecterTypeFeuille(f.nom, entetes);
      const donnees = f.lignes.slice(1);

      if (type === 'membres') {
        membres.push(...this.mapperMembres(entetes, donnees));
      } else if (type === 'paiements') {
        paiements.push(...this.mapperPaiements(entetes, donnees));
      } else {
        prets.push(...this.mapperPrets(entetes, donnees));
      }
    }

    return {
      nomFichier,
      format,
      feuillesDetectees,
      membres,
      paiements,
      prets,
    };
  }

  private detecterTypeFeuille(nomFeuille: string, entetes: string[]): TypeImportOnglet {
    const nom = this.normaliserCle(nomFeuille);
    if (nom.includes('pret') || nom.includes('credit') || nom.includes('loan')) {
      return 'prets';
    }
    if (
      nom.includes('paiement') ||
      nom.includes('cotisation') ||
      nom.includes('caisse') ||
      nom.includes('versement')
    ) {
      return 'paiements';
    }
    if (nom.includes('membre') || nom.includes('adherent') || nom.includes('annuaire')) {
      return 'membres';
    }
    return this.detecterTypeFeuilleParEntetes(entetes);
  }

  private detecterTypeFeuilleParEntetes(entetesBruts: string[]): TypeImportOnglet {
    const entetes = entetesBruts.map((h) => this.normaliserCle(h));
    if (
      entetes.some(
        (h) =>
          h.includes('principal') ||
          h.includes('taux') ||
          h.includes('duree') ||
          h.includes('emprunteur') ||
          h.includes('garant')
      )
    ) {
      return 'prets';
    }
    if (
      entetes.some(
        (h) =>
          h.includes('montant') ||
          h.includes('caisse') ||
          h.includes('modepaiement') ||
          h.includes('reference')
      )
    ) {
      return 'paiements';
    }
    return 'membres';
  }

  private mapperMembres(entetes: string[], lignes: string[][]): LigneMembreImport[] {
    return lignes.map((cols, i) => {
      const ligneIndex = i + 2;
      const get = (...cles: string[]): string => this.lireColonne(entetes, cols, cles);

      let prenom = get('prenom', 'firstname', 'prenoms');
      let nom = get('nom', 'lastname', 'nomdefamille');
      const nomComplet = get('nomcomplet', 'fullname', 'membre');
      if (!prenom && !nom && nomComplet) {
        const morceaux = nomComplet.trim().split(/\s+/);
        prenom = morceaux[0] || '';
        nom = morceaux.slice(1).join(' ') || prenom;
      }

      const telBrut = get('telephone', 'tel', 'phone', 'whatsapp', 'numero', 'mobile');
      const telephone = this.normaliserTelephone(telBrut);
      const email = get('email', 'mail', 'courriel').toLowerCase();
      const role = this.normaliserRole(get('role', 'fonction', 'poste'));
      const partsBrut = get('nombreparts', 'parts', 'part', 'noms', 'nbparts');
      const nombreParts = this.normaliserNombre(partsBrut, 1);
      const ville = get('ville', 'city', 'quartier');
      const coTitulaireNom = get('cotitulaire', 'cotitulairenom', 'partageavec');

      const erreurs: string[] = [];
      if (!prenom && !nom) {
        erreurs.push('Nom ou prénom requis');
      }
      if (!telephone) {
        erreurs.push(`Téléphone invalide (${telBrut || 'vide'})`);
      }
      if (email && !/^[^\s@]+@[^\s@]+\.[^\s@]+$/.test(email)) {
        erreurs.push(`Email invalide (${email})`);
      }
      const doubleParts = Math.round(nombreParts * 2);
      if (
        !Number.isFinite(nombreParts) ||
        nombreParts < 0.5 ||
        nombreParts > 10 ||
        Math.abs(nombreParts * 2 - doubleParts) > 0.001
      ) {
        erreurs.push(`Parts invalides (${partsBrut}) — attendu 0.5 à 10 par pas de 0.5`);
      }

      return {
        ligneIndex,
        prenom: prenom || nom,
        nom: nom || prenom,
        telephone,
        email,
        role,
        nombreParts: Number(nombreParts.toFixed(2)),
        ville,
        coTitulaireNom,
        valide: erreurs.length === 0,
        erreurs,
      };
    });
  }

  private mapperPaiements(entetes: string[], lignes: string[][]): LignePaiementImport[] {
    return lignes.map((cols, i) => {
      const ligneIndex = i + 2;
      const get = (...cles: string[]): string => this.lireColonne(entetes, cols, cles);

      const telBrut = get('telephonemembre', 'telephone', 'tel', 'phone', 'membretel');
      const telephoneMembre = this.normaliserTelephone(telBrut);
      const caisse = this.normaliserCaisse(get('caisse', 'type', 'categorie', 'typecotisation'));
      const montantBrut = get('montantxaf', 'montant', 'somme', 'amount');
      const montantXaf = Math.round(this.normaliserNombre(montantBrut, 0));
      const modePaiement = this.normaliserModePaiement(get('modepaiement', 'mode', 'canal', 'moyen'));
      const datePaiement = this.normaliserDate(get('datepaiement', 'date', 'jour'));
      const statut = this.normaliserStatutPaiement(get('statut', 'etat', 'status'));
      const reference = get('reference', 'ref', 'recu', 'numrecu');
      const commentaire = get('commentaire', 'motif', 'note', 'observation', 'libelle');

      const erreurs: string[] = [];
      if (!telephoneMembre) {
        erreurs.push(`Téléphone membre invalide (${telBrut || 'vide'})`);
      }
      if (!Number.isFinite(montantXaf) || montantXaf < 100) {
        erreurs.push(`Montant XAF invalide (${montantBrut || '0'}) — minimum 100 XAF`);
      }

      return {
        ligneIndex,
        telephoneMembre,
        caisse,
        montantXaf,
        modePaiement,
        datePaiement,
        statut,
        reference,
        commentaire,
        valide: erreurs.length === 0,
        erreurs,
      };
    });
  }

  private mapperPrets(entetes: string[], lignes: string[][]): LignePretImport[] {
    return lignes.map((cols, i) => {
      const ligneIndex = i + 2;
      const get = (...cles: string[]): string => this.lireColonne(entetes, cols, cles);

      const telBrut = get('telephoneemprunteur', 'telephonemembre', 'telephone', 'tel', 'phone');
      const telephoneEmprunteur = this.normaliserTelephone(telBrut);
      const emprunteurNom = get('emprunteurnom', 'emprunteur', 'nomemprunteur', 'nom');
      const principalBrut = get('montantprincipalxaf', 'principal', 'montant', 'capital');
      const montantPrincipalXaf = Math.round(this.normaliserNombre(principalBrut, 0));
      const tauxInteretMensuel = this.normaliserNombre(
        get('tauxinteretmensuel', 'taux', 'interet', 'tauxmensuel'),
        5
      );
      const dureeMois = Math.round(this.normaliserNombre(get('dureemois', 'duree', 'mois'), 3));
      const montantDejaRembourseXaf = Math.round(
        this.normaliserNombre(
          get('montantdejaremboursexaf', 'dejarembourse', 'rembourse', 'montantrembourse'),
          0
        )
      );
      const garantNom = get('garantnom', 'garant', 'avaliste');
      const motif = get('motif', 'objet', 'description', 'commentaire');

      const erreurs: string[] = [];
      if (!telephoneEmprunteur) {
        erreurs.push(`Téléphone emprunteur invalide (${telBrut || 'vide'})`);
      }
      if (!Number.isFinite(montantPrincipalXaf) || montantPrincipalXaf < 1000) {
        erreurs.push(`Montant principal invalide (${principalBrut || '0'}) — minimum 1 000 XAF`);
      }
      if (dureeMois < 1 || dureeMois > 24) {
        erreurs.push(`Durée invalide (${dureeMois}) — 1 à 24 mois`);
      }
      if (tauxInteretMensuel < 0 || tauxInteretMensuel > 50) {
        erreurs.push(`Taux mensuel invalide (${tauxInteretMensuel}%)`);
      }

      return {
        ligneIndex,
        telephoneEmprunteur,
        emprunteurNom,
        montantPrincipalXaf,
        tauxInteretMensuel: Number(tauxInteretMensuel.toFixed(2)),
        dureeMois,
        montantDejaRembourseXaf: Math.max(0, montantDejaRembourseXaf),
        garantNom,
        motif,
        valide: erreurs.length === 0,
        erreurs,
      };
    });
  }

  // =========================================================================
  // UTILITAIRES DE NORMALISATION & GÉNÉRATION XLSX
  // =========================================================================

  private lireColonne(entetes: string[], cols: string[], cles: string[]): string {
    for (const cle of cles) {
      const idx = entetes.findIndex((h) => h === cle || h.includes(cle));
      if (idx >= 0 && cols[idx] !== undefined && cols[idx].trim().length > 0) {
        return cols[idx].trim();
      }
    }
    return '';
  }

  private normaliserCle(texte: string): string {
    return (texte || '')
      .normalize('NFD')
      .replace(/[\u0300-\u036f]/g, '')
      .toLowerCase()
      .replace(/[^a-z0-9]/g, '');
  }

  private normaliserRole(brut: string): RoleMembre {
    const k = this.normaliserCle(brut);
    if (k.includes('presid')) return 'PRESIDENT';
    if (k.includes('tresor')) return 'TRESORIER';
    if (k.includes('secret')) return 'SECRETAIRE';
    if (k.includes('audit') || k.includes('commiss')) return 'AUDITEUR';
    return 'MEMBRE';
  }

  private normaliserCaisse(brut: string): 'POT' | 'SECOURS' | 'RESERVE' | 'EVENEMENTIELLE' {
    const k = this.normaliserCle(brut);
    if (k.includes('secour') || k.includes('deces') || k.includes('solidar')) return 'SECOURS';
    if (k.includes('reserv') || k.includes('epargn') || k.includes('banqu')) return 'RESERVE';
    if (k.includes('evenem') || k.includes('event')) return 'EVENEMENTIELLE';
    return 'POT';
  }

  private normaliserModePaiement(
    brut: string
  ): 'CASH' | 'MTN_MOMO' | 'ORANGE_MONEY' | 'CARTE_BANCAIRE' {
    const k = this.normaliserCle(brut);
    if (k.includes('momo') || k.includes('mtn')) return 'MTN_MOMO';
    if (k.includes('orange') || k === 'om') return 'ORANGE_MONEY';
    if (k.includes('carte') || k.includes('stripe') || k.includes('virement')) return 'CARTE_BANCAIRE';
    return 'CASH';
  }

  private normaliserStatutPaiement(brut: string): 'PAYE' | 'EN_ATTENTE' {
    const k = this.normaliserCle(brut);
    if (k.includes('attent') || k.includes('impay') || k.includes('retard') || k === 'du') {
      return 'EN_ATTENTE';
    }
    return 'PAYE';
  }

  private normaliserNombre(brut: string, defaut: number): number {
    if (!brut) {
      return defaut;
    }
    const clean = brut
      .replace(/xaf|fcfa|%/gi, '')
      .replace(/\s+/g, '')
      .replace(',', '.');
    const parsed = Number.parseFloat(clean);
    return Number.isFinite(parsed) ? parsed : defaut;
  }

  private normaliserDate(brut: string): string {
    const today = new Date().toISOString().substring(0, 10);
    if (!brut) {
      return today;
    }
    const clean = brut.trim();
    if (/^\d{4}-\d{2}-\d{2}/.test(clean)) {
      return clean.substring(0, 10);
    }
    const frMatch = /^(\d{1,2})[/.-](\d{1,2})[/.-](\d{4})$/.exec(clean);
    if (frMatch) {
      const dd = frMatch[1].padStart(2, '0');
      const mm = frMatch[2].padStart(2, '0');
      return `${frMatch[3]}-${mm}-${dd}`;
    }
    // Numéro de série date Excel (base 1899-12-30)
    if (/^\d{5}(\.\d+)?$/.test(clean)) {
      const serial = Number.parseFloat(clean);
      const ms = Date.UTC(1899, 11, 30) + Math.floor(serial) * 86400000;
      return new Date(ms).toISOString().substring(0, 10);
    }
    return today;
  }

  private lireAttributXml(tag: string, nomAttr: string): string {
    const escaped = nomAttr.replace(/[.*+?^${}()|[\]\\]/g, '\\$&');
    const match = new RegExp(`\\b${escaped}="([^"]*)"`).exec(tag);
    return match ? match[1] : '';
  }

  private decoderEntitesXml(texte: string): string {
    return texte
      .replace(/&amp;/g, '&')
      .replace(/&lt;/g, '<')
      .replace(/&gt;/g, '>')
      .replace(/&quot;/g, '"')
      .replace(/&apos;/g, "'");
  }

  private echapperXml(texte: string): string {
    return texte
      .replace(/&/g, '&amp;')
      .replace(/</g, '&lt;')
      .replace(/>/g, '&gt;')
      .replace(/"/g, '&quot;')
      .replace(/'/g, '&apos;');
  }

  private colonneRefVersIndex(ref: string): number {
    const letters = ref.replace(/[0-9]/g, '').toUpperCase();
    let idx = 0;
    for (let i = 0; i < letters.length; i++) {
      idx = idx * 26 + (letters.charCodeAt(i) - 64);
    }
    return Math.max(0, idx - 1);
  }

  private indexVersColonne(idx: number): string {
    let n = idx + 1;
    let res = '';
    while (n > 0) {
      const rem = (n - 1) % 26;
      res = String.fromCharCode(65 + rem) + res;
      n = Math.floor((n - 1) / 26);
    }
    return res;
  }

  private construireArchiveXlsx(sheets: Array<{ name: string; rows: string[][] }>): Uint8Array {
    const files: Record<string, Uint8Array> = {};

    const contentTypesOverrides = sheets
      .map(
        (_, i) =>
          `<Override PartName="/xl/worksheets/sheet${i + 1}.xml" ContentType="application/vnd.openxmlformats-officedocument.spreadsheetml.worksheet+xml"/>`
      )
      .join('');

    files['[Content_Types].xml'] = strToU8(
      `<?xml version="1.0" encoding="UTF-8" standalone="yes"?>` +
        `<Types xmlns="http://schemas.openxmlformats.org/package/2006/content-types">` +
        `<Default Extension="rels" ContentType="application/vnd.openxmlformats-package.relationships+xml"/>` +
        `<Default Extension="xml" ContentType="application/xml"/>` +
        `<Override PartName="/xl/workbook.xml" ContentType="application/vnd.openxmlformats-officedocument.spreadsheetml.sheet.main+xml"/>` +
        `${contentTypesOverrides}` +
        `</Types>`
    );

    files['_rels/.rels'] = strToU8(
      `<?xml version="1.0" encoding="UTF-8" standalone="yes"?>` +
        `<Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships">` +
        `<Relationship Id="rId1" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/officeDocument" Target="xl/workbook.xml"/>` +
        `</Relationships>`
    );

    const wbSheets = sheets
      .map(
        (s, i) =>
          `<sheet name="${this.echapperXml(s.name)}" sheetId="${i + 1}" r:id="rId${i + 1}"/>`
      )
      .join('');

    files['xl/workbook.xml'] = strToU8(
      `<?xml version="1.0" encoding="UTF-8" standalone="yes"?>` +
        `<workbook xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main" ` +
        `xmlns:r="http://schemas.openxmlformats.org/officeDocument/2006/relationships">` +
        `<sheets>${wbSheets}</sheets></workbook>`
    );

    const wbRels = sheets
      .map(
        (_, i) =>
          `<Relationship Id="rId${i + 1}" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/worksheet" Target="worksheets/sheet${i + 1}.xml"/>`
      )
      .join('');

    files['xl/_rels/workbook.xml.rels'] = strToU8(
      `<?xml version="1.0" encoding="UTF-8" standalone="yes"?>` +
        `<Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships">${wbRels}</Relationships>`
    );

    sheets.forEach((sheet, sheetIdx) => {
      const rowsXml = sheet.rows
        .map((row, rIdx) => {
          const cellsXml = row
            .map((val, cIdx) => {
              const ref = `${this.indexVersColonne(cIdx)}${rIdx + 1}`;
              return `<c r="${ref}" t="inlineStr"><is><t>${this.echapperXml(val)}</t></is></c>`;
            })
            .join('');
          return `<row r="${rIdx + 1}">${cellsXml}</row>`;
        })
        .join('');

      files[`xl/worksheets/sheet${sheetIdx + 1}.xml`] = strToU8(
        `<?xml version="1.0" encoding="UTF-8" standalone="yes"?>` +
          `<worksheet xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main">` +
          `<sheetData>${rowsXml}</sheetData></worksheet>`
      );
    });

    return zipSync(files);
  }

  private declencherTelechargementBlob(blob: Blob, filename: string): void {
    const objectUrl = URL.createObjectURL(blob);
    const link = document.createElement('a');
    link.href = objectUrl;
    link.download = filename;
    document.body.appendChild(link);
    link.click();
    document.body.removeChild(link);
    setTimeout(() => URL.revokeObjectURL(objectUrl), 2000);
  }
}
