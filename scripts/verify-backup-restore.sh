#!/usr/bin/env bash
# =============================================================================
# Test non-destructif de sauvegarde & restauration PostgreSQL (LuxVps)
# Crée un dump frais, le restaure dans une base temporaire `njangi_restore_test`,
# vérifie les 4 schémas métier + versions Flyway, puis supprime la base temporaire.
# =============================================================================
set -euo pipefail

CONTAINER="${PG_CONTAINER:-njangi-postgres}"
PG_USER="${POSTGRES_USER:-njangi}"
PG_DB="${POSTGRES_DB:-njangi}"
TEST_DB="njangi_restore_test"
TMP_DUMP="/tmp/njangi-verify-backup-$(date +%Y%m%d%H%M%S).sql.gz"

cleanup() {
  docker exec "$CONTAINER" psql -U "$PG_USER" -d postgres -c "DROP DATABASE IF EXISTS ${TEST_DB};" >/dev/null 2>&1 || true
  rm -f "$TMP_DUMP"
}
trap cleanup EXIT

echo "==> 1. Génération d'un dump PostgreSQL compressé..."
docker exec "$CONTAINER" pg_dump -U "$PG_USER" -d "$PG_DB" | gzip > "$TMP_DUMP"
DUMP_SIZE=$(du -h "$TMP_DUMP" | awk '{print $1}')
echo "    Dump généré : $TMP_DUMP ($DUMP_SIZE)"

echo "==> 2. Restauration dans la base temporaire $TEST_DB..."
docker exec "$CONTAINER" psql -U "$PG_USER" -d postgres -c "DROP DATABASE IF EXISTS ${TEST_DB};" >/dev/null
docker exec "$CONTAINER" psql -U "$PG_USER" -d postgres -c "CREATE DATABASE ${TEST_DB} OWNER ${PG_USER};" >/dev/null
gunzip -c "$TMP_DUMP" | docker exec -i "$CONTAINER" psql -v ON_ERROR_STOP=1 -U "$PG_USER" -d "$TEST_DB" >/dev/null

echo "==> 3. Vérification des 4 schémas et versions Flyway..."
docker exec "$CONTAINER" psql -U "$PG_USER" -d "$TEST_DB" -c "
  SELECT 'identite'    AS schema, max(version) AS flyway_v FROM identite.flyway_schema_history WHERE success = true
  UNION ALL
  SELECT 'gouvernance' AS schema, max(version) AS flyway_v FROM gouvernance.flyway_schema_history WHERE success = true
  UNION ALL
  SELECT 'finances'    AS schema, max(version) AS flyway_v FROM finances.flyway_schema_history WHERE success = true
  UNION ALL
  SELECT 'engagement'  AS schema, max(version) AS flyway_v FROM engagement.flyway_schema_history WHERE success = true;
"

echo "==> ✅ Test de sauvegarde & restauration réussi (base temporaire nettoyée)."
