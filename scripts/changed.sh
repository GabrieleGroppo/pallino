#!/usr/bin/env bash
# What CI has to do for this commit, as "name=true|false" lines (.github/workflows/ci.yml): the parts of the repository
# that changed, and the versions to publish. Everything it doesn't name is left alone.
#   scripts/changed.sh             in CI: the commit to compare with comes from the event and the branch, as below
#   scripts/changed.sh <commit>    on the computer: what changed since that commit
#
# Compared with what:
# - main, release/* and hotfix/*: each part with its own last version (v* for Android, cloud-v* for the server and the
#   web). A version not out yet is checked in full; a part that is as it was released is left alone.
# - dev and the other branches: the last commit whose CI was green on that branch, so nothing a cancelled or failed run
#   left behind is missed; on a new branch, where it left dev.
# - by hand (workflow_dispatch), or in doubt: everything.
# shellcheck disable=SC2034 # the answers are read by name, in the last line
set -euo pipefail
cd "$(dirname "$0")/.."

# what each part is made of; docs/, the skills and the root's documents belong to none
shared='core gradle gradlew gradle.properties build.gradle.kts settings.gradle.kts .github/workflows/ci.yml scripts/changed.sh'
android_paths="android $shared .github/workflows/android.yml"
web_paths="web android/app/schemas $shared .github/workflows/web.yml"
cloud_paths="cloud .doco-cd.yml .github/release-db.compose.yaml .github/workflows/ci.yml .github/workflows/cloud.yml .github/workflows/cloud-release.yml scripts/changed.sh"
site_paths="site .github/workflows/site.yml"

android_version=$(sed -n 's/.*versionName = "\([^"]*\)".*/\1/p' android/app/build.gradle.kts)
cloud_version=$(sed -n 's/^const Number = "\(.*\)"$/\1/p' cloud/internal/version/version.go)

commit() { git rev-parse -q --verify "$1^{commit}" 2>/dev/null || true; }
# changed <commit> <paths…>: true when one of them differs from that commit, or there is no commit to compare with.
# Documents don't count for Android: no test reads them, and an APK for a line of text is of no use.
changed() {
  local base=$1; shift
  if [ -z "$base" ] || [ -n "$(git diff --name-only "$base" HEAD -- "$@" ':(exclude)android/*.md' | sed -n 1p)" ]; then echo true; else echo false; fi
}
# is_new <tag>: that version isn't out: no such tag, or it is on this very commit (main, pushed together with its tag)
is_new() { local at; at=$(commit "refs/tags/$1"); [ -z "$at" ] || [ "$at" = "$(commit HEAD)" ]; }
last_green() {  # the last commit of this branch whose CI was green, if HEAD comes from it
  local sha
  sha=$(gh api "repos/$GITHUB_REPOSITORY/actions/workflows/ci.yml/runs?branch=$GITHUB_REF_NAME&event=push&status=success&per_page=1" \
    --jq '.workflow_runs[0].head_sha // empty' 2>/dev/null) || return 0
  if [ -n "$sha" ] && git merge-base --is-ancestor "$sha" HEAD 2>/dev/null; then echo "$sha"; fi
}

android_new=false cloud_new=false
branch=${GITHUB_REF_NAME:-}
if [ $# -gt 0 ]; then
  base=$(commit "$1")
  [ -n "$base" ] || { echo "changed: no commit $1" >&2; exit 1; }
  android_base=$base cloud_base=$base site_base=$base
else
  case "${GITHUB_EVENT_NAME:-}:$branch" in
    push:main | push:release/* | push:hotfix/*)
      android_base=$(commit "refs/tags/v$android_version") cloud_base=$(commit "refs/tags/cloud-v$cloud_version")
      if is_new "v$android_version"; then android_new=true android_base=""; fi
      if is_new "cloud-v$cloud_version"; then cloud_new=true cloud_base=""; fi
      site_base=$(last_green)
      ;;
    push:*)
      base=$(last_green)
      if [ -z "$base" ] && [ "$branch" != dev ]; then base=$(git merge-base origin/dev HEAD || true); fi
      android_base=$base cloud_base=$base site_base=$base
      ;;
    pull_request:*)
      base=$(git merge-base "origin/$GITHUB_BASE_REF" HEAD || true)
      android_base=$base cloud_base=$base site_base=$base
      ;;
    *) android_base="" cloud_base="" site_base="" ;;
  esac
fi

# shellcheck disable=SC2086 # the lists are words
{
  android=$(changed "$android_base" $android_paths)
  web=$(changed "$cloud_base" $web_paths) # the web comes out with the server, under its version
  cloud=$(changed "$cloud_base" $cloud_paths)
  site=$(changed "$site_base" $site_paths)
}
for name in android web cloud site android_new cloud_new; do echo "$name=${!name}"; done
