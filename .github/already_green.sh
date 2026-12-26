#!/usr/bin/env bash
# already_green.sh <workflow.yml> [pathspec…]: War genau dieser Code in diesem Workflow schon grün?
# Ohne Pfade gelten die, bei denen der Workflow selbst startet (on: push: paths).
# Schreibt skip=true/false in $GITHUB_OUTPUT. Im Zweifel und bei jedem Fehler: false, also testen.
set -uo pipefail
flow=$1; shift
answer() { echo "$2"; echo "skip=$1" >> "${GITHUB_OUTPUT:-/dev/stdout}"; exit 0; }
# Von Hand gestartete Läufe und Pull Requests prüfen immer alles
[ "${GITHUB_EVENT_NAME:-}" = push ] || answer false "Kein Push – es wird getestet"
if [ $# = 0 ]; then
  while read -r p; do set -- "$@" ":(glob)$p"; done < <(awk '/^    paths:/{on=1;next} on&&/^      - /{sub(/^      - /,"");print;next} on{exit}' ".github/workflows/$flow")
  [ $# -gt 0 ] || answer false "Keine Pfade gefunden – es wird getestet"
fi
code=$(git log -1 --format=%H -- "$@") && [ -n "$code" ] || answer false "Kein passender Commit gefunden – es wird getestet"
# Ab dem letzten Commit, der die geprüften Dateien geändert hat, ist ihr Inhalt bis HEAD gleich
for c in $code $(git rev-list --reverse "$code..HEAD" | head -30); do
  id=$(gh api "repos/$GITHUB_REPOSITORY/actions/workflows/$flow/runs?head_sha=$c&status=success&per_page=1" --jq '.workflow_runs[0].id // empty') || answer false "GitHub antwortet nicht – es wird getestet"
  [ -n "$id" ] && answer true "Dieser Code war schon grün: https://github.com/$GITHUB_REPOSITORY/actions/runs/$id"
done
answer false "Für diesen Code gibt es noch keinen grünen Lauf"
