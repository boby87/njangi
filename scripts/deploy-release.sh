#!/usr/bin/env bash
# Déploiement atomique d'une release immuable (GHCR) sur LuxVps avec healthchecks,
# smoke-checks HTTPS et rollback automatique vers la dernière release saine.
set -euo pipefail

TARGET_TAG="${1:?Usage: deploy-release.sh <IMAGE_TAG> [SKIP_BACKUP=false] [RELOAD_CADDY=false]}"
SKIP_BACKUP="${2:-false}"
RELOAD_CADDY="${3:-false}"

APP_SERVICES=(
  eureka-server
  api-gateway
  ms-identite
  ms-gouvernance
  ms-finances
  ms-engagement
  njanki-web
)

APP_CONTAINERS=(
  njangi-eureka-server
  njangi-gateway
  njangi-ms-identite
  njangi-ms-gouvernance
  njangi-ms-finances
  njangi-ms-engagement
  njangi-web
)

COMPOSE_ARGS=(--env-file .env.prod -f docker-compose.prod.yml)
if [ -f "docker-compose.luxvps.yml" ]; then
  COMPOSE_ARGS+=(-f docker-compose.luxvps.yml)
fi

WEB_DOMAIN="$(grep -E '^WEB_DOMAIN=' .env.prod | tail -n 1 | cut -d= -f2- || true)"
WEB_DOMAIN="${WEB_DOMAIN:-njangi.kopsdev.com}"

PREVIOUS_TAG=""
if [ -f ".last_good_release" ]; then
  PREVIOUS_TAG="$(tr -d '[:space:]' < .last_good_release)"
fi

echo "==> Release cible : ${TARGET_TAG} (dernière release saine : ${PREVIOUS_TAG:-aucune})"

wait_all_healthy() {
  local max_attempts="${1:-30}"
  for i in $(seq 1 "${max_attempts}"); do
    local unhealthy=""
    for c in "${APP_CONTAINERS[@]}"; do
      local status
      status="$(docker inspect --format '{{if .State.Health}}{{.State.Health.Status}}{{else}}{{.State.Status}}{{end}}' "${c}" 2>/dev/null || echo "missing")"
      if [ "${status}" != "healthy" ]; then
        unhealthy="${unhealthy} ${c}=${status}"
      fi
    done
    if [ -z "${unhealthy}" ]; then
      echo "[OK] Les 7 services applicatifs Njangi sont healthy ($((i * 5))s)."
      return 0
    fi
    echo "   Attente healthchecks ($((i * 5))s/$((max_attempts * 5))s) :${unhealthy}"
    sleep 5
  done
  echo "[ERREUR] Timeout healthcheck :${unhealthy:-inconnu}"
  return 1
}

run_smoke_checks() {
  local base_url="https://${WEB_DOMAIN}"
  echo "==> Smoke-checks HTTPS publics sur ${base_url}"

  # Attendre la synchronisation Eureka -> API Gateway (jusqu'à 45s)
  local auth_code="000"
  local blason_code="000"
  for i in $(seq 1 9); do
    auth_code="$(curl -sS --max-time 10 -o /dev/null -w '%{http_code}' "${base_url}/api/v1/auth/social/config" || echo "000")"
    blason_code="$(curl -sS --max-time 10 -o /dev/null -w '%{http_code}' "${base_url}/api/v1/groupes/00000000-0000-0000-0000-000000000000/blason" || echo "000")"
    if [ "${auth_code}" = "200" ] && [ "${blason_code}" = "404" ]; then
      break
    fi
    echo "   Warmup routage Eureka/Gateway ($((i * 5))s) : auth=${auth_code}, blason=${blason_code}"
    sleep 5
  done

  local home_code
  home_code="$(curl -sS --max-time 10 -o /dev/null -w '%{http_code}' "${base_url}/" || echo "000")"
  local swagger_code
  swagger_code="$(curl -sS --max-time 10 -o /dev/null -w '%{http_code}' "${base_url}/swagger-ui/index.html" || echo "000")"

  echo "   GET /                                -> HTTP ${home_code} (attendu: 200)"
  echo "   GET /api/v1/auth/social/config       -> HTTP ${auth_code} (attendu: 200)"
  echo "   GET /api/v1/groupes/.../blason       -> HTTP ${blason_code} (attendu: 404)"
  echo "   GET /swagger-ui/index.html           -> HTTP ${swagger_code} (attendu: != 200)"

  if [ "${home_code}" != "200" ] || [ "${auth_code}" != "200" ] || [ "${blason_code}" != "404" ] || [ "${swagger_code}" = "200" ]; then
    echo "[ERREUR] Échec des smoke-checks post-déploiement."
    return 1
  fi
  echo "[OK] Tous les smoke-checks HTTPS production sont verts."
  return 0
}

rollback_if_possible() {
  echo "!!! ÉCHEC DU DÉPLOIEMENT DE ${TARGET_TAG} — DIAGNOSTIC !!!"
  for c in "${APP_CONTAINERS[@]}"; do
    local st
    st="$(docker inspect --format '{{if .State.Health}}{{.State.Health.Status}}{{else}}{{.State.Status}}{{end}}' "${c}" 2>/dev/null || echo "missing")"
    if [ "${st}" != "healthy" ]; then
      echo "--- Logs récents de ${c} (${st}) ---"
      docker logs --tail=40 "${c}" 2>&1 || true
    fi
  done

  if [ -n "${PREVIOUS_TAG}" ] && [ "${PREVIOUS_TAG}" != "${TARGET_TAG}" ]; then
    echo "==> ROLLBACK AUTOMATIQUE vers ${PREVIOUS_TAG}"
    export IMAGE_TAG="${PREVIOUS_TAG}"
    docker compose "${COMPOSE_ARGS[@]}" pull "${APP_SERVICES[@]}" || true
    docker compose "${COMPOSE_ARGS[@]}" up -d --no-build "${APP_SERVICES[@]}"
    wait_all_healthy 24 || echo "[ALERTE] Le rollback n'a pas encore retrouvé tous les conteneurs healthy."
  else
    echo "[INFO] Aucune release précédente distincte disponible dans .last_good_release pour rollback."
  fi
  exit 1
}

# 1. Sauvegarde PostgreSQL pré-déploiement
if [ "${SKIP_BACKUP}" != "true" ] && docker ps --format '{{.Names}}' | grep -q '^njangi-postgres$'; then
  echo "==> 1. Sauvegarde PostgreSQL pré-déploiement"
  chmod +x scripts/backup-postgres.sh
  ./scripts/backup-postgres.sh
fi

# 2. Pull des 7 images immuables depuis GHCR (zéro compilation sur le serveur)
echo "==> 2. Téléchargement des images GHCR (${TARGET_TAG})"
export IMAGE_TAG="${TARGET_TAG}"
docker compose "${COMPOSE_ARGS[@]}" pull "${APP_SERVICES[@]}"

# 3. Mise à jour contrôlée des services applicatifs (sans toucher postgres/kafka/monitoring/angular22)
echo "==> 3. Redémarrage des 7 services applicatifs (--no-build)"
docker compose "${COMPOSE_ARGS[@]}" up -d --no-build "${APP_SERVICES[@]}"

if [ "${RELOAD_CADDY}" = "true" ]; then
  echo "==> 3b. Rechargement de Caddy (Caddyfile modifié)"
  docker compose "${COMPOSE_ARGS[@]}" up -d --force-recreate --no-deps caddy
fi

# 4. Healthchecks + Smoke-checks avec rollback automatique si échec
echo "==> 4. Vérification santé des conteneurs et smoke-checks"
if ! wait_all_healthy 30 || ! run_smoke_checks; then
  rollback_if_possible
fi

# 5. Enregistrement de la release saine & nettoyage disque
printf '%s\n' "${TARGET_TAG}" > .last_good_release
docker image prune -f --filter "until=168h" >/dev/null 2>&1 || true

echo "==> Statut final de la stack LuxVps :"
docker compose "${COMPOSE_ARGS[@]}" ps --format 'table {{.Name}}\t{{.Status}}'
echo "[SUCCÈS] Release ${TARGET_TAG} déployée et validée en production."
