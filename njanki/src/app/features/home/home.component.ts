import { ChangeDetectionStrategy, Component, computed, inject, signal } from '@angular/core';
import { CommonModule } from '@angular/common';
import { Router, RouterLink } from '@angular/router';
import { AuthService } from '@core/services/auth.service';
import { I18nService } from '@core/services/i18n.service';
import { ThemeService } from '@core/services/theme.service';
import { BrandLogoComponent } from '@shared/ui/brand-logo/brand-logo.component';

interface MembrePreview {
  readonly nom: string;
  readonly ville: string;
  readonly role: string;
  readonly roleEn: string;
  readonly statut: 'PAYE' | 'EN_ATTENTE';
  readonly canal: 'MTN MoMo' | 'Orange Money' | 'Cash + Reçu';
}

interface TontineScenario {
  readonly id: string;
  readonly nom: string;
  readonly nomEn: string;
  readonly siege: string;
  readonly siegeEn: string;
  readonly cotisationXaf: number;
  readonly secoursXaf: number;
  readonly nbMembres: number;
  readonly membres: readonly MembrePreview[];
}

type RoleShowcaseKey = 'PRESIDENT' | 'TRESORIER' | 'SECRETAIRE' | 'CREATEUR' | 'MEMBRE';

interface RoleShowcase {
  readonly key: RoleShowcaseKey;
  readonly labelFr: string;
  readonly labelEn: string;
  readonly badgeClass: string;
  readonly titleFr: string;
  readonly titleEn: string;
  readonly descFr: string;
  readonly descEn: string;
  readonly pointsFr: readonly string[];
  readonly pointsEn: readonly string[];
}

const SCENARIOS: readonly TontineScenario[] = [
  {
    id: 'douala',
    nom: 'Solidarité Douala Akwa',
    nomEn: 'Douala Akwa Solidarity',
    siege: 'Siège Rotatif · Dimanche 15h',
    siegeEn: 'Rotating Venue · Sunday 3 PM',
    cotisationXaf: 25000,
    secoursXaf: 5000,
    nbMembres: 12,
    membres: [
      { nom: 'Jean-Paul Mbarga', ville: 'Douala', role: 'Président', roleEn: 'President', statut: 'PAYE', canal: 'MTN MoMo' },
      { nom: 'Clarisse Nkomo', ville: 'Douala', role: 'Trésorière', roleEn: 'Treasurer', statut: 'PAYE', canal: 'Orange Money' },
      { nom: 'Alain Fotso', ville: 'Yaoundé', role: 'Secrétaire', roleEn: 'Secretary', statut: 'PAYE', canal: 'Cash + Reçu' },
      { nom: 'Mireille Tchoupo', ville: 'Douala', role: 'Membre', roleEn: 'Member', statut: 'EN_ATTENTE', canal: 'MTN MoMo' },
    ],
  },
  {
    id: 'diaspora',
    nom: 'Njangi Diaspora & Pays',
    nomEn: 'Diaspora & Homeland Njangi',
    siege: 'Siège Fixe + Visio · 1er Samedi',
    siegeEn: 'Fixed Venue + Video · 1st Saturday',
    cotisationXaf: 100000,
    secoursXaf: 15000,
    nbMembres: 15,
    membres: [
      { nom: 'Dr. Serge Kamga', ville: 'Paris', role: 'Président', roleEn: 'President', statut: 'PAYE', canal: 'Orange Money' },
      { nom: 'Nadège Eyinga', ville: 'Yaoundé', role: 'Trésorière', roleEn: 'Treasurer', statut: 'PAYE', canal: 'MTN MoMo' },
      { nom: 'Patrick Ndjock', ville: 'Montréal', role: 'Membre', roleEn: 'Member', statut: 'PAYE', canal: 'Orange Money' },
      { nom: 'Sandrine Bella', ville: 'Douala', role: 'Secrétaire', roleEn: 'Secretary', statut: 'PAYE', canal: 'Cash + Reçu' },
    ],
  },
  {
    id: 'entrepreneurs',
    nom: 'Cercle Entrepreneurs 237',
    nomEn: '237 Founders Circle',
    siege: 'Siège Rotatif · Mensuel',
    siegeEn: 'Rotating Venue · Monthly',
    cotisationXaf: 50000,
    secoursXaf: 10000,
    nbMembres: 20,
    membres: [
      { nom: 'Eric Wamba', ville: 'Bafoussam', role: 'Président', roleEn: 'President', statut: 'PAYE', canal: 'MTN MoMo' },
      { nom: 'Yvette Mballa', ville: 'Douala', role: 'Trésorière', roleEn: 'Treasurer', statut: 'PAYE', canal: 'Cash + Reçu' },
      { nom: 'Christian Atangana', ville: 'Yaoundé', role: 'Membre', roleEn: 'Member', statut: 'PAYE', canal: 'Orange Money' },
      { nom: 'Fabrice Ngono', ville: 'Kribi', role: 'Membre', roleEn: 'Member', statut: 'EN_ATTENTE', canal: 'MTN MoMo' },
    ],
  },
];

const ROLE_SHOWCASES: readonly RoleShowcase[] = [
  {
    key: 'PRESIDENT',
    labelFr: 'Président',
    labelEn: 'President',
    badgeClass: 'bg-amber-500/15 text-amber-300 border-amber-500/35',
    titleFr: 'Conduite des séances & discipline communautaire',
    titleEn: 'Meeting leadership & community discipline',
    descFr: 'Pilote l’ordre du jour, supervise les sanctions et veille au respect du règlement intérieur.',
    descEn: 'Leads meeting agendas, oversees disciplinary rules, and upholds group bylaws.',
    pointsFr: [
      'Ouverture et clôture des séances avec vérification automatique du quorum',
      'Application transparente des barèmes de pénalités (retard, absence)',
      'Tirage au sort cryptographique (SecureRandom) et validation des échanges de tours',
    ],
    pointsEn: [
      'Open and close meetings with automatic quorum verification',
      'Transparent penalty schedules for late payments or absences',
      'Cryptographic pot draw (SecureRandom) and turn swap validation',
    ],
  },
  {
    key: 'TRESORIER',
    labelFr: 'Trésorier',
    labelEn: 'Treasurer',
    badgeClass: 'bg-emerald-500/15 text-emerald-300 border-emerald-500/35',
    titleFr: 'Encaissements certifiés, reçus PDF & décaissement 2FA',
    titleEn: 'Certified collections, PDF receipts & 2FA disbursement',
    descFr: 'Gère la caisse en toute traçabilité : chaque franc CFA encaissé ou versé laisse une preuve immuable.',
    descEn: 'Manages treasury with full traceability: every XAF collected or disbursed leaves an immutable record.',
    pointsFr: [
      'Validation Cash avec photo/PDF du reçu signé obligatoire + reçu numérique SHA-256',
      'Suivi temps réel MTN MoMo / Orange Money avec clé d’idempotence anti-doublon',
      'Décaissement du pot protégé par code OTP 2FA et accusé de réception du bénéficiaire',
    ],
    pointsEn: [
      'Cash validation with mandatory signed receipt upload + SHA-256 digital PDF receipt',
      'Real-time MTN MoMo / Orange Money tracking with idempotency keys',
      'Pot disbursement protected by 2FA OTP and beneficiary receipt acknowledgment',
    ],
  },
  {
    key: 'SECRETAIRE',
    labelFr: 'Secrétaire',
    labelEn: 'Secretary',
    badgeClass: 'bg-sky-500/15 text-sky-300 border-sky-500/35',
    titleFr: 'Émargement des présences & Procès-Verbaux PDF officiels',
    titleEn: 'Attendance roll-call & official PDF minutes',
    descFr: 'Consigne chaque décision de séance et génère des comptes-rendus professionnels en un clic.',
    descEn: 'Records every meeting decision and generates official PDF minutes in one click.',
    pointsFr: [
      'Feuille de présence live (Présent, Retard, Excusé, Absent)',
      'Rédaction structurée des décisions et génération PDF archivée',
      'Convocations automatiques par email et notifications In-App',
    ],
    pointsEn: [
      'Live attendance roll-call (Present, Late, Excused, Absent)',
      'Structured decision minutes with archived PDF export',
      'Automated email convocations and in-app notifications',
    ],
  },
  {
    key: 'CREATEUR',
    labelFr: 'Créateur',
    labelEn: 'Creator',
    badgeClass: 'bg-purple-500/15 text-purple-300 border-purple-500/35',
    titleFr: 'Mise en route rapide puis gouvernance démocratique',
    titleEn: 'Fast onboarding followed by democratic governance',
    descFr: 'Configure le groupe, invite les membres via WhatsApp, puis passe le relais au premier bureau élu.',
    descEn: 'Configures the group, invites members via WhatsApp, then hands over to the elected board.',
    pointsFr: [
      'Paramétrage du siège (Fixe ou Rotatif), fréquence, cotisations et pénalités',
      'Lien et code d’invitation partageables en un clic (/rejoindre/:code)',
      'Rétrogradation automatique en Membre simple dès l’élection du 1er bureau',
    ],
    pointsEn: [
      'Configure venue (Fixed or Rotating), frequency, funds and penalty rules',
      'One-click shareable WhatsApp invitation link & code (/rejoindre/:code)',
      'Automatic transition to regular Member once the first board is elected',
    ],
  },
  {
    key: 'MEMBRE',
    labelFr: 'Membre',
    labelEn: 'Member',
    badgeClass: 'bg-slate-700/60 text-slate-200 border-slate-600',
    titleFr: 'Visibilité totale sur son tour de pot & ses cotisations',
    titleEn: 'Full visibility on pot turn & personal contributions',
    descFr: 'Consulte en toute transparence l’état de la caisse, ses reçus PDF et son rang de passage.',
    descEn: 'Tracks treasury health, personal PDF receipts and pot turn rank with complete transparency.',
    pointsFr: [
      'Tableau de bord clair : prochain tour de pot, solde caisse et historique certifié',
      'Téléchargement des reçus PDF SHA-256 et accusé de réception lors du versement',
      'Contrôle RGPD complet depuis Mon Profil (export JSON & droit à l’oubli)',
    ],
    pointsEn: [
      'Clear dashboard: next pot turn, treasury balance and verified ledger history',
      'Download SHA-256 PDF receipts and acknowledge pot payouts',
      'Full GDPR control from My Profile (JSON export & right to erasure)',
    ],
  },
];

@Component({
  selector: 'app-home',
  standalone: true,
  imports: [CommonModule, RouterLink, BrandLogoComponent],
  templateUrl: './home.component.html',
  styleUrl: './home.component.scss',
  changeDetection: ChangeDetectionStrategy.OnPush,
})
export class HomeComponent {
  readonly authService = inject(AuthService);
  readonly i18n = inject(I18nService);
  readonly themeService = inject(ThemeService);
  private readonly router = inject(Router);

  readonly scenarios = SCENARIOS;
  readonly roleShowcases = ROLE_SHOWCASES;

  readonly estConnecte = this.authService.estConnecte;

  // Aperçu interactif du Hero (Signals purs)
  readonly scenarioIndex = signal<number>(0);
  readonly tourActuel = signal<number>(1);
  readonly roleActifKey = signal<RoleShowcaseKey>('TRESORIER');

  // Signal Form rapide « Rejoindre une tontine par code »
  readonly codeInvitation = signal<string>('');
  readonly codeValide = computed<boolean>(() => this.codeInvitation().trim().length >= 4);

  readonly scenarioActif = computed<TontineScenario>(
    () => this.scenarios[this.scenarioIndex()] ?? this.scenarios[0]
  );

  readonly potTotalXaf = computed<number>(() => {
    const sc = this.scenarioActif();
    return sc.cotisationXaf * sc.nbMembres;
  });

  readonly caisseSecoursXaf = computed<number>(() => {
    const sc = this.scenarioActif();
    return sc.secoursXaf * sc.nbMembres * this.tourActuel();
  });

  readonly beneficiaireActif = computed<MembrePreview>(() => {
    const membres = this.scenarioActif().membres;
    const idx = (this.tourActuel() - 1) % membres.length;
    return membres[idx];
  });

  readonly progressionCollectePct = computed<number>(() => {
    const membres = this.scenarioActif().membres;
    const payes = membres.filter((m) => m.statut === 'PAYE').length;
    return Math.round((payes / membres.length) * 100);
  });

  readonly montantCollecteActuelXaf = computed<number>(() => {
    return Math.round((this.potTotalXaf() * this.progressionCollectePct()) / 100);
  });

  readonly roleShowcaseActif = computed<RoleShowcase>(
    () => this.roleShowcases.find((r) => r.key === this.roleActifKey()) ?? this.roleShowcases[0]
  );

  choisirScenario(index: number): void {
    this.scenarioIndex.set(index);
    this.tourActuel.set(1);
  }

  simulerTourSuivant(): void {
    const maxTours = this.scenarioActif().nbMembres;
    this.tourActuel.update((t) => (t >= maxTours ? 1 : t + 1));
  }

  choisirRole(key: RoleShowcaseKey): void {
    this.roleActifKey.set(key);
  }

  onCodeInvitationInput(event: Event): void {
    const value = (event.target as HTMLInputElement | null)?.value ?? '';
    this.codeInvitation.set(value.toUpperCase());
  }

  rejoindreParCode(event: Event): void {
    event.preventDefault();
    const code = this.codeInvitation().trim().toUpperCase();
    if (code.length < 4) {
      return;
    }
    this.router.navigate(['/rejoindre', code]);
  }

  formatXaf(montant: number): string {
    return `${montant.toLocaleString('fr-FR')} XAF`;
  }
}
