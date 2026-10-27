#!/usr/bin/env bash
# Publishes a branch: main moves forward to it (fast-forward only), is pushed, and the release workflow is
# followed to its end. Usage: scripts/ship.sh <branch>
set -euo pipefail
cd "$(dirname "$0")/.."
branch=${1:?usage: scripts/ship.sh <branch>}
git switch -q main
git merge --ff-only -q "$branch"
git push -q origin main
sleep 5
run=$(gh run list --branch main --limit 1 --json databaseId --jq '.[0].databaseId')
if gh run watch "$run" --exit-status --interval 15 >/dev/null 2>&1; then
  gh release view --json tagName,assets --jq '"released " + .tagName + ": " + ([.assets[].name] | join(", "))'
else
  echo "workflow run $run failed:"; gh run view "$run" --log-failed | tail -30; exit 1
fi
