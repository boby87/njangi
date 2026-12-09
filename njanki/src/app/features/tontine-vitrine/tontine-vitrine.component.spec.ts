import { TestBed } from '@angular/core/testing';
import { ActivatedRoute, convertToParamMap, provideRouter } from '@angular/router';
import { provideHttpClient } from '@angular/common/http';
import { of } from 'rxjs';
import { VitrineService, VitrineGroupe } from '@core/services/vitrine.service';
import { TontineVitrineComponent } from './tontine-vitrine.component';

const MOCK_VITRINE: VitrineGroupe = {
  groupeId: 'grp-test',
  slug: 'solidarite-douala-demo',
  nom: 'Solidarité Douala',
  description: 'Tontine fraternelle',
  logoUrl: null,
  typeSiege: 'ROTATIF',
  frequenceReunion: 'MENSUELLE',
  codeInvitation: 'NJG-TEST-0001',
  nombreMembresActifs: 12,
  estMembre: true,
  peutPublier: true,
  activites: [
    {
      id: 'act-1',
      groupeId: 'grp-test',
      titre: 'Sortie Kribi',
      description: 'Journée détente',
      categorie: 'SORTIE',
      dateEvenement: '2026-12-01',
      lieu: 'Kribi',
      visibilite: 'PUBLIC',
      videoExterneUrl: null,
      auteurNom: 'Jean-Paul Mbarga',
      createdAt: '2026-12-01T10:00:00',
      medias: [],
    },
    {
      id: 'act-2',
      groupeId: 'grp-test',
      titre: 'Séance #4',
      description: 'Assemblée mensuelle',
      categorie: 'SEANCE',
      dateEvenement: '2026-12-05',
      lieu: 'Douala',
      visibilite: 'MEMBRES',
      videoExterneUrl: null,
      auteurNom: 'Jean-Paul Mbarga',
      createdAt: '2026-12-05T18:00:00',
      medias: [],
    },
  ],
};

describe('TontineVitrineComponent', () => {
  beforeEach(() => {
    TestBed.configureTestingModule({
      imports: [TontineVitrineComponent],
      providers: [
        provideRouter([]),
        provideHttpClient(),
        {
          provide: ActivatedRoute,
          useValue: { paramMap: of(convertToParamMap({ slug: 'solidarite-douala-demo' })) },
        },
        {
          provide: VitrineService,
          useValue: {
            obtenirVitrine: () => of(MOCK_VITRINE),
            publierActiviteAvecMedias: () => of(MOCK_VITRINE.activites[0]),
            supprimerActivite: () => of(true),
          },
        },
      ],
    });
  });

  it('filtre les activites par categorie et valide le formulaire de publication photo/video (F-30)', () => {
    const fixture = TestBed.createComponent(TontineVitrineComponent);
    fixture.detectChanges();

    const comp = fixture.componentInstance;
    expect(comp.vitrine()).not.toBeNull();
    expect(comp.activitesFiltrees().length).toBe(2);

    comp.choisirFiltre('SORTIE');
    expect(comp.activitesFiltrees().length).toBe(1);
    expect(comp.activitesFiltrees()[0].categorie).toBe('SORTIE');

    comp.choisirFiltre('TOUTES');
    expect(comp.isFormValid()).toBe(false);

    comp.titre.set('Sortie annuelle Kribi');
    comp.dateEvenement.set('2026-12-15');
    expect(comp.isFormValid()).toBe(true);

    // Rejette un fichier non photo/vidéo
    const badFile = new File(['abc'], 'script.exe', { type: 'application/octet-stream' });
    comp.onFichiersSelected({ target: { files: [badFile], value: '' } } as unknown as Event);
    expect(comp.fichiersSelectionnes().length).toBe(0);
    expect(comp.erreurPublication().length).toBeGreaterThan(0);

    // Accepte photo JPEG + vidéo MP4
    const photo = new File(['jpg'], 'photo.jpg', { type: 'image/jpeg' });
    const video = new File(['mp4'], 'clip.mp4', { type: 'video/mp4' });
    comp.onFichiersSelected({ target: { files: [photo, video], value: '' } } as unknown as Event);
    expect(comp.fichiersSelectionnes().length).toBe(2);
  });
});
