#!/usr/bin/env bash
# Synchronisation quotidienne hors-site des dumps PostgreSQL (Cloudflare R2 / S3 / Backblaze B2 via rclone)
# Exemple cron (tous les jours à 03h30) :
#   30 3 * * * cd /opt/njangi && bash scripts/sync-backups-offsite.sh >> /var/log/njangi-offsite-backup.log 2>&1
set -euo pipefail

BACKUP_ROOT="${BACKUP_ROOT:-./backups/postgres}"
OFFSITE_REMOTE="${BACKUP_OFFSITE_RCLONE_REMOTE:-}"

if [ -z "${OFFSITE_REMOTE}" ] && [ -f ".env.prod" ]; then
  OFFSITE_REMOTE="$(grep -E '^BACKUP_OFFSITE_RCLONE_REMOTE=' .env.prod | tail -n 1 | cut -d= -f2- || true)"
fi

if [ -z "${OFFSITE_REMOTE}" ]; then
  echo "[SKIP] BACKUP_OFFSITE_RCLONE_REMOTE non configuré dans .env.prod."
  exit 0
fi

if ! command -v rclone >/dev/null 2>&1; then
  echo "[ERREUR] rclone n'est pas installé. Installez-le via : curl https://rclone.org/install.sh | sudo bash"
  exit 1
fi

if [ ! -d "${BACKUP_ROOT}" ]; then
  echo "[SKIP] Dossier ${BACKUP_ROOT} introuvable."
  exit 0
fi

echo "[OFFSITE-SYNC] $(date -u +%Y-%m-%dT%H:%M:%SZ) Synchronisation ${BACKUP_ROOT} -> ${OFFSITE_REMOTE}"
rclone sync "${BACKUP_ROOT}" "${OFFSITE_REMOTE}" --transfers 2 --checkers 4 --fast-list
echo "[OK] Synchronisation hors-site terminée."
