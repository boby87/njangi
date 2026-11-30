# Guide d'Authentification par Email & Configuration SMTP — Njangi

Ce guide explique comment activer l'envoi réel d'emails (OTP de connexion, email de bienvenue, réinitialisation de mot de passe) via un serveur SMTP dans votre fichier `.env` local ou en production sur **LuxVps**.

---

## 1. Parcours fonctionnels disponibles

| Parcours | Endpoint Gateway (`:9090`) | Écran Web (`:4200`) |
|---|---|---|
| **Inscription par email** (téléphone optionnel) | `POST /api/v1/auth/inscrire` | `/login` → onglet **Créer un compte** |
| **Connexion Email & Mot de passe** | `POST /api/v1/auth/login` | `/login` → **Connexion** → *Email & Mot de passe* |
| **Connexion sans mot de passe (OTP Email)** | `POST /api/v1/auth/otp/demander` puis `/otp/verifier` | `/login` → **Connexion** → *Code OTP (Email / SMS)* |
| **Mot de passe oublié (code par email)** | `POST /api/v1/auth/mot-de-passe/oublie` puis `/reinitialiser` | `/login` → lien *Mot de passe oublié ?* |

> **Architecture événementielle** : `ms-identite` publie les événements `OTP_DEMANDE` et `UTILISATEUR_INSCRIT` sur le topic Kafka `identite.events`. `ms-engagement` les consomme et expédie les emails HTML via `JavaMailSender` (`EmailService`).

---

## 2. Configurer un vrai serveur SMTP dans `.env`

Ajoutez les variables suivantes dans votre fichier `.env` à la racine du dépôt (ignoré par Git).

### Option A — Gmail (Mot de passe d'application)
1. Activez la **validation en 2 étapes** sur votre compte Google.
2. Créez un **Mot de passe d'application** dans *Compte Google → Sécurité → Mots de passe des applications* (16 caractères).
3. Ajoutez dans `.env` :
```env
SMTP_HOST=smtp.gmail.com
SMTP_PORT=587
SMTP_USERNAME=votre.adresse@gmail.com
SMTP_PASSWORD=xxxx xxxx xxxx xxxx
SMTP_AUTH=true
SMTP_STARTTLS=true
SMTP_SSL=false
SMTP_FROM=votre.adresse@gmail.com
SMTP_FROM_NAME=Plateforme Njangi
NJANGI_OTP_ALLOW_DEV_CODE=false
```

### Option B — Brevo (Recommandé en production, 300 emails/jour gratuits)
```env
SMTP_HOST=smtp-relay.brevo.com
SMTP_PORT=587
SMTP_USERNAME=votre-login-brevo
SMTP_PASSWORD=votre-cle-smtp-brevo
SMTP_AUTH=true
SMTP_STARTTLS=true
SMTP_SSL=false
SMTP_FROM=no-reply@njangi.cm
SMTP_FROM_NAME=Plateforme Njangi
NJANGI_OTP_ALLOW_DEV_CODE=false
```

### Option C — Resend
```env
SMTP_HOST=smtp.resend.com
SMTP_PORT=587
SMTP_USERNAME=resend
SMTP_PASSWORD=re_xxxxxxxxxxxx
SMTP_AUTH=true
SMTP_STARTTLS=true
SMTP_SSL=false
SMTP_FROM=no-reply@votre-domaine.cm
SMTP_FROM_NAME=Plateforme Njangi
NJANGI_OTP_ALLOW_DEV_CODE=false
```

### Option D — LWS (Boîte mail hébergée sur LWS Panel / cPanel)
> **Important LWS** : `SMTP_FROM` doit être **identique** à `SMTP_USERNAME` (ex. `no-reply@votre-domaine.com`), et le serveur SMTP est généralement `mail.votre-domaine.com` (ou le serveur `mailXX.lwspanel.com` affiché dans *LWS Panel → Adresses emails*).

**En SSL/TLS (port 465 — recommandé sur LWS) :**
```env
SMTP_HOST=mail.votre-domaine.com
SMTP_PORT=465
SMTP_USERNAME=no-reply@votre-domaine.com
SMTP_PASSWORD=votre-mot-de-passe-boite-lws
SMTP_AUTH=true
SMTP_STARTTLS=false
SMTP_SSL=true
SMTP_FROM=no-reply@votre-domaine.com
SMTP_FROM_NAME=Plateforme Njangi
NJANGI_OTP_ALLOW_DEV_CODE=false
```

**Ou en STARTTLS (port 587) :**
```env
SMTP_HOST=mail.votre-domaine.com
SMTP_PORT=587
SMTP_USERNAME=no-reply@votre-domaine.com
SMTP_PASSWORD=votre-mot-de-passe-boite-lws
SMTP_AUTH=true
SMTP_STARTTLS=true
SMTP_SSL=false
SMTP_FROM=no-reply@votre-domaine.com
SMTP_FROM_NAME=Plateforme Njangi
NJANGI_OTP_ALLOW_DEV_CODE=false
```

---

## 3. Appliquer la configuration sur Docker

Après modification de `.env`, recréez uniquement `ms-identite` et `ms-engagement` pour charger les nouvelles variables :

```powershell
docker compose up -d --no-deps --force-recreate ms-identite ms-engagement
```

> **Sans SMTP configuré** (`SMTP_HOST` vide), `ms-engagement` bascule automatiquement en mode simulation sécurisé et journalise les codes OTP dans les logs Docker :
> `docker logs --tail 50 njangi-ms-engagement`
