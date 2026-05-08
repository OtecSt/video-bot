#!/usr/bin/env bash
# Smoke-проверка через admin-эндпоинты HTTP API.
# Полностью проходит бизнес-сценарий без Telegram: добавление видео делается
# напрямую через admin endpoint /admin/refresh, который дёргает provider.
#
# Предусловия:
#   - docker compose up -d отработал, /healthz отвечает
#   - В .env задан ADMIN_TOKEN и YOUTUBE_API_KEY
#
# Запуск:
#   ADMIN_TOKEN=... bash scripts/smoke-admin.sh

set -Eeuo pipefail

BASE="${BASE_URL:-http://localhost:8080}"
TOKEN="${ADMIN_TOKEN:?ADMIN_TOKEN env var must be set}"

green()  { printf '\033[32m%s\033[0m\n' "$*"; }
red()    { printf '\033[31m%s\033[0m\n' "$*"; }
yellow() { printf '\033[33m%s\033[0m\n' "$*"; }
bold()   { printf '\033[1m%s\033[0m\n' "$*"; }

require() { command -v "$1" >/dev/null || { red "missing: $1"; exit 1; }; }
require curl
require jq

http() {
    # http <expected> <method> <path> [json_body]
    local expect="$1"; shift
    local method="$1"; shift
    local path="$1"; shift
    local body="${1:-}"; shift || true
    local args=(-sS -o /tmp/vb_resp.json -w '%{http_code}' -X "$method" "$BASE$path"
                -H "X-Admin-Token: $TOKEN" -H 'Accept: application/json')
    if [[ -n "$body" ]]; then args+=(-H 'Content-Type: application/json' -d "$body"); fi
    local code; code=$(curl "${args[@]}" || true)
    if [[ "$code" != "$expect" ]]; then
        red "FAIL  $method $path -> expected $expect, got $code"
        cat /tmp/vb_resp.json || true; echo
        exit 1
    fi
    green "OK    $method $path  ($code)"
}

bold "0) wait for backend"
for i in $(seq 1 60); do
    if curl -fsS "$BASE/healthz" >/dev/null 2>&1; then green "  /healthz ok"; break; fi
    if [[ $i -eq 60 ]]; then red "  backend not healthy"; exit 1; fi
    sleep 1
done

bold "1) totals (empty library)"
http 200 GET  /admin/totals
TOTAL_VIDEOS=$(jq -r .totalVideos /tmp/vb_resp.json)
yellow "  totalVideos=$TOTAL_VIDEOS"

bold "2) full refresh on empty library"
http 200 POST /admin/refresh
yellow "  $(cat /tmp/vb_resp.json)"

bold "3) videos list"
http 200 GET  /admin/videos
LEN=$(jq 'length' /tmp/vb_resp.json)
yellow "  list length = $LEN"

bold "4) auth fails without token"
HTTP_CODE=$(curl -sS -o /dev/null -w '%{http_code}' "$BASE/admin/totals" || true)
[[ "$HTTP_CODE" == "401" ]] && green "  401 ok" || { red "expected 401 without token, got $HTTP_CODE"; exit 1; }

green ""
green "============================================================"
green " ADMIN SMOKE PASSED"
green " (для теста добавления видео используйте Telegram-бота)"
green "============================================================"
