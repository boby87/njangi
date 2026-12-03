#!/usr/bin/env bash
# Restauration d'une sauvegarde PostgreSQL Njangi (.sql.gz)
set -euo pipefail

if [ $# -lt 1 ]; then
  echo "Usage : $0 <chemin-vers-sauvegarde.sql.gz>"
  exit 1
fi

BACKUP_FILE="$1"
CONTAINER_NAME="${POSTGRES_CONTAINER:-njangi-postgres}"
DB_USER="${POSTGRES_USER:-njangi}"
DB_NAME="${POSTGRES_DB:-njangi}"

if [ ! -f "${BACKUP_FILE}" ]; then
  echo "[ERREUR] Fichier introuvable : ${BACKUP_FILE}"
  exit 1
fi

if [ -f "${BACKUP_FILE}.sha256" ]; then
  echo "[CHECK] Vérification de l'empreinte SHA-256..."
  sha256sum -c "${BACKUP_FILE}.sha256"
fi

echo "[RESTORE] Restauration de ${BACKUP_FILE} dans ${DB_NAME} (${CONTAINER_NAME})..."
gunzip -c "${BACKUP_FILE}" | docker exec -i "${CONTAINER_NAME}" psql -U "${DB_USER}" -d "${DB_NAME}"
echo "[OK] Restauration terminée avec succès."
