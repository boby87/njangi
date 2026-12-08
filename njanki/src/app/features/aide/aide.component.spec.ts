import { TestBed } from '@angular/core/testing';
import { provideRouter } from '@angular/router';
import { provideHttpClient } from '@angular/common/http';
import { AideComponent } from './aide.component';

describe('AideComponent', () => {
  beforeEach(async () => {
    await TestBed.configureTestingModule({
      imports: [AideComponent],
      providers: [provideRouter([]), provideHttpClient()],
    }).compileComponents();
  });

  it('renders the 4-step pilot guide and filters role cards reactively', () => {
    const fixture = TestBed.createComponent(AideComponent);
    fixture.detectChanges();

    const comp = fixture.componentInstance;
    expect(comp.cartesVisibles().length).toBe(5);

    comp.choisirRole('TRESORIER');
    fixture.detectChanges();
    expect(comp.cartesVisibles().length).toBe(1);
    expect(comp.cartesVisibles()[0].role).toBe('TRESORIER');

    comp.basculerFaq('cash-proof');
    expect(comp.faqOuverteId()).toBe('cash-proof');
  });
});
