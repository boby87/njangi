# Feature Tracker & Roadmap Produit — Plateforme Njangi

> **Source de vérité du suivi fonctionnel & technique** (alignée sur [cahier_des_charges_tontine.md](./cahier_des_charges_tontine.md) v2.0 et l'architecture consolidée 4 microservices + Portail Web `njanki/`).  
> **Dernière mise à jour :** 9 décembre 2026

## Légende des statuts
- `✅ Fait` — Implémenté, câblé de bout en bout et testé
- `🟡 Partiel` — API/UI existantes mais intégration externe encore simulée, ou couverture partielle
- `⬜ À faire` — Non démarré
- `⏸️ En pause` — Mis en pause volontairement (ex. client mobile archivé au commit `8f1ffc4`)

---

## 1. Synthèse globale d'avancement

| Domaine | Statut global | Points clés restants |
|---|---|---|
| **Architecture & Socle Technique** | `✅ Fait` | Java 25, Spring Boot 4.0.10, 4 MS + Eureka + Gateway JWT, Docker Compose, 155+ tests |
| **Authentification & SSO (`F-01`–`F-02`)** | `✅ Fait` | Google Sign-In OIDC RS256 Prod + Branding publié ✅, Apple/Facebook SSO ✅, Email SMTP + WhatsApp Cloud API OTP + bouton renvoi 60s ✅, Rate-limiting anti-abus Gateway/ms-identite & invalidation après 5 essais ✅, KYC upload ✅ |
| **Groupes, Sessions & Mandats (`F-03`–`F-06`)** | `✅ Fait` | CRUD groupes/sessions/mandats/démotion créateur ✅, invitations `/rejoindre/:code` ✅, tirage au sort cryptographique `SecureRandom` & échange de tour (`F-06`) ✅ |
| **Cotisations, Paiements & Pot (`F-07`–`F-11`)** | `🟡 Partiel` | ACID Cash + preuve upload ✅, reçu PDF SHA-256 ✅, génération auto sur `REUNION_DEMARREE` (`F-08`) ✅, frais de gestion + accusé réception pot (`F-10`) ✅ ; reste : connecteurs live MTN MoMo / Orange Money |
| **Social Njangi (`F-12`–`F-14`, `F-26`–`F-28`)** | `✅ Fait` | Multi-cotisations + collectes libres (`F-12`) ✅, PV PDF (`F-13`) ✅, Chat (`F-14`) ✅, **Prêts & Cassation (`F-26`)**, **Parts multiples / Demi-parts (`F-27`)**, **Vente de la bouffe / Enchères (`F-28`)** ✅ |
| **Notifications (`F-15`–`F-17`)** | `✅ Fait` | Kafka consumer + In-App DB + Push Web/FCM (`F-15`) ✅ + **Meta WhatsApp Cloud API** OTP & rappels (`F-16`) ✅ + SMTP réel & rappels programmés J-3/J+2 (`F-17`) ✅ |
| **Dashboards & Statistiques (`F-18`–`F-22`)** | `✅ Fait` | 6 vues par rôle (dont **Auditeur** `F-21b`) + **Page dédiée `/mon-etat` (Mon État & Relevé Personnel** multi-caisses, reste dû, pénalités, assiduité, export CSV & impression A4 PDF) ✅ + exports groupe CSV/PDF SHA-256 (`F-22`) ✅ |
| **Sécurité, RGPD & Prod LuxVps (`F-23`–`F-25`)** | `✅ Fait` | TLS 1.3 Caddy LuxVps (`njangi.kopsdev.com`) ✅, CI/CD GitHub Actions ✅, RBAC serveur (`F-23d`) ✅, 2FA OTP (`F-23b`) ✅, Audit log SHA-256 (`F-23c`) ✅, RGPD (`F-24`) ✅, Mode Clair WCAG AA & i18n FR/EN (`F-25`) ✅ |
| **Mobile Android / iOS** | `⏸️ En pause` | Retiré temporairement du workspace (`njanki-mobile/` conservé au commit `8f1ffc4`) |

---

## 2. Suivi détaillé par exigence (`F-01` à `F-25`)

### 3.1 Authentification & Profil (`ms-identite` · `njanki/auth`)

| ID | Fonctionnalité | Priorité | Backend | Web (`njanki/`) | Détails & Reste à faire |
|---|---|---|---|---|---|
| **F-01** | Inscription téléphone (E.164/`+237`) & email + Profil | P0 | `✅ Fait` | `✅ Fait` | API `/api/v1/auth/inscrire` (email seul ou téléphone + email) + onglet **Créer un compte** sur `/login` + page `/profil` (liaison téléphone OTP + tontines/rôles) ✅ |
| **F-01b** | Vérification KYC (upload CNI/Passeport) | P2 | `✅ Fait` | `✅ Fait` | Migration `V4__kyc_documents.sql` (`ms-identite` DDD hexagonal), validation magic-bytes (JPEG/PNG/PDF max 5 Mo), empreinte SHA-256, masquage numéro, volume `identite_kyc` & workflow bureau dans `/profil` ✅ |
| **F-02a** | Connexion Email & mot de passe + OTP (Email/SMS) + Mot de passe oublié | P0 | `✅ Fait` | `✅ Fait` | Connexion Email/Mot de passe, OTP Email via SMTP HTML (`ms-engagement`), réinitialisation `/mot-de-passe/oublie` & `/reinitialiser`, code dev `123456` désactivable (`NJANGI_OTP_ALLOW_DEV_CODE`) ✅ ; reste : vrai fournisseur SMS Cameroun |
| **F-02b** | Connexion SSO **Google OIDC** | P0 | `✅ Fait` | `✅ Fait` | Vérification cryptographique RS256 JWKS (`GoogleOidcTokenVerifierAdapter`) + GIS Web + liaison téléphone OTP en 2 étapes ✅ |
| **F-02c** | Autres SSO (Apple Sign-In OIDC / Facebook Graph API) | P2 | `✅ Fait` | `✅ Fait` | Adaptateur `GoogleOidcTokenVerifierAdapter` étendu (Apple RS256 JWKS `appleid.apple.com` + Facebook `debug_token`/`/me`), `/api/v1/auth/social/config`, `SocialProvidersSsoService` RxJS et boutons Apple/Facebook dans `/login` ✅ |
| **F-02d** | Déconnexion auto après inactivité + Refresh Token | P1 | `✅ Fait` | `✅ Fait` | Refresh Token rotatif hashé SHA-256 (`V2__refresh_tokens.sql`, détection réutilisation, `/api/v1/auth/refresh`, `/deconnexion`), refresh auto 401 dans `authInterceptor` + `InactivityService` RxJS (15 min + bandeau 60s) ✅ |

### 3.2 Groupes, Rôles, Sessions & Mandats (`ms-gouvernance` · `ms-identite`)

| ID | Fonctionnalité | Priorité | Backend | Web (`njanki/`) | Détails & Reste à faire |
|---|---|---|---|---|---|
| **F-03** | Création de groupe (Siège Fixe vs Rotatif, fréquence, règles pénalités, blason) | P0 | `✅ Fait` | `✅ Fait` | CRUD complet + siège fixe/rotatif + barèmes + blason personnalisé par tontine (`V3__approbation_et_blason_groupe.sql`, `BlasonStorageService`, `/api/v1/groupes/{id}/blason`, volume `gouvernance_uploads`) & FR/EN complet ✅ |
| **F-04** | Invitation des membres (lien partageable WhatsApp/SMS, email, approbation) | P0 | `✅ Fait` | `✅ Fait` | Code `NJG-...` + page partageable `/rejoindre/:code` (redirection post-login) + option d'approbation manuelle par le Président (`approbation_manuelle`, statut `EN_ATTENTE`, `/demandes-adhesion`, `/approbation`) ✅ |
| **F-05a** | Multi-groupes & rôles dynamiques (Créateur, Président, Trésorier, Secrétaire, Membre, Auditeur) | P0 | `✅ Fait` | `✅ Fait` | Rôle par groupe dans `identite.adhesion_groupe` + bascule automatique d'interface ✅ ; renforcer les contrôles RBAC serveur par rôle sur les endpoints sensibles (`ms-gouvernance` / `ms-finances`) |
| **F-05b** | Distinction Session vs Mandat & démotion auto du Créateur | P0 | `✅ Fait` | `✅ Fait` | Élection du 1er bureau rétrograde automatiquement le Créateur en `MEMBRE` ✅ |
| **F-06** | Ordre de réception du pot (manuel, tirage au sort, vote, priorités) | P1 | `✅ Fait` | `✅ Fait` | Planification & attribution ✅ + tirage au sort cryptographique `SecureRandom` (`/tirage-au-sort`) + échange de tours (`/echanger`) & UI Web `PotTourComponent` ✅ |

### 3.3 Cotisations, Paiements & Pénalités (`ms-finances`)

| ID | Fonctionnalité | Priorité | Backend | Web (`njanki/`) | Détails & Reste à faire |
|---|---|---|---|---|---|
| **F-07a** | Paiement Cash par Trésorier + preuve photo obligatoire | P0 | `✅ Fait` | `✅ Fait` | Règle métier + transaction ACID + upload multipart sécurisé (`/api/v1/paiements/preuves/upload`, MIME/magic-bytes, max 5 Mo, volume persistant `finances_uploads`) & aperçu Web ✅ |
| **F-07b** | Intégration réelle **MTN MoMo Cameroun** & **Orange Money** | P0 | `🟡 Partiel` | `🟡 Partiel` | Clé d'idempotence + webhooks prêts dans `ms-finances` ; brancher les APIs opérateurs réelles (Collections / Disbursements MTN MoMo & Orange Money WebPay + vérification signature webhook) |
| **F-07c** | Paiement carte bancaire Diaspora (Stripe EUR/USD/GBP/CAD → XAF) | P2 | `✅ Fait` | `✅ Fait` | Migration `V3__paiement_carte_diaspora.sql`, `StripeDiasporaService` (parité BEAC `655.957` EUR/XAF + USD/GBP/CAD, Checkout Session idempotente, webhook officiel `Stripe-Signature` HMAC-SHA256) & sélecteur Diaspora dans `/paiements` ✅ |
| **F-07d** | Reçu numérique PDF certifié par paiement | P1 | `✅ Fait` | `✅ Fait` | OpenPDF (`GET /api/v1/paiements/{id}/recu-pdf`) avec empreinte SHA-256 + boutons téléchargement Web Trésorier & Membre ✅ |
| **F-08** | Suivi des cotisations multi-caisses (Pot, Secours, Réserve) | P0 | `✅ Fait` | `✅ Fait` | Statuts `EN_ATTENTE`→`PENALISE` ✅ + génération auto en début de séance via Kafka `REUNION_DEMARREE` (`GouvernanceEventsConsumer`) & `/reunion/{id}/generer-auto` + bouton Web ✅ |
| **F-09** | Gestion des pénalités (barèmes, auto/manuel, historique) | P0 | `✅ Fait` | `✅ Fait` | Barèmes + sanction auto sur retard + règlement ACID ✅ |

### 3.4 Cagnotte / Pot (`ms-finances`)

| ID | Fonctionnalité | Priorité | Backend | Web (`njanki/`) | Détails & Reste à faire |
|---|---|---|---|---|---|
| **F-10** | Versement du pot (collecte complète, Mobile Money, accusé réception, frais) | P1 | `✅ Fait` | `✅ Fait` | Attribution & décaissement avec déduction frais de gestion (`V2__pot_et_cotisations_avancees.sql`) + accusé de réception exclusif bénéficiaire (`PUT /{id}/accuse-reception`) + UI Web ✅ |
| **F-11** | Historique des pots (attendu vs versé, soldes) | P1 | `✅ Fait` | `✅ Fait` | Consultable par session et par groupe ✅ |

### 3.5 Fonctionnalités Sociales Njangi (`ms-gouvernance` · `ms-finances`)

| ID | Fonctionnalité | Priorité | Backend | Web (`njanki/`) | Détails & Reste à faire |
|---|---|---|---|---|---|
| **F-12** | Cotisations événementielles (mariage, deuil, maladie, montant libre) | P1 | `✅ Fait` | `✅ Fait` | Collectes `EVENEMENTIELLE` à montant libre & participation optionnelle (`est_montant_libre`, `evenement_motif`, `montant_minimum`, `POST /evenementielle/contribuer`) + formulaires Signal Forms Web ✅ |
| **F-13** | Réunion live, émargement, quorum & Compte-rendu PDF | P1 | `✅ Fait` | `✅ Fait` | Émargement, ordre du jour, quorum, rédaction PV + export PDF officiel (`GET /api/v1/reunions/{id}/pv-pdf`) & bouton Web ✅ |
| **F-14** | Chat de groupe (messages, annonces épinglées, partage documents) | P2 | `✅ Fait` | `✅ Fait` | Migration `V2__chat_groupe.sql` (`ms-gouvernance`), API `/api/v1/groupes/{id}/chat/**` (RBAC annonces & épinglage bureau, soft-delete, validation URLs) + salon `/chat` incrémental économique 3G/batterie (pause automatique onglet caché / hors-ligne) ✅ |

### 3.6 Notifications Multi-Canaux (`ms-engagement`)

| ID | Fonctionnalité | Priorité | Backend | Web (`njanki/`) | Détails & Reste à faire |
|---|---|---|---|---|---|
| **F-15** | Notifications In-App & Push (centre de notifications Web + FCM) | P1 | `✅ Fait` | `✅ Fait` | Migration `V3__push_devices.sql` (`engagement.appareil_push`), `/api/v1/notifications/push/**`, FCM multi-sources (`FIREBASE_CREDENTIALS_B64`/path/classpath), alertes navigateur temps réel & cloche In-App ✅ |
| **F-16** | Notifications WhatsApp / SMS réelles (OTP `+237`/Diaspora + rappels) | P0 | `✅ Fait` | `N/A` | Adaptateur officiel **Meta WhatsApp Cloud API** (`WhatsAppCloudService` v25.0 + `SmsService` + `WhatsAppController` `/api/v1/notifications/whatsapp/**` + rappels J-3/J+2 dans `RappelNotificationScheduler`) ✅ |
| **F-17** | Notifications Email & Rappels programmés (OTP, bienvenue, reset, J-3 séance, J+2 retard) | P1 | `✅ Fait` | `✅ Fait` | SMTP réel LWS/Brevo/Gmail + templates HTML + relance directe + rappels automatiques quotidiens J-3 avant séance & J+2 retard cotisation (Email + Push + In-App, dédupliqués) via `RappelNotificationScheduler` ✅ |

### 3.7 Tableaux de bord & Statistiques (`ms-engagement` · `njanki/`)

| ID | Fonctionnalité | Priorité | Backend | Web (`njanki/`) | Détails & Reste à faire |
|---|---|---|---|---|---|
| **F-18** | Tableau de bord Membre & Relevé Personnel (`/mon-etat`) | P0 | `✅ Fait` | `✅ Fait` | KPIs personnels (total cotisé par caisse, reste dû cotisations+amendes, tour de pot, assiduité), 4 onglets personnels, export CSV & impression PDF A4, accessible à tous les rôles ✅ |
| **F-19** | Tableau de bord Trésorier | P0 | `✅ Fait` | `✅ Fait` | Suivi encaissements, retards, validations paiements ✅ |
| **F-20** | Tableau de bord Président | P0 | `✅ Fait` | `✅ Fait` | Vue globale, réunions, sanctions, ordre du jour ✅ |
| **F-21** | Tableau de bord Créateur | P0 | `✅ Fait` | `✅ Fait` | Paramétrage initial & lancement de l'élection du bureau ✅ |
| **F-21b** | Tableau de bord Auditeur (lecture seule certifiée) | P2 | `✅ Fait` | `✅ Fait` | Vue `AuditeurViewComponent` (vérification chaîne SHA-256, filtrage journal d'audit immuable, contrôle sur pièces PDF & exports bilan PDF/CSV) ✅ |
| **F-22** | Statistiques groupe & Export Excel / PDF | P1 | `✅ Fait` | `✅ Fait` | Calcul temps réel via Kafka + upsert atomique ✅ + export CSV UTF-8 BOM Excel (`/export/csv`) et PDF certifié SHA-256 (`/export/pdf`) + boutons Web ✅ |

### 3.8 Sécurité, RGPD, Accessibilité & Production (`F-23`–`F-25`)

| ID | Fonctionnalité | Priorité | Statut | Détails & Reste à faire |
|---|---|---|---|---|
| **F-23a** | Chiffrement TLS 1.3 (HTTPS) & Reverse Proxy LuxVps | P0 | `✅ Fait` | `docker-compose.prod.yml` + `deploy/caddy/Caddyfile` (HTTPS TLS 1.3 + HTTP/3 auto Let's Encrypt), `njanki/Dockerfile`, backups PostgreSQL quotidiens & monitoring léger Uptime Kuma + Dozzle ✅ |
| **F-23b** | 2FA (OTP/PIN) sur transactions sensibles (décaissement du pot) | P1 | `✅ Fait` | Endpoints `/api/v1/auth/2fa/demander` & `/2fa/verifier` (`ms-identite`) + vérification serveur `FinancesTwoFactorService` (`ms-finances`) + modale 2FA Web ✅ |
| **F-23c** | Audit log immuable des actions sensibles | P1 | `✅ Fait` | Table `engagement.audit_log` + trigger PostgreSQL anti-UPDATE/DELETE (`V2__audit_log.sql`) + chaîne SHA-256 + masquage secrets + `/api/v1/statistiques/audit/**` + UI Web ✅ |
| **F-23d** | Contrôle RBAC fin côté microservices (rôle par groupe via `X-User-Id`) | P0 | `✅ Fait` | `RbacGouvernanceService` (`ms-gouvernance`), `FinancesRbacService` (`ms-finances`) & `EngagementRbacService` (`ms-engagement`) via Eureka avec RFC 9457 HTTP 403 ✅ |
| **F-23e** | Durcissement Sécurité P0 (Anti-IDOR, Preuves JWT, Anti-Spoofing IP, CSP) | P0 | `✅ Fait` | Anti-élévation de privilèges (`MembreRestController`, `GroupeController`), anti-énumération `GET /groupes`, RBAC Bureau sur souscription SaaS & relances, `POST /whatsapp/test` réservé Super-Admin, anti-IDOR Notifications, preuves Cash protégées JWT (+ blob auth `ProofPreviewComponent`), priorité `X-Real-IP` Caddy contre spoofing rate-limit & `Content-Security-Policy` stricte dans `Caddyfile` ✅ |
| **F-24** | Conformité RGPD (consentement CGU, export données, suppression compte) | P1 | `✅ Fait` | Migration `V3__rgpd_consentement.sql`, endpoints `ms-identite` (`/api/v1/auth/rgpd/export`, `/consentement`, `/compte` avec anonymisation PII + révocation Refresh Tokens), page bilingue `/legal`, case CGU obligatoire à l'inscription et contrôles RGPD dans `/profil` ✅ |
| **F-25** | Accessibilité WCAG 2.1 AA + i18n FR/EN + Mode Clair/Sombre | P1 | `✅ Fait` | `ThemeService` (mode clair plein soleil haut contraste `html.theme-light` WCAG 2.1 AA) + `I18nService` (sélecteur FR/EN réactif Signals intégré sur toutes les pages métier, 6 vues dashboard, groupes, membres, séances, cotisations, pot, paiements, pénalités, chat, stats, profil & `/legal`) ✅ |

### 3.9 Pratiques Avancées du Njangi Camerounais — V2 (`ms-finances` · `/njangi-avance`)

| ID | Fonctionnalité | Priorité | Backend | Web (`njanki/`) | Détails |
|---|---|---|---|---|---|
| **F-26** | Prêts / Crédits sur la caisse & Cassation de fin d'année | P1 | `✅ Fait` | `✅ Fait` | Migration `V4__pratiques_njangi_v2.sql` (`finances.pret_caisse`), API `/api/v1/cotisations/prets/**` (octroi ACID, remboursements partiels/totaux, bilan de Cassation au prorata des parts) & onglet Prêts/Cassation dans `/njangi-avance` ✅ |
| **F-27** | Parts multiples & Demi-parts (« avoir 2 noms ») | P1 | `✅ Fait` | `✅ Fait` | Table `finances.part_membre`, API `/api/v1/cotisations/parts/**` (`0.5` à `10.0` parts, co-titulaire demi-part, calcul auto cotisation par séance & quote-part cassation) & onglet Parts dans `/njangi-avance` ✅ |
| **F-28** | Tontine aux enchères (« vente de la bouffe ») | P1 | `✅ Fait` | `✅ Fait` | Tables `finances.enchere_pot` & `finances.offre_enchere`, API `/api/v1/cotisations/encheres/**` (ouverture, enchères croissantes horodatées, adjudication nette & reversement intérêt en cassation) & onglet Enchères dans `/njangi-avance` ✅ |
| **F-29** | Votes & Sondages communautaires + cycle de vie groupe | P1 | `✅ Fait` | `✅ Fait` | Migration `V5__sondages_votes.sql` (`ms-gouvernance`), API `/api/v1/groupes/{id}/sondages/**` (1 vote unique par membre, clôture bureau), édition de réunion, clôture de session & renouvellement de bureau dans `/groupes/:id` ✅ |
| **F-30** | Lien Vitrine par tontine (`/tontine/:slug`) & Galerie Photos/Vidéos | P1 | `✅ Fait` | `✅ Fait` | Migration `V6__vitrine_et_activites_groupe.sql` (`slug` unique, `activite_groupe`, `media_activite`), stockage sécurisé photos (≤ 5 Mo) & vidéos (≤ 15 Mo) + lien YouTube, publication bureau (`PRESIDENT`/`CREATEUR`/`SECRETAIRE`), visibilité Public/Membres & portail dédié `/tontine/:slug` ✅ |
| **F-31** | Assistant d'Import Excel (`.xlsx`) & CSV (reprise association existante) | P1 | `✅ Fait` | `✅ Fait` | Endpoints batch idempotents (`POST /api/v1/membres/import-batch`, `POST /api/v1/groupes/{id}/membres/import-batch`, `POST /api/v1/cotisations/import-reprise/{groupeId}` + événement Kafka `IMPORT_EXCEL_REPRISE` dans l'audit SHA-256), générateur/parseur natif `.xlsx` 3 onglets (`Membres`, `Paiements`, `Prets`) & `.csv` dans `/groupes/:id` ✅ |
| **F-32** | Workflow de décaissement de la Caisse Secours / Solidarité | P1 | `✅ Fait` | `✅ Fait` | Migration `V5__caisse_secours_aides.sql` (`finances.aide_secours`), solde net Secours temps réel, API `/api/v1/cotisations/secours/**` (déclaration d'événement + justificatif, approbation/rejet bureau, décaissement Cash/MoMo/OM/Carte + Bon PDF certifié SHA-256 + événements Kafka) & onglet `Caisse Secours & Aides` dans `/njangi-avance` ✅ |
| **F-33** | Partage WhatsApp 1-clic (Convocation & Bilan) + Calendrier `.ics` | P1 | `N/A` | `✅ Fait` | `ReunionPartageService` : génération de messages WhatsApp formatés (convocation ordre du jour/hôte/lieu/vitrine & bilan de clôture quorum/encaissements/pot/PV/prochaine date), copie 1-clic, aperçu inline et export iCalendar RFC 5545 `.ics` (rappels auto J-1 & H-1 pour Google Calendar / iPhone / Outlook) directement sur `/reunions` ✅ |
| **F-34** | Procurations & Représentation en séance (Diaspora & Absents excusés) | P1 | `✅ Fait` | `✅ Fait` | Endpoints `POST`/`DELETE /api/v1/reunions/{id}/procuration` (`ms-gouvernance`), règles métier strictes (zéro auto-procuration, max 2 procurations par mandataire, prise en compte dans le quorum statutaire `>= 50%`), affichage dans le PV PDF (`PvPdfService`), bilan WhatsApp & interface dédiée membre/bureau sur `/reunions` ✅ |
| **F-35** | Monétisation SaaS (forfaits par tontine) & Console Super-Admin Plateforme | P1 | `✅ Fait` | `✅ Fait` | Migration `V5__monetisation_saas.sql` (`engagement.abonnement_groupe`, `engagement.facture_abonnement`), 3 forfaits XAF/EUR (`GRATUIT`, `PRO`, `FEDERATION`), essai 14j, validation factures + vue globale MRR/tontines/santé microservices (`/api/v1/statistiques/saas/**`, RBAC `NJANGI_SUPER_ADMIN_EMAILS`), pages `/abonnements` & `/super-admin` ✅ |
| **F-35b** | Application réelle des quotas & droits par forfait SaaS (serveur + Web) | P1 | `✅ Fait` | `✅ Fait` | Endpoint `GET /api/v1/statistiques/saas/groupe/{id}/droits` (`ms-engagement`, auto-fallback `GRATUIT` après expiration), contrôle inter-services Eureka résilient fail-open (cache 30s, RFC 9457 HTTP `402 Payment Required`) dans `ms-gouvernance` (quota membres `15`/`60`/`500`, Vitrine, Sondages, Import Excel) & `ms-finances` (Njangi V2 Prêts/Parts/Enchères, Import Excel ; Caisse Secours & remboursements toujours libres) + jauge forfait & `SaasUpgradeBannerComponent` sur `/groupes/:id` et `/njangi-avance` ✅ |
| **F-37** | QR Codes officiels (Invitation, Émargement Express en séance & Carte de Membre) | P1 | `✅ Fait` | `✅ Fait` | Endpoints `POST /api/v1/reunions/{id}/emargement-qr/token` & `/valider` (`ms-gouvernance`, jeton temporaire signé `HMAC-SHA256`, vérification membre actif), générateur QR local 100 % synchrone/CSP-safe (`QrCodeService` + `QrCodeCardComponent` export PNG HD), QR Invitation & Vitrine dans `/groupes/:id`, QR Émargement en salle sur `/reunions` + page `/reunions/emarger/:reunionId` et `CarteMembreComponent` téléchargeable PNG HD sur `/mon-etat` ✅ |
| **F-38** | Score de Fiabilité & Discipline du Membre (« Indice Njangi 0–100 ») | P1 | `N/A` | `✅ Fait` | `FiabiliteMembreService` (4 piliers transparents : Ponctualité `/45`, Assiduité `/25` valorisant les procurations Diaspora, Discipline `/15`, Crédits `/15`), badges automatiques (`Pilier`, `Série 🔥`, `Zéro impayé`, `Assidu`, `Bon emprunteur`, `Diaspora`), `FiabiliteBadgeComponent`, carte complète sur `/mon-etat`, moyenne groupe + tri rapide sur `/groupes/:id` et fiche d'aide à la décision emprunteur en direct dans le formulaire d'octroi de prêt (`/njangi-avance`) ✅ |
| **F-41** | Référencement SEO Technique Complet (SSR, Sitemap, OpenGraph & JSON-LD) | P1 | `N/A` | `✅ Fait` | `robots.txt` (indexation ciblée pages publiques `/`, `/aide`, `/legal`, `/tontine/*`), `sitemap.xml`, image OpenGraph HD `og-cover.jpg`, `SeoService` dynamique par route (`Title`, `Meta`, `canonical`, `OpenGraph`, `Twitter Cards`, `noindex` sur espaces privés, SEO dynamique par tontine sur `/tontine/:slug`) et données structurées JSON-LD (`Organization`, `WebSite`, `SoftwareApplication`, `FAQPage`) ✅ |

---

## 3. Chantiers Techniques & DevOps (Pré-Production)

| Chantier | Priorité | Statut | Détail |
|---|---|---|---|
| **Durcissement concurrence `ms-engagement`** | P0 | `✅ Fait` | Upsert atomique (`ON CONFLICT DO NOTHING`) + verrou `FOR UPDATE` sur `engagement.statistique_groupe` (`uq_stat_groupe_session`) ✅ |
| **Upload fichiers (reçus cash, avatars, KYC)** | P0 | `✅ Fait` | Endpoint sécurisé `/api/v1/paiements/preuves/upload` (volume persistant `finances_uploads`, MIME/magic-bytes, max 5 Mo) ✅ |
| **CI/CD GitHub Actions** | P1 | `✅ Fait` | CI & Déploiement LuxVps **sélectifs par microservice** (`.github/workflows/ci.yml` + `deploy-luxvps.yml`, tags indépendants `.release_tags.env`, rollback ciblé) + JaCoCo, SpotBugs, Vitest, Gitleaks, Trivy ✅ |
| **Déploiement Docker Compose Production (LuxVps)** | P0 | `✅ Fait` | `docker-compose.prod.yml` (Caddy HTTPS, limites RAM/CPU, rotation logs, backups PostgreSQL auto + réplication hors-site chiffrée `rclone` R2/S3, Uptime Kuma + Dozzle) + [DEPLOYMENT_LUXVPS.md](./DEPLOYMENT_LUXVPS.md) ✅ |
| **Tests E2E automatisés complets** | P1 | `✅ Fait` | Script 9 phases (`scripts/test-e2e-scenario.ps1`) validé en direct (9/9) ✅ |
| **Reprise Mobile (`njanki-mobile/`)** | P2 | `⏸️ En pause` | Restaurable ultérieurement via `git checkout 8f1ffc4 -- njanki-mobile` |

---

## 4. Prochains Sprints Recommandés (Ordre Optimal vers la Mise en Production)

1. **Sprint A — Sécurité & Fiabilité Backend (P0)**
   - [x] Contrôle RBAC par rôle de groupe dans `ms-gouvernance` et `ms-finances` (`F-23d`)
   - [x] Fix concurrence `uq_stat_groupe_session` dans `ms-engagement` (upsert atomique + verrou `FOR UPDATE`)
   - [x] Upload réel de preuve photo/PDF reçu cash (`F-07a`, stockage persistant + validation magic bytes + UI Web)
2. **Sprint B — Parcours Utilisateur Complet Web (P0)**
   - [x] Vraies Sessions & Mandats branchés sur `ms-gouvernance` + démarrage Session #1 depuis `groupe-detail`
   - [x] Page Profil utilisateur (`/profil`) avec liaison Mobile Money OTP (`F-01`)
   - [x] Système d'invitations par lien partageable (`/rejoindre/:code`) + bouton lien WhatsApp (`F-04`)
   - [x] Centre de notifications In-App (cloche dans la navbar branchée sur `ms-engagement`) (`F-15`)
3. **Sprint C — Intégrations Réelles Cameroun (P0/P1)**
   - [x] SMTP réel pour Emails (`F-17`, LWS/Brevo/Gmail + relance directe + scheduler reprise) ; reste : fournisseur SMS réel OTP (`F-16`)
   - [x] Sécurité webhooks Mobile Money HMAC-SHA256 (`F-07b`) ; reste : connecteurs live opérateurs MTN MoMo / Orange Money WebPay
   - [x] Export PDF réel (PV de réunion `F-13` & Reçus de paiement certifiés SHA-256 `F-07d`)
4. **Sprint D — Déploiement Production LuxVps (P0)**
   - [x] `docker-compose.prod.yml` + Reverse-proxy HTTPS **Caddy** + backups PostgreSQL + surveillance légère **Uptime Kuma / Dozzle** (`F-23a`)
   - [x] CI/CD GitHub Actions (Java 25 + Angular 22 + **JaCoCo / SpotBugs / Gitleaks / Trivy**)
   - [x] Conformité RGPD (`F-24`) + Mode Clair/Sombre & i18n EN (`F-25`)
