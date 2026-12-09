#!/usr/bin/env bash
# Sauvegarde horodatée de PostgreSQL (4 schémas : identite, gouvernance, finances, engagement)
# avec empreinte SHA-256 et réplication hors-site optionnelle (Cloudflare R2 / S3 / B2 via rclone).
set -euo pipefail

BACKUP_DIR="${BACKUP_DIR:-./backups/postgres/manual}"
CONTAINER_NAME="${POSTGRES_CONTAINER:-njangi-postgres}"
DB_USER="${POSTGRES_USER:-njangi}"
DB_NAME="${POSTGRES_DB:-njangi}"
KEEP_DAYS="${KEEP_DAYS:-14}"

read_env_var() {
  local key="$1"
  if [ -f ".env.prod" ]; then
    grep -E "^${key}=" .env.prod | tail -n 1 | cut -d= -f2- || true
  fi
}

OFFSITE_REMOTE="${BACKUP_OFFSITE_RCLONE_REMOTE:-$(read_env_var BACKUP_OFFSITE_RCLONE_REMOTE)}"
ENC_PASSPHRASE="${BACKUP_ENCRYPTION_PASSPHRASE:-$(read_env_var BACKUP_ENCRYPTION_PASSPHRASE)}"

mkdir -p "${BACKUP_DIR}"
TIMESTAMP="$(date +%Y%m%d_%H%M%S)"
OUTPUT_FILE="${BACKUP_DIR}/njangi_${TIMESTAMP}.sql.gz"

echo "[BACKUP] Sauvegarde de ${DB_NAME} depuis le conteneur ${CONTAINER_NAME}..."
docker exec "${CONTAINER_NAME}" pg_dump -U "${DB_USER}" -d "${DB_NAME}" --clean --if-exists \
  | gzip -9 > "${OUTPUT_FILE}"

# Empreinte SHA-256 pour vérification d'intégrité
sha256sum "${OUTPUT_FILE}" > "${OUTPUT_FILE}.sha256"

# Réplication hors-site optionnelle (Cloudflare R2 / S3 / Backblaze B2 via rclone)
if [ -n "${OFFSITE_REMOTE}" ]; then
  if command -v rclone >/dev/null 2>&1; then
    UPLOAD_FILE="${OUTPUT_FILE}"
    TEMP_ENC_FILE=""
    if [ -n "${ENC_PASSPHRASE}" ] && command -v openssl >/dev/null 2>&1; then
      TEMP_ENC_FILE="${OUTPUT_FILE}.enc"
      ENC_PASSPHRASE="${ENC_PASSPHRASE}" openssl enc -aes-256-cbc -pbkdf2 -salt -in "${OUTPUT_FILE}" -out "${TEMP_ENC_FILE}" -pass env:ENC_PASSPHRASE
      sha256sum "${TEMP_ENC_FILE}" > "${TEMP_ENC_FILE}.sha256"
      UPLOAD_FILE="${TEMP_ENC_FILE}"
    fi
    echo "[BACKUP-OFFSITE] Envoi vers ${OFFSITE_REMOTE}/manual/..."
    if rclone copy "${UPLOAD_FILE}" "${OFFSITE_REMOTE}/manual/" && rclone copy "${UPLOAD_FILE}.sha256" "${OFFSITE_REMOTE}/manual/"; then
      echo "[OK] Sauvegarde hors-site synchronisée vers ${OFFSITE_REMOTE}/manual/"
    else
      echo "[WARN] Échec de l'envoi hors-site vers ${OFFSITE_REMOTE} (la sauvegarde locale est intacte)."
    fi
    if [ -n "${TEMP_ENC_FILE}" ]; then
      rm -f "${TEMP_ENC_FILE}" "${TEMP_ENC_FILE}.sha256"
    fi
  else
    echo "[WARN] BACKUP_OFFSITE_RCLONE_REMOTE est défini mais 'rclone' n'est pas installé sur ce serveur."
  fi
fi

# Rotation des anciennes sauvegardes manuelles
find "${BACKUP_DIR}" -type f -name "njangi_*.sql.gz*" -mtime +"${KEEP_DAYS}" -delete

echo "[OK] Sauvegarde terminée : ${OUTPUT_FILE} ($(du -h "${OUTPUT_FILE}" | cut -f1))"
