#!/usr/bin/env bash
# Starts Postgres (docker compose), the backend services and the frontend dev server
# in the background, from the project root.
#
#   ./scripts/start-all.sh                       # everything
#   ./scripts/start-all.sh doctor-service frontend   # only these (Postgres is always ensured)
#
# Logs:  logs/<name>.log     PIDs: logs/<name>.pid     Stop: ./scripts/stop-all.sh
set -euo pipefail

ROOT="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
LOG_DIR="$ROOT/logs"
STARTUP_TIMEOUT=${STARTUP_TIMEOUT:-180}   # seconds to wait for all ports

# name:port, in start order (the gateway last, so its targets are already coming up)
ALL=(
  "auth-service:8081"
  "doctor-service:8084"
  "patient-service:8082"
  "appointment-service:8083"
  "api-gateway:8080"
  "frontend:5173"
)

port_of() { for e in "${ALL[@]}"; do [[ ${e%%:*} == "$1" ]] && { echo "${e##*:}"; return; }; done; return 1; }
listening() { ss -ltn 2>/dev/null | grep -q ":$1 "; }
running() { [[ -f "$LOG_DIR/$1.pid" ]] && kill -0 "$(cat "$LOG_DIR/$1.pid")" 2>/dev/null; }

# Which services: arguments, or all of them
if (($#)); then
  SELECTED=()
  for name in "$@"; do
    port_of "$name" >/dev/null || { echo "Bilinmeyen servis: $name" >&2; echo "Seçenekler: ${ALL[*]%%:*}" >&2; exit 2; }
    SELECTED+=("$name")
  done
else
  SELECTED=("${ALL[@]%%:*}")
fi

mkdir -p "$LOG_DIR"

# ---------- Postgres ----------
echo "▶ Postgres"
docker compose -f "$ROOT/docker-compose.yaml" up -d postgres >/dev/null 2>&1
for _ in $(seq 1 30); do
  [[ $(docker inspect -f '{{.State.Health.Status}}' medi-postgres 2>/dev/null) == healthy ]] && break
  sleep 1
done
[[ $(docker inspect -f '{{.State.Health.Status}}' medi-postgres 2>/dev/null) == healthy ]] \
  || { echo "  ✗ Postgres hazır olmadı (docker logs medi-postgres)" >&2; exit 1; }
echo "  ✓ hazır (5432)"

# ---------- services ----------
start() {
  local name=$1 port
  port=$(port_of "$name")

  if running "$name"; then
    echo "  • $name zaten çalışıyor (pid $(cat "$LOG_DIR/$name.pid"))"; STARTED+=("$name"); return
  fi
  if listening "$port"; then
    echo "  ✗ $name atlandı: $port portu başka bir süreç tarafından kullanılıyor" >&2
    SKIPPED+=("$name"); return
  fi

  # setsid: own process group, so stop-all.sh can stop mvnw/vite together with their children (java/node)
  if [[ $name == frontend ]]; then
    if ! command -v node >/dev/null && [[ -s "$HOME/.nvm/nvm.sh" ]]; then
      # shellcheck disable=SC1091
      source "$HOME/.nvm/nvm.sh" >/dev/null
    fi
    cd "$ROOT/frontend"
    setsid nohup node_modules/.bin/vite --port "$port" --strictPort >"$LOG_DIR/$name.log" 2>&1 &
  else
    cd "$ROOT/$name"
    setsid nohup ./mvnw -q spring-boot:run >"$LOG_DIR/$name.log" 2>&1 &
  fi
  # $! must be setsid's own pid (it becomes the group leader): only the command itself
  # may be backgrounded here, not a "cd && ..." list, or $! would be a wrapper subshell.
  echo $! >"$LOG_DIR/$name.pid"
  cd "$ROOT"
  STARTED+=("$name")
  echo "  … $name başlatıldı (pid $(cat "$LOG_DIR/$name.pid"), log: logs/$name.log)"
}

# ---------- common ----------
# Services run from their own folder (./mvnw spring-boot:run), where Maven looks for
# medirandevu-common in ~/.m2; install the current version there first.
needs_common=false
for name in "${SELECTED[@]}"; do if [[ $name != frontend ]]; then needs_common=true; fi; done
if $needs_common; then
  echo "▶ common"
  (cd "$ROOT" && ./mvnw -q -pl common install -DskipTests) \
    || { echo "  ✗ common derlenemedi" >&2; exit 1; }
  echo "  ✓ ~/.m2'ye kuruldu"
fi

echo "▶ Servisler"
STARTED=()
SKIPPED=()
for name in "${SELECTED[@]}"; do start "$name"; done

# ---------- wait until every port listens, or a process dies ----------
echo "▶ Hazır olmaları bekleniyor (en fazla ${STARTUP_TIMEOUT}s)"
pending=("${STARTED[@]}")
deadline=$((SECONDS + STARTUP_TIMEOUT))
failed=$(( ${#SKIPPED[@]} > 0 ))
while ((${#pending[@]})) && ((SECONDS < deadline)); do
  still=()
  for name in "${pending[@]}"; do
    port=$(port_of "$name")
    if listening "$port"; then
      echo "  ✓ $name  →  http://localhost:$port"
    elif [[ -f "$LOG_DIR/$name.pid" ]] && ! running "$name"; then
      echo "  ✗ $name başlarken kapandı. Son satırlar (logs/$name.log):" >&2
      tail -n 15 "$LOG_DIR/$name.log" | sed 's/^/      /' >&2
      failed=1
    else
      still+=("$name")
    fi
  done
  pending=("${still[@]}")
  ((${#pending[@]})) && sleep 1
done

for name in "${pending[@]}"; do
  echo "  ✗ $name ${STARTUP_TIMEOUT}s içinde hazır olmadı (logs/$name.log)" >&2
  failed=1
done

if ((failed)); then
  echo "Bazı servisler başlamadı. Çalışanları durdurmak için: ./scripts/stop-all.sh" >&2
  exit 1
fi
echo "Hepsi hazır. Uygulama: http://localhost:5173   Durdurmak için: ./scripts/stop-all.sh"
