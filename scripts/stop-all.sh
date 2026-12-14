#!/usr/bin/env bash
# Stops what scripts/start-all.sh started.
#
#   ./scripts/stop-all.sh                  # every service and the frontend; Postgres keeps running
#   ./scripts/stop-all.sh doctor-service   # only these
#   ./scripts/stop-all.sh --with-db        # also stop the Postgres container (data is kept)
set -uo pipefail

ROOT="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
LOG_DIR="$ROOT/logs"
NAMES=(api-gateway appointment-service patient-service doctor-service auth-service frontend)

WITH_DB=0
SELECTED=()
for arg in "$@"; do
  case $arg in
    --with-db) WITH_DB=1 ;;
    *) SELECTED+=("$arg") ;;
  esac
done
((${#SELECTED[@]})) || SELECTED=("${NAMES[@]}")

stop() {
  local name=$1 pidfile="$LOG_DIR/$1.pid" pid
  if [[ ! -f $pidfile ]]; then
    echo "  • $name: kayıt yok (start-all.sh ile başlatılmamış)"; return
  fi
  pid=$(cat "$pidfile")
  if ! kill -0 "$pid" 2>/dev/null; then
    echo "  • $name zaten durmuş"; rm -f "$pidfile"; return
  fi

  if ! kill -0 -- "-$pid" 2>/dev/null; then
    echo "  ✗ $name: $pid bir süreç grubu değil, durdurulamadı (ps -p $pid ile kontrol edin)" >&2; return
  fi

  # The pid leads its own process group (setsid in start-all.sh): stop the whole group,
  # otherwise the java/node child of mvnw/vite would keep running.
  kill -TERM -- "-$pid" 2>/dev/null
  for _ in $(seq 1 20); do
    kill -0 -- "-$pid" 2>/dev/null || break
    sleep 1
  done
  if kill -0 -- "-$pid" 2>/dev/null; then
    kill -KILL -- "-$pid" 2>/dev/null
    echo "  ✓ $name durduruldu (zorla)"
  else
    echo "  ✓ $name durduruldu"
  fi
  rm -f "$pidfile"
}

echo "▶ Servisler durduruluyor"
for name in "${SELECTED[@]}"; do stop "$name"; done

if ((WITH_DB)); then
  echo "▶ Postgres durduruluyor (veriler volume'de kalır)"
  docker compose -f "$ROOT/docker-compose.yaml" stop postgres >/dev/null && echo "  ✓ Postgres durduruldu"
fi
