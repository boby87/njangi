import { TestBed } from '@angular/core/testing';
import { provideHttpClient } from '@angular/common/http';
import { provideRouter } from '@angular/router';
import { AuthService } from './auth.service';
import { ExcelImportService } from './excel-import.service';

describe('ExcelImportService', () => {
  let service: ExcelImportService;
  let authService: AuthService;

  beforeEach(() => {
    TestBed.configureTestingModule({
      providers: [
        provideHttpClient(),
        provideRouter([{ path: 'dashboard', redirectTo: '' }]),
      ],
    });
    service = TestBed.inject(ExcelImportService);
    authService = TestBed.inject(AuthService);
  });

  it('genere un vrai classeur Excel (.xlsx) 3 onglets et le relit fidelement sans perte', () => {
    const bytes = service.genererModeleXlsxBytes();
    const buffer = bytes.buffer.slice(bytes.byteOffset, bytes.byteOffset + bytes.byteLength) as ArrayBuffer;

    const classeur = service.analyserBuffer(buffer, 'reprise-association.xlsx');

    expect(classeur.format).toBe('XLSX');
    expect(classeur.feuillesDetectees).toEqual(['Membres', 'Paiements', 'Prets']);
    expect(classeur.membres.length).toBe(4);
    expect(classeur.membres.every((m) => m.valide)).toBe(true);
    // Vérifie la normalisation d'un numéro camerounais 9 chiffres -> +237
    expect(classeur.membres[2].telephone).toBe('+237655889900');
    expect(classeur.membres[3].nombreParts).toBe(0.5);

    expect(classeur.paiements.length).toBe(4);
    expect(classeur.paiements.every((p) => p.valide)).toBe(true);
    expect(classeur.paiements[0].montantXaf).toBe(50000);
    expect(classeur.paiements[2].caisse).toBe('SECOURS');

    expect(classeur.prets.length).toBe(1);
    expect(classeur.prets[0].valide).toBe(true);
    expect(classeur.prets[0].montantPrincipalXaf).toBe(200000);
    expect(classeur.prets[0].montantDejaRembourseXaf).toBe(60000);
  });

  it('valide un fichier CSV francophone (point-virgule) et detecte les erreurs ligne par ligne', () => {
    const csv = [
      'prenom;nom;telephone;email;role;nombre_parts;ville',
      'Paul;Mbarga;699001122;paul@njangi.cm;TRESORIER;2;Douala',
      'Invalide;SansTel;123;bad-email;MEMBRE;1.3;Yaounde',
    ].join('\n');

    const classeur = service.analyserTexteCsv(csv, 'membres.csv');
    expect(classeur.format).toBe('CSV');
    expect(classeur.membres.length).toBe(2);
    expect(classeur.membres[0].valide).toBe(true);
    expect(classeur.membres[0].telephone).toBe('+237699001122');
    expect(classeur.membres[0].role).toBe('TRESORIER');

    expect(classeur.membres[1].valide).toBe(false);
    expect(classeur.membres[1].erreurs.length).toBeGreaterThanOrEqual(2);
  });

  it('execute un import complet en mode demo et retourne le bilan consolide', () => {
    authService.connexionDemo();
    const bytes = service.genererModeleXlsxBytes();
    const buffer = bytes.buffer.slice(bytes.byteOffset, bytes.byteOffset + bytes.byteLength) as ArrayBuffer;
    const classeur = service.analyserBuffer(buffer, 'reprise.xlsx');

    let bilanRecu = false;
    service.executerImportComplet('grp-demo', 'ses-1', classeur, []).subscribe((bilan) => {
      bilanRecu = true;
      expect(bilan.succes).toBe(true);
      expect(bilan.membresCrees).toBe(4);
      expect(bilan.paiementsImportes).toBe(4);
      expect(bilan.pretsImportes).toBe(1);
      expect(bilan.montantTotalReprisXaf).toBe(180000);
    });
    expect(bilanRecu).toBe(true);
  });
});
