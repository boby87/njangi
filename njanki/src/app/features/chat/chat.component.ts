import {
  ChangeDetectionStrategy,
  Component,
  DestroyRef,
  PLATFORM_ID,
  computed,
  effect,
  inject,
  signal,
} from '@angular/core';
import { CommonModule, isPlatformBrowser } from '@angular/common';
import { RouterLink } from '@angular/router';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
import { EMPTY, catchError, distinctUntilChanged, fromEvent, map, merge, of, startWith, switchMap, timer } from 'rxjs';
import { AuthService } from '@core/services/auth.service';
import { ChatService, MessageGroupeItem, TypeMessageGroupe } from '@core/services/chat.service';
import { I18nService } from '@core/services/i18n.service';
import { TontineStateService } from '@core/services/tontine-state.service';
import { RoleBadgeComponent } from '@shared/ui/role-badge/role-badge.component';

type FiltreChat = 'TOUS' | 'ANNONCE' | 'DOCUMENT';

@Component({
  selector: 'app-chat',
  standalone: true,
  imports: [CommonModule, RouterLink, RoleBadgeComponent],
  templateUrl: './chat.component.html',
  styleUrl: './chat.component.scss',
  changeDetection: ChangeDetectionStrategy.OnPush,
})
export class ChatComponent {
  readonly tontineService = inject(TontineStateService);
  readonly authService = inject(AuthService);
  readonly i18n = inject(I18nService);
  private readonly chatService = inject(ChatService);
  private readonly destroyRef = inject(DestroyRef);
  private readonly platformId = inject(PLATFORM_ID);

  readonly hasGroupes = this.tontineService.hasGroupes;
  readonly groupeActif = this.tontineService.groupeActif;
  readonly roleActif = this.tontineService.roleActif;
  readonly utilisateur = this.authService.utilisateur;

  readonly messages = signal<MessageGroupeItem[]>([]);
  readonly chargement = signal<boolean>(false);
  readonly envoiEnCours = signal<boolean>(false);
  readonly erreur = signal<string>('');
  readonly filtre = signal<FiltreChat>('TOUS');

  // Signal Form pur pour la rédaction d'un message / annonce / document
  readonly contenu = signal<string>('');
  readonly modeAnnonce = signal<boolean>(false);
  readonly epinglerDirect = signal<boolean>(false);
  readonly afficherDocument = signal<boolean>(false);
  readonly pieceJointeNom = signal<string>('');
  readonly pieceJointeUrl = signal<string>('');

  readonly peutPublierAnnonce = computed<boolean>(() => {
    const r = this.roleActif();
    return r === 'PRESIDENT' || r === 'CREATEUR' || r === 'TRESORIER' || r === 'SECRETAIRE';
  });

  readonly peutEpingler = computed<boolean>(() => {
    const r = this.roleActif();
    return r === 'PRESIDENT' || r === 'CREATEUR' || r === 'SECRETAIRE';
  });

  readonly annoncesEpinglees = computed<MessageGroupeItem[]>(() =>
    this.messages().filter((m) => m.estEpingle)
  );

  readonly messagesFiltres = computed<MessageGroupeItem[]>(() => {
    const f = this.filtre();
    const all = this.messages();
    if (f === 'ANNONCE') {
      return all.filter((m) => m.typeMessage === 'ANNONCE' || m.estEpingle);
    }
    if (f === 'DOCUMENT') {
      return all.filter((m) => m.typeMessage === 'DOCUMENT' || Boolean(m.pieceJointeUrl));
    }
    return all;
  });

  readonly formulaireValide = computed<boolean>(() => {
    const textOk = this.contenu().trim().length > 0 && this.contenu().trim().length <= 2000;
    const url = this.pieceJointeUrl().trim();
    const urlOk =
      url.length === 0 ||
      url.startsWith('https://') ||
      url.startsWith('http://') ||
      url.startsWith('/api/') ||
      url.startsWith('/');
    return textOk && urlOk;
  });

  constructor() {
    effect(() => {
      const grp = this.groupeActif();
      if (grp?.id) {
        this.chargerHistorique(grp.id);
      } else {
        this.messages.set([]);
      }
    });

    // Synchronisation incrémentale économique en data 3G & batterie :
    // se met en pause automatiquement si l'onglet est caché ou hors-ligne, et rattrape immédiatement au retour.
    if (isPlatformBrowser(this.platformId)) {
      merge(
        fromEvent(document, 'visibilitychange'),
        fromEvent(window, 'online'),
        fromEvent(window, 'offline')
      )
        .pipe(
          startWith(null),
          map(() => !document.hidden && navigator.onLine),
          distinctUntilChanged(),
          switchMap((actif, idx) => (actif ? timer(idx === 0 ? 5000 : 0, 5000) : EMPTY)),
          switchMap(() => {
            const grpId = this.groupeActif()?.id;
            if (!grpId) {
              return of([]);
            }
            const list = this.messages();
            const dernier = list.length > 0 ? list[list.length - 1].createdAt : undefined;
            return this.chatService.listerMessages(grpId, dernier).pipe(catchError(() => of([])));
          }),
          takeUntilDestroyed(this.destroyRef)
        )
        .subscribe((nouveaux) => {
          if (nouveaux.length > 0) {
            this.fusionnerMessages(nouveaux);
          }
        });
    }
  }

  private chargerHistorique(groupeId: string): void {
    this.chargement.set(true);
    this.erreur.set('');

    this.chatService
      .listerMessages(groupeId)
      .pipe(
        catchError(() => {
          this.erreur.set("Impossible de charger les messages du groupe pour le moment.");
          return of([]);
        }),
        takeUntilDestroyed(this.destroyRef)
      )
      .subscribe((items) => {
        this.messages.set(items);
        this.chargement.set(false);
      });
  }

  onContenuInput(event: Event): void {
    this.contenu.set((event.target as HTMLTextAreaElement | null)?.value ?? '');
    this.erreur.set('');
  }

  onPieceJointeNomInput(event: Event): void {
    this.pieceJointeNom.set((event.target as HTMLInputElement | null)?.value ?? '');
  }

  onPieceJointeUrlInput(event: Event): void {
    this.pieceJointeUrl.set((event.target as HTMLInputElement | null)?.value ?? '');
    this.erreur.set('');
  }

  toggleModeAnnonce(): void {
    this.modeAnnonce.update((v) => !v);
    if (!this.modeAnnonce()) {
      this.epinglerDirect.set(false);
    }
  }

  toggleEpinglerDirect(): void {
    this.epinglerDirect.update((v) => !v);
  }

  toggleDocument(): void {
    this.afficherDocument.update((v) => !v);
    if (!this.afficherDocument()) {
      this.pieceJointeNom.set('');
      this.pieceJointeUrl.set('');
    }
  }

  choisirFiltre(f: FiltreChat): void {
    this.filtre.set(f);
  }

  envoyer(event: Event): void {
    event.preventDefault();
    const grpId = this.groupeActif()?.id;
    if (!grpId || !this.formulaireValide() || this.envoiEnCours()) {
      return;
    }

    const u = this.utilisateur();
    const nomComplet = `${u.prenom || ''} ${u.nom || ''}`.trim() || u.email || 'Membre Njangi';
    const urlDoc = this.pieceJointeUrl().trim();
    const type: TypeMessageGroupe = this.modeAnnonce()
      ? 'ANNONCE'
      : urlDoc.length > 0
        ? 'DOCUMENT'
        : 'TEXTE';

    this.envoiEnCours.set(true);
    this.erreur.set('');

    this.chatService
      .envoyerMessage(grpId, {
        contenu: this.contenu().trim(),
        auteurNom: nomComplet,
        typeMessage: type,
        pieceJointeUrl: urlDoc || undefined,
        pieceJointeNom: this.pieceJointeNom().trim() || undefined,
        epingle: this.peutEpingler() && this.epinglerDirect(),
      })
      .pipe(takeUntilDestroyed(this.destroyRef))
      .subscribe({
        next: (created) => {
          this.envoiEnCours.set(false);
          if (created) {
            this.fusionnerMessages([created]);
          }
          this.contenu.set('');
          this.modeAnnonce.set(false);
          this.epinglerDirect.set(false);
          this.pieceJointeNom.set('');
          this.pieceJointeUrl.set('');
          this.afficherDocument.set(false);
        },
        error: () => {
          this.envoiEnCours.set(false);
          this.erreur.set("Impossible d'envoyer le message. Vérifiez vos droits dans cette tontine.");
        },
      });
  }

  basculerEpingle(msg: MessageGroupeItem): void {
    const grpId = this.groupeActif()?.id;
    if (!grpId || !this.peutEpingler()) {
      return;
    }
    this.chatService
      .basculerEpingle(grpId, msg.id)
      .pipe(takeUntilDestroyed(this.destroyRef))
      .subscribe({
        next: (updated) => {
          this.messages.update((list) => list.map((m) => (m.id === updated.id ? updated : m)));
        },
        error: () => {
          this.erreur.set("Action d'épinglage refusée.");
        },
      });
  }

  supprimer(msg: MessageGroupeItem): void {
    const grpId = this.groupeActif()?.id;
    if (!grpId) {
      return;
    }
    this.chatService
      .supprimerMessage(grpId, msg.id)
      .pipe(takeUntilDestroyed(this.destroyRef))
      .subscribe({
        next: (ok) => {
          if (ok) {
            this.messages.update((list) => list.filter((m) => m.id !== msg.id));
          }
        },
        error: () => {
          this.erreur.set('Impossible de supprimer ce message.');
        },
      });
  }

  estMonMessage(msg: MessageGroupeItem): boolean {
    const myId = this.utilisateur().id;
    return Boolean(myId && msg.auteurId === myId);
  }

  peutSupprimer(msg: MessageGroupeItem): boolean {
    const r = this.roleActif();
    return this.estMonMessage(msg) || r === 'PRESIDENT' || r === 'CREATEUR';
  }

  formatHeure(iso: string): string {
    if (!iso) {
      return '';
    }
    try {
      return new Date(iso).toLocaleString('fr-FR', {
        day: '2-digit',
        month: 'short',
        hour: '2-digit',
        minute: '2-digit',
      });
    } catch {
      return iso;
    }
  }

  private fusionnerMessages(nouveaux: MessageGroupeItem[]): void {
    this.messages.update((existants) => {
      const byId = new Map<string, MessageGroupeItem>();
      for (const m of existants) {
        byId.set(m.id, m);
      }
      for (const m of nouveaux) {
        byId.set(m.id, m);
      }
      return Array.from(byId.values()).sort((a, b) => a.createdAt.localeCompare(b.createdAt));
    });
  }
}
