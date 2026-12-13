import { TestBed } from '@angular/core/testing';
import { QrCodeService } from './qr-code.service';

describe('QrCodeService (F-37 — QR Codes natifs locaux sans appel externe)', () => {
  let service: QrCodeService;

  beforeEach(() => {
    TestBed.configureTestingModule({});
    service = TestBed.inject(QrCodeService);
  });

  it('genere de facon synchrone une matrice QR SVG valide pour un lien d invitation', () => {
    const mat = service.genererMatriceSvg('https://njangi.kopsdev.com/rejoindre/NJG-ELITE26', 4);
    expect(mat).not.toBeNull();
    expect(mat!.size).toBeGreaterThanOrEqual(21);
    expect(mat!.viewBoxSize).toBe(mat!.size + 8);
    expect(mat!.pathD).toContain('M');
    expect(mat!.pathD).toContain('h1v1h-1z');
  });

  it('retourne null pour une chaine vide', () => {
    expect(service.genererMatriceSvg('   ')).toBeNull();
  });
});
