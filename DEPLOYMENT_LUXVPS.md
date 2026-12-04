# Guide de Déploiement Production — LuxVps (Caddy HTTPS & Surveillance Légère)

Ce guide décrit la mise en production complète de la plateforme **Njangi** sur **LuxVps** (Ubuntu/Debian + Docker) avec :
- **HTTPS TLS 1.3 + HTTP/3 automatique** via **Caddy** (`deploy/caddy/Caddyfile`)
- **Zéro port interne exposé** (PostgreSQL, Kafka, Eureka et les 4 microservices restent sur le réseau Docker privé)
- **Surveillance ultra-légère (~85 Mo RAM)** : **Uptime Kuma** + **Dozzle** (au lieu de SonarQube / ELK)
- **Sauvegardes PostgreSQL quotidiennes automatiques** + scripts manuels vérifiés SHA-256
- **CI/CD GitHub Actions** avec tests Java 25 / Angular 22, **JaCoCo**, **SpotBugs**, **Trivy** et **Gitleaks**.

---

## 1. Prérequis DNS & Serveur LuxVps

1. **Enregistrements DNS (Type A)** pointant vers l'IP publique de votre serveur LuxVps :
   - `njangi.cm` et `www.njangi.cm`
   - `api.njangi.cm`
   - `status.njangi.cm` *(Uptime Kuma)*
   - `logs.njangi.cm` *(Dozzle)*
2. **Pare-feu (UFW)** — n'ouvrir que SSH (`22`), HTTP (`80`) et HTTPS (`443` TCP + UDP pour HTTP/3) :
   ```bash
   sudo ufw allow 22/tcp
   sudo ufw allow 80/tcp
   sudo ufw allow 443/tcp
   sudo ufw allow 443/udp
   sudo ufw enable
   ```
3. **Docker & Docker Compose v2** installés sur LuxVps.

---

## 2. Configuration des Secrets (`.env.prod`)

```bash
git clone <url-de-votre-depot> /opt/njangi
cd /opt/njangi
cp .env.prod.example .env.prod
chmod 600 .env.prod
```

Générez des secrets cryptographiques forts :
```bash
# Clé JWT (64 caractères hex)
openssl rand -hex 32

# Mot de passe PostgreSQL
openssl rand -base64 32
```

Renseignez ensuite `.env.prod` (`POSTGRES_PASSWORD`, `NJANGI_JWT_SECRET`, `ACME_EMAIL`, `SMTP_*`, `GOOGLE_WEB_CLIENT_ID`, secrets webhooks Mobile Money).

---

## 3. Premier Démarrage en Production

```bash
# 1. Compiler les 6 JARs Spring Boot 4 / Java 25 via Docker (sans installer Maven sur l'hôte)
docker run --rm \
  -v "$(pwd):/workspace" \
  -v "$HOME/.m2:/root/.m2" \
  -w /workspace \
  maven:3.9-eclipse-temurin-25 \
  mvn -B package -DskipTests

# 2. Construire et démarrer toute la stack (Caddy + Web SSR + 6 services + Postgres + Kafka + Monitoring)
docker compose --env-file .env.prod -f docker-compose.prod.yml up -d --build

# 3. Vérifier l'état de tous les conteneurs
docker compose --env-file .env.prod -f docker-compose.prod.yml ps
```

Caddy obtient et renouvelle automatiquement les certificats **Let's Encrypt TLS 1.3** dès le premier démarrage.

---

## 4. Configuration de la Surveillance Légère

### A. Uptime Kuma (`https://status.njangi.cm`)
1. Créez immédiatement votre compte administrateur lors de la 1ʳᵉ visite.
2. Ajoutez les sondes HTTP(s) internes suivantes (intervalle 60 s) :
   - **Portail Web** : `https://njangi.cm/health`
   - **API Gateway** : `https://api.njangi.cm/actuator/health`
   - **Eureka Server** : `http://eureka-server:8761/actuator/health`
   - **ms-identite** : `http://ms-identite:8001/actuator/health`
   - **ms-gouvernance** : `http://ms-gouvernance:8002/actuator/health`
   - **ms-finances** : `http://ms-finances:8003/actuator/health`
   - **ms-engagement** : `http://ms-engagement:8004/actuator/health`
3. Configurez vos alertes (**Email SMTP**, **Telegram** ou **Discord**).

### B. Dozzle (`https://logs.njangi.cm`) — Protection par mot de passe recommandée
Générez un fichier `deploy/dozzle/users.yml` (ignoré par Git) :
```bash
mkdir -p deploy/dozzle
docker run --rm amir20/dozzle generate admin --password "MOT_DE_PASSE_FORT" > deploy/dozzle/users.yml
```
Puis décommentez `DOZZLE_AUTH_PROVIDER: simple` et montez `./deploy/dozzle/users.yml:/data/users.yml:ro` dans `docker-compose.prod.yml`.

---

## 5. Sauvegardes & Restauration PostgreSQL

- **Automatique** : le conteneur `postgres-backup` sauvegarde quotidiennement la base (`@daily`) dans `./backups/postgres/` (rétention : 14 jours / 4 semaines / 6 mois).
- **Sauvegarde manuelle (ex. avant migration)** :
  ```bash
  ./scripts/backup-postgres.sh
  ```
- **Restauration** :
  ```bash
  ./scripts/restore-postgres.sh ./backups/postgres/manual/njangi_YYYYMMDD_HHMMSS.sql.gz
  ```

---

## 6. Déploiement Continu 100% Automatisé via GitHub Actions (GHCR + Rollback)

> **Règle d'or :** ne plus jamais compiler ni déployer manuellement sur LuxVps. Chaque `git push` sur `main` déclenche automatiquement :
> 1. **Njangi CI** (`ci.yml`) : tests Java 25, JaCoCo, SpotBugs, Angular 22 SSR build + Vitest, Gitleaks, Trivy CVE, validation Compose & scripts shell.
> 2. **Déploiement Production LuxVps** (`deploy-luxvps.yml`, déclenché automatiquement uniquement si la CI est verte) :
>    - Compile et pousse les **7 images immuables** `ghcr.io/boby87/njangi-*:sha-<commit>` + `:latest` sur GitHub Container Registry (GHCR).
>    - Exécute `scripts/deploy-release.sh` sur LuxVps : sauvegarde PostgreSQL pré-déploiement, `docker compose pull` + `up -d --no-build` (zéro compilation sur le VPS), attente healthchecks des 7 services, puis **smoke-checks HTTPS** (`/` → 200, `/api/v1/auth/social/config` → 200, `/api/v1/groupes/.../blason` → 404, `/swagger-ui` bloqué).
>    - **Rollback automatique** vers `.last_good_release` en cas d'échec d'un healthcheck ou d'un smoke-check.

### Rollback manuel en 1 clic (~30 secondes)
Dans **GitHub → Actions → Déploiement Production LuxVps → Run workflow**, renseignez le champ **`rollback_tag`** avec un tag GHCR précédent (ex. `sha-b5ee66c`) : le job de build est ignoré et LuxVps bascule immédiatement sur la release demandée.

### Secrets requis dans **GitHub → Settings → Secrets and variables → Actions**
- `LUXVPS_HOST` : IP ou nom de domaine du VPS (`45.131.65.216`)
- `LUXVPS_USER` : utilisateur SSH (`root` ou `deploy`)
- `LUXVPS_SSH_KEY` : clé privée SSH dédiée (Ed25519)
- `LUXVPS_APP_DIR` : `/opt/njangi` (optionnel)
- Secrets applicatifs optionnels (synchronisés dans `.env.prod` si renseignés) : `GOOGLE_*`, `SMTP_*`, `FIREBASE_PROJECT_ID`, `FIREBASE_CREDENTIALS_B64`, `MTN_MOMO_WEBHOOK_SECRET`, `ORANGE_MONEY_WEBHOOK_SECRET`.

Chaque `push` sur `main` exécute automatiquement `.github/workflows/ci.yml` (`mvn verify -Pquality` avec **JaCoCo + SpotBugs**, build/tests **Angular 22**, **Gitleaks** et **Trivy CVE**). Vous pouvez ensuite déclencher `.github/workflows/deploy-luxvps.yml` en un clic depuis l'onglet **Actions**.
