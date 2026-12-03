import { TestBed } from '@angular/core/testing';
import { provideRouter } from '@angular/router';
import { provideHttpClient } from '@angular/common/http';
import { provideHttpClientTesting } from '@angular/common/http/testing';
import { HomeComponent } from './home.component';

describe('HomeComponent', () => {
  beforeEach(() => {
    TestBed.configureTestingModule({
      imports: [HomeComponent],
      providers: [provideRouter([]), provideHttpClient(), provideHttpClientTesting()],
    });
  });

  it('renders the hero and calculates rotating pot total in XAF', () => {
    const fixture = TestBed.createComponent(HomeComponent);
    fixture.detectChanges();
    const cmp = fixture.componentInstance;

    expect(cmp.potTotalXaf()).toBe(300000); // 25 000 * 12
    expect(cmp.tourActuel()).toBe(1);

    cmp.simulerTourSuivant();
    expect(cmp.tourActuel()).toBe(2);

    cmp.choisirScenario(1);
    expect(cmp.potTotalXaf()).toBe(1500000); // 100 000 * 15
    expect(cmp.tourActuel()).toBe(1);
  });

  it('validates invitation code length via Signal Form', () => {
    const fixture = TestBed.createComponent(HomeComponent);
    const cmp = fixture.componentInstance;

    expect(cmp.codeValide()).toBe(false);
    cmp.codeInvitation.set('NJG-AKWA');
    expect(cmp.codeValide()).toBe(true);
  });
});
