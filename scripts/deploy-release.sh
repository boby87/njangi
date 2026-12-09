#!/usr/bin/env bash
# Déploiement sélectif d'images immuables (GHCR) sur LuxVps avec tags par service,
# healthchecks, smoke-checks HTTPS et rollback automatique ciblé.
set -euo pipefail

TARGET_TAG="${1:?Usage: deploy-release.sh <IMAGE_TAG> [SKIP_BACKUP=false] [RELOAD_CADDY=false] [TARGET_SERVICES=all]}"
SKIP_BACKUP="${2:-false}"
RELOAD_CADDY="${3:-false}"
TARGET_SERVICES_RAW="${4:-all}"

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

# ---------------------------------------------------------------------------
# Gestion des tags indépendants par service (.release_tags.env)
# ---------------------------------------------------------------------------
TAGS_FILE=".release_tags.env"
PREV_TAGS_FILE=".release_tags.prev.env"
DEFAULT_BASE_TAG="${PREVIOUS_TAG:-latest}"

service_tag_var() {
  case "$1" in
    eureka-server) echo "EUREKA_SERVER_TAG" ;;
    api-gateway) echo "API_GATEWAY_TAG" ;;
    ms-identite) echo "MS_IDENTITE_TAG" ;;
    ms-gouvernance) echo "MS_GOUVERNANCE_TAG" ;;
    ms-finances) echo "MS_FINANCES_TAG" ;;
    ms-engagement) echo "MS_ENGAGEMENT_TAG" ;;
    njanki-web) echo "NJANKI_WEB_TAG" ;;
    *) echo "ERREUR: service inconnu '$1'" >&2; exit 1 ;;
  esac
}

load_tag_file() {
  local file="$1"
  export EUREKA_SERVER_TAG="${DEFAULT_BASE_TAG}"
  export API_GATEWAY_TAG="${DEFAULT_BASE_TAG}"
  export MS_IDENTITE_TAG="${DEFAULT_BASE_TAG}"
  export MS_GOUVERNANCE_TAG="${DEFAULT_BASE_TAG}"
  export MS_FINANCES_TAG="${DEFAULT_BASE_TAG}"
  export MS_ENGAGEMENT_TAG="${DEFAULT_BASE_TAG}"
  export NJANKI_WEB_TAG="${DEFAULT_BASE_TAG}"
  if [ -f "${file}" ]; then
    set -a
    # shellcheck disable=SC1090
    source "${file}"
    set +a
  fi
}

write_tag_file() {
  local file="$1"
  cat > "${file}" <<EOF
EUREKA_SERVER_TAG=${EUREKA_SERVER_TAG}
API_GATEWAY_TAG=${API_GATEWAY_TAG}
MS_IDENTITE_TAG=${MS_IDENTITE_TAG}
MS_GOUVERNANCE_TAG=${MS_GOUVERNANCE_TAG}
MS_FINANCES_TAG=${MS_FINANCES_TAG}
MS_ENGAGEMENT_TAG=${MS_ENGAGEMENT_TAG}
NJANKI_WEB_TAG=${NJANKI_WEB_TAG}
EOF
}

load_tag_file "${TAGS_FILE}"
write_tag_file "${PREV_TAGS_FILE}"

# Résoudre la liste des services à mettre à jour
DEPLOY_SERVICES=()
NEEDS_DB_BACKUP="false"

if [ "${TARGET_SERVICES_RAW}" = "all" ]; then
  DEPLOY_SERVICES=("${APP_SERVICES[@]}")
  NEEDS_DB_BACKUP="true"
elif [ "${TARGET_SERVICES_RAW}" = "none" ] || [ -z "${TARGET_SERVICES_RAW}" ]; then
  DEPLOY_SERVICES=()
else
  IFS=',' read -ra RAW_LIST <<< "${TARGET_SERVICES_RAW}"
  for raw in "${RAW_LIST[@]}"; do
    svc="$(echo "${raw}" | tr -d '[:space:]')"
    [ -z "${svc}" ] && continue
    # Valider le nom du service
    service_tag_var "${svc}" >/dev/null
    DEPLOY_SERVICES+=("${svc}")
    case "${svc}" in
      ms-identite|ms-gouvernance|ms-finances|ms-engagement)
        NEEDS_DB_BACKUP="true"
        ;;
    esac
  done
fi

for svc in "${DEPLOY_SERVICES[@]}"; do
  var_name="$(service_tag_var "${svc}")"
  export "${var_name}=${TARGET_TAG}"
done

echo "==> Release cible : ${TARGET_TAG} | Services ciblés : ${DEPLOY_SERVICES[*]:-aucun (infra/config)} (dernière release saine : ${PREVIOUS_TAG:-aucune})"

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

  if [ -f "${PREV_TAGS_FILE}" ] && [ "${#DEPLOY_SERVICES[@]}" -gt 0 ]; then
    echo "==> ROLLBACK AUTOMATIQUE ciblé sur : ${DEPLOY_SERVICES[*]}"
    load_tag_file "${PREV_TAGS_FILE}"
    docker compose "${COMPOSE_ARGS[@]}" pull "${DEPLOY_SERVICES[@]}" || true
    docker compose "${COMPOSE_ARGS[@]}" up -d --no-build --no-deps "${DEPLOY_SERVICES[@]}"
    wait_all_healthy 24 || echo "[ALERTE] Le rollback n'a pas encore retrouvé tous les conteneurs healthy."
  else
    echo "[INFO] Aucun état précédent disponible pour rollback."
  fi
  exit 1
}

# 1. Sauvegarde PostgreSQL pré-déploiement (uniquement si un MS BDD est mis à jour)
if [ "${SKIP_BACKUP}" != "true" ] && [ "${NEEDS_DB_BACKUP}" = "true" ] && docker ps --format '{{.Names}}' | grep -q '^njangi-postgres$'; then
  echo "==> 1. Sauvegarde PostgreSQL pré-déploiement"
  chmod +x scripts/backup-postgres.sh
  ./scripts/backup-postgres.sh
else
  echo "==> 1. Sauvegarde PostgreSQL ignorée (aucun microservice BDD modifié ou skip_backup=true)"
fi

# 2. Pull & redémarrage ciblé uniquement sur les services modifiés
if [ "${#DEPLOY_SERVICES[@]}" -gt 0 ]; then
  echo "==> 2. Téléchargement sélectif des images GHCR (${TARGET_TAG}) : ${DEPLOY_SERVICES[*]}"
  docker compose "${COMPOSE_ARGS[@]}" pull "${DEPLOY_SERVICES[@]}"

  if [ "${TARGET_SERVICES_RAW}" = "all" ]; then
    echo "==> 3. Redémarrage complet ordonné (--no-build) : ${DEPLOY_SERVICES[*]}"
    docker compose "${COMPOSE_ARGS[@]}" up -d --no-build "${DEPLOY_SERVICES[@]}"
  else
    echo "==> 3. Redémarrage ciblé (--no-build --no-deps) : ${DEPLOY_SERVICES[*]}"
    docker compose "${COMPOSE_ARGS[@]}" up -d --no-build --no-deps "${DEPLOY_SERVICES[@]}"
  fi
else
  echo "==> 2-3. Synchronisation de la configuration Docker Compose (aucune image modifiée)"
  docker compose "${COMPOSE_ARGS[@]}" up -d --no-build "${APP_SERVICES[@]}"
fi

if [ "${RELOAD_CADDY}" = "true" ]; then
  echo "==> 3b. Rechargement de Caddy (Caddyfile modifié)"
  docker compose "${COMPOSE_ARGS[@]}" up -d --force-recreate --no-deps caddy
fi

# 4. Healthchecks + Smoke-checks avec rollback automatique si échec
echo "==> 4. Vérification santé des conteneurs et smoke-checks"
if ! wait_all_healthy 30 || ! run_smoke_checks; then
  rollback_if_possible
fi

# 5. Enregistrement des tags actifs sains & nettoyage disque
write_tag_file "${TAGS_FILE}"
rm -f "${PREV_TAGS_FILE}"
printf '%s\n' "${TARGET_TAG}" > .last_good_release
docker image prune -f --filter "until=168h" >/dev/null 2>&1 || true

echo "==> Tags actifs en production :"
cat "${TAGS_FILE}"
echo "==> Statut final de la stack LuxVps :"
docker compose "${COMPOSE_ARGS[@]}" ps --format 'table {{.Name}}\t{{.Status}}'
echo "[SUCCÈS] Release sélective ${TARGET_TAG} (${DEPLOY_SERVICES[*]:-config}) déployée et validée en production."
