import { TestBed } from '@angular/core/testing';
import { provideRouter } from '@angular/router';
import { provideHttpClient } from '@angular/common/http';
import { GroupeCreateComponent } from './groupe-create.component';

describe('GroupeCreateComponent', () => {
  beforeEach(() => {
    TestBed.configureTestingModule({
      imports: [GroupeCreateComponent],
      providers: [provideRouter([]), provideHttpClient()],
    });
  });

  it('valide le formulaire de creation et accepte logo, statuts et reglement interieur PDF', () => {
    const fixture = TestBed.createComponent(GroupeCreateComponent);
    fixture.detectChanges();

    const comp = fixture.componentInstance;
    expect(comp.isValid()).toBe(false);

    comp.onNomInput('Njangi Fraternité Douala');
    comp.onDescriptionInput('Tontine mensuelle avec caisse de secours et épargne');
    expect(comp.isValid()).toBe(true);

    // Rejette un document non-PDF
    const fakeTxt = new File(['hello'], 'statuts.txt', { type: 'text/plain' });
    comp.onDocumentPdfSelected('statuts', { target: { files: [fakeTxt], value: '' } } as unknown as Event);
    expect(comp.statutsPdfFichier()).toBeNull();
    expect(comp.erreurFichier().length).toBeGreaterThan(0);

    // Accepte les PDF valides pour statuts et règlement intérieur
    const pdfStatuts = new File(['%PDF-1.4 statuts'], 'statuts.pdf', { type: 'application/pdf' });
    const pdfReglement = new File(['%PDF-1.4 reglement'], 'reglement.pdf', { type: 'application/pdf' });
    comp.onDocumentPdfSelected('statuts', { target: { files: [pdfStatuts], value: '' } } as unknown as Event);
    comp.onDocumentPdfSelected('reglement', { target: { files: [pdfReglement], value: '' } } as unknown as Event);

    expect(comp.statutsPdfFichier()?.name).toBe('statuts.pdf');
    expect(comp.reglementPdfFichier()?.name).toBe('reglement.pdf');
    expect(comp.erreurFichier()).toBe('');

    comp.retirerDocumentPdf('statuts');
    expect(comp.statutsPdfFichier()).toBeNull();
  });
});
