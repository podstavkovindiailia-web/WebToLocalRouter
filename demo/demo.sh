#!/usr/bin/env bash
# Starts both sides on this machine and checks that two subdomains reach two different containers.
# Stop and clean up: docker compose --profile agent down -v
set -euo pipefail
cd "$(dirname "$0")"

panel=http://admin.localhost:8088
cookies=$(mktemp)
trap 'rm -f "$cookies"' EXIT

request() { curl --silent --show-error --fail --noproxy '*' --cookie "$cookies" --cookie-jar "$cookies" "$@"; }
csrf() { request "$panel/api/session" | sed -E 's/.*"csrfToken":"([^"]+)".*/\1/'; }
field() { sed -E "s/.*\"$1\":\"?([^\",}]+).*/\1/"; }
post() { request -H "X-CSRF-TOKEN: $(csrf)" -H 'Content-Type: application/json' -d "$2" "$panel/api$1"; }
wait_for() { for _ in $(seq 60); do "$@" >/dev/null 2>&1 && return; sleep 1; done; echo "Timed out: $*" >&2; exit 1; }

docker compose --profile agent down --volumes 2>/dev/null
docker compose --profile agent build
docker compose up --detach
wait_for request "$panel/api/session"

request -H "X-CSRF-TOKEN: $(csrf)" -d 'username=admin&password=demo-password' "$panel/api/login"
agent=$(post /agents '{"name":"demo"}')
id=$(field id <<<"$agent")
for project in shop blog; do
  post /routes "{\"subdomain\":\"$project\",\"agentId\":$id,\"targetHost\":\"$project\",\"targetPort\":80,\"published\":true}" >/dev/null
done

W2L_AGENT_TOKEN=$(field token <<<"$agent") docker compose --profile agent up --detach agent

for project in shop blog; do
  wait_for request "http://$project.localhost:8088/"
  answer=$(request "http://$project.localhost:8088/" | head -1)
  echo "http://$project.localhost:8088 -> $answer"
  [[ $answer == "Name: $project" ]] || { echo "Expected the container $project" >&2; exit 1; }
done
echo "Public page: http://localhost:8088"
echo "Panel: $panel (admin / demo-password)"
