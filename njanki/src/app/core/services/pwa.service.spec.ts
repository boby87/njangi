import { TestBed } from '@angular/core/testing';
import { PwaService } from './pwa.service';

describe('PwaService', () => {
  beforeEach(() => {
    TestBed.configureTestingModule({});
  });

  it('initialise l etat reseau et masque la banniere d installation quand fermee', () => {
    const service = TestBed.inject(PwaService);
    expect(typeof service.estEnLigne()).toBe('boolean');
    expect(service.miseAJourDisponible()).toBe(false);

    service.peutInstaller.set(true);
    service.estInstalle.set(false);
    expect(service.afficherBanniereInstallation()).toBe(true);

    service.masquerBanniereInstallation();
    expect(service.afficherBanniereInstallation()).toBe(false);
  });
});
