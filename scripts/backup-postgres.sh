#!/usr/bin/env bash
# Sauvegarde manuelle horodatée de PostgreSQL (4 schémas : identite, gouvernance, finances, engagement)
set -euo pipefail

BACKUP_DIR="${BACKUP_DIR:-./backups/postgres/manual}"
CONTAINER_NAME="${POSTGRES_CONTAINER:-njangi-postgres}"
DB_USER="${POSTGRES_USER:-njangi}"
DB_NAME="${POSTGRES_DB:-njangi}"
KEEP_DAYS="${KEEP_DAYS:-14}"

mkdir -p "${BACKUP_DIR}"
TIMESTAMP="$(date +%Y%m%d_%H%M%S)"
OUTPUT_FILE="${BACKUP_DIR}/njangi_${TIMESTAMP}.sql.gz"

echo "[BACKUP] Sauvegarde de ${DB_NAME} depuis le conteneur ${CONTAINER_NAME}..."
docker exec -t "${CONTAINER_NAME}" pg_dump -U "${DB_USER}" -d "${DB_NAME}" --clean --if-exists \
  | gzip -9 > "${OUTPUT_FILE}"

# Empreinte SHA-256 pour vérification d'intégrité
sha256sum "${OUTPUT_FILE}" > "${OUTPUT_FILE}.sha256"

# Rotation des anciennes sauvegardes manuelles
find "${BACKUP_DIR}" -type f -name "njangi_*.sql.gz*" -mtime +"${KEEP_DAYS}" -delete

echo "[OK] Sauvegarde terminée : ${OUTPUT_FILE} ($(du -h "${OUTPUT_FILE}" | cut -f1))"
