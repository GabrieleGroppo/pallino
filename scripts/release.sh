#!/usr/bin/env bash
# Releases and hotfixes the GitFlow way, numbered with SemVer (.claude/skills/gitflow and semver say why).
# Two parts have a version, each its own: android (tags vX.Y.Z), and cloud, the server with the web app it serves (tags
# cloud-vX.Y.Z). One release can carry one of them or both.
#   scripts/release.sh start android X.Y.Z [cloud X.Y.Z]
#                                    release/android-X.Y.Z… from dev: versions set, each CHANGELOG's [Unreleased] dated
#   scripts/release.sh hotfix android|cloud
#                                    hotfix/<part>-X.Y.Z from main, Z = PATCH + 1: version set, a section to fill
#   scripts/release.sh finish        on release/* or hotfix/*: the gate (CI green on the branch), then main, the tags,
#                                    dev (or the open release), and the branch deleted
#   scripts/release.sh publish       main, dev and the tags pushed together; the run on main followed to its releases
#   scripts/release.sh status        the last versions, what waits on dev, the open branches
set -euo pipefail
cd "$(dirname "$0")/.."

gradle=android/app/build.gradle.kts
number_file=cloud/internal/version/version.go
deploy_file=cloud/deploy/compose.yaml # the images the host runs (cloud/docs/DEPLOY.md)
workflow=ci.yml
semver='^(0|[1-9][0-9]*)\.(0|[1-9][0-9]*)\.(0|[1-9][0-9]*)$'
parts='android cloud'

die() { echo "release: $*" >&2; exit 1; }
usage() { sed -n '2,12p' "$0" | sed 's/^# \{0,1\}//'; exit 2; }
is_above() { [ "$1" != "$2" ] && [ "$(printf '%s\n%s\n' "$1" "$2" | sort -V | tail -1)" = "$1" ]; }
clean() { git diff --quiet && git diff --cached --quiet || die "uncommitted changes: commit or stash them first"; }
none_open() { local open; open=$(git branch --list "$1/*" --format='%(refname:short)'); [ -z "$open" ] || die "$open is open already"; }

# --- the two parts ---
is_part() { [ "$1" = android ] || [ "$1" = cloud ]; }
prefix() { if [ "$1" = android ]; then echo v; else echo cloud-v; fi; }
title() { if [ "$1" = android ]; then echo Pallino; else echo "Pallino Cloud"; fi; }
changelogs() { if [ "$1" = android ]; then echo android/CHANGELOG.md; else echo cloud/CHANGELOG.md web/CHANGELOG.md; fi; }
last_tag() { git describe --tags --abbrev=0 --match "$(prefix "$1")[0-9]*" main 2>/dev/null || true; }
has_tag() { git rev-parse -q --verify "refs/tags/$(prefix "$1")$2" >/dev/null; }
# the version a part has in the files here; the server's is in three places, and they must agree
version_of() {
  if [ "$1" = android ]; then sed -n 's/.*versionName = "\([^"]*\)".*/\1/p' "$gradle"
  else sed -n 's/^const Number = "\(.*\)"$/\1/p' "$number_file"; fi
}
images() { sed -n -E 's/^x-(web-)?image: &(web-)?image .*:([^:]*)$/\3/p' "$deploy_file" | sort -u; }
# versionCode at a ref; before December 2026 the app was in app/
code_at() {
  { git show "$1:$gradle" 2>/dev/null || git show "$1:app/build.gradle.kts"; } | sed -n 's/.*versionCode = \([0-9]*\).*/\1/p'
}

set_version() {  # set_version <part> <version>
  local code
  if [ "$1" = android ]; then
    code=$(( $(code_at main) + 1 ))
    sed -i -E "s/(versionName = \")[^\"]*(\")/\1$2\2/; s/(versionCode = )[0-9]+/\1$code/" "$gradle"
  else
    sed -i -E "s/^(const Number = \")[^\"]*(\")$/\1$2\2/" "$number_file"
    sed -i -E "s#^(x-(web-)?image: &(web-)?image [^ ]+:)[^:]*\$#\1$2#" "$deploy_file"
    [ "$(images)" = "$2" ] || die "the version wasn't written in $deploy_file"
  fi
  [ "$(version_of "$1")" = "$2" ] || die "the version of $1 wasn't written"
}

# --- the changelogs ---
# the lines of <file> under "## [<name>]", up to the next "## " heading
section() { awk -v h="## [$2]" 'index($0, h) == 1 { on = 1; next } on && /^## / { exit } on' "$1" | sed '/./,$!d'; }
has_entries() {  # has_entries <part> <name>: one of its changelogs has a line there
  local file
  for file in $(changelogs "$1"); do if grep '^- ' <<<"$(section "$file" "$2")" >/dev/null; then return 0; fi; done
  return 1
}
notes() {  # notes <part> <version>: what its changelogs say of it, for the merge into main
  local file
  for file in $(changelogs "$1"); do section "$file" "$2"; done
}

# --- origin and CI, through gh's REST calls only: they work wherever gh api does ---
up_to_date() {  # the local branch has everything its copy on origin has
  git fetch -q origin "$1" 2>/dev/null || return 0
  git merge-base --is-ancestor "origin/$1" "$1" || die "$1 is behind origin/$1: git switch $1 && git merge --ff-only origin/$1"
}

run_of() {  # run_of <branch> <sha>: the id of CI's run for that commit, once it shows up
  local run=""
  for _ in $(seq 1 24); do
    run=$(gh api "repos/{owner}/{repo}/actions/workflows/$workflow/runs?branch=$1&head_sha=$2&event=push&per_page=1" --jq '.workflow_runs[0].id // empty' 2>/dev/null || true)
    [ -n "$run" ] && break
    sleep 5
  done
  [ -n "$run" ] || die "no CI run for $1 at ${2::7}"
  echo "$run"
}

follow() {  # follow <run> <what>: wait for it, and show what failed if it fails
  local state="" job
  echo "following CI run $1 ($2)…"
  while [ "${state%% *}" != completed ]; do
    [ -z "$state" ] || sleep 20
    state=$(gh api "repos/{owner}/{repo}/actions/runs/$1" --jq '.status + " " + (.conclusion // "")' || echo "unknown")
  done
  [ "$state" = "completed success" ] && return 0
  gh api "repos/{owner}/{repo}/actions/runs/$1/jobs?per_page=100" --jq '.jobs[] | select(.conclusion == "failure") | "\(.id) \(.name)"' |
    while read -r job; do
      echo "--- ${job#* }"
      gh api "repos/{owner}/{repo}/actions/jobs/${job%% *}/logs" | tail -30 || true
    done
  die "CI ended with '${state#* }': $2"
}

# the parts of this tree whose version isn't out yet, as "part version" lines
new_parts() {
  local part version
  for part in $parts; do
    version=$(version_of "$part")
    has_tag "$part" "$version" || echo "$part $version"
  done
}
named() { local name=""; while read -r part version; do name="$name-$part-$version"; done; echo "${name#-}"; }  # android-0.33.0-cloud-0.28.0

start() {
  local asked="" part version last file
  while [ $# -gt 0 ]; do
    part=$1 version=${2:-}
    is_part "$part" && [[ $version =~ $semver ]] || usage
    asked="$asked$part $version"$'\n'
    shift 2
  done
  [ -n "$asked" ] || usage
  clean; none_open release; up_to_date dev; git switch -q dev
  for part in $parts; do
    version=$(sed -n "s/^$part //p" <<<"$asked")
    if [ -z "$version" ]; then
      # main gets the whole of dev: what a part has there without a version would be on main and out of any release
      ! has_entries "$part" Unreleased || die "$part has lines under [Unreleased] too: give it a version in the same release"
      continue
    fi
    last=$(last_tag "$part"); last=${last#"$(prefix "$part")"}
    [ -z "$last" ] || is_above "$version" "$last" || die "$part $version is not above its last release, $last"
    ! has_tag "$part" "$version" || die "$(prefix "$part")$version exists already"
    has_entries "$part" Unreleased || die "$(changelogs "$part"): nothing under [Unreleased]: write what this release brings first"
  done
  git switch -q -c "release/$(printf %s "$asked" | named)" dev
  while read -r part version; do
    set_version "$part" "$version"
    for file in $(changelogs "$part"); do
      if grep '^- ' <<<"$(section "$file" Unreleased)" >/dev/null; then
        sed -i "s/^## \[Unreleased\]\$/## [Unreleased]\n\n## [$version] - $(date +%F)/" "$file"
      fi
    done
  done < <(printf %s "$asked")
  git commit -q -am "Version $(printf %s "$asked" | paste -sd, - | sed 's/,/, /g')"
  echo "$(git symbolic-ref --short HEAD): versions set, CHANGELOG dated."
  echo "Test it (the gitflow skill says how), commit fixes here, then: scripts/release.sh finish"
}

hotfix() {
  local part=${1:-} last version major minor patch file
  is_part "$part" || usage
  clean; none_open hotfix; up_to_date main
  last=$(last_tag "$part")
  [ -n "$last" ] || die "no $(prefix "$part")* tag on main: nothing released to fix yet"
  IFS=. read -r major minor patch <<<"${last#"$(prefix "$part")"}"
  version="$major.$minor.$((patch + 1))"
  git switch -q -c "hotfix/$part-$version" main
  set_version "$part" "$version"
  file=$part/CHANGELOG.md
  awk -v h="## [$version] - $(date +%F)" '
    !done && /^## \[/ && !/^## \[Unreleased\]/ { print h; print ""; print "### Fixed"; print ""; done = 1 }
    { print }
    END { if (!done) { print ""; print h; print ""; print "### Fixed" } }' "$file" >"$file.new"
  mv "$file.new" "$file"
  git commit -q -am "Version $part $version"
  echo "hotfix/$part-$version from $last. Fix the bug with a test that fails without the fix, describe it under"
  echo "[$version] ### Fixed in $file, commit, then: scripts/release.sh finish"
}

finish() {
  local branch kind new part version sha run target message
  branch=$(git symbolic-ref --short HEAD)
  case "$branch" in
    release/*) kind=Release ;;
    hotfix/*) kind=Hotfix ;;
    *) die "finish runs on a release/* or hotfix/* branch, not on $branch" ;;
  esac
  clean; up_to_date main; up_to_date dev
  new=$(new_parts)
  [ "${branch#*/}" = "$(named <<<"$new")" ] || die "the files say '$(named <<<"$new")' is new, the branch says ${branch#*/}"
  while read -r part version; do
    has_entries "$part" "$version" || die "$(changelogs "$part"): nothing under [$version]"
    if [ "$part" = android ]; then
      (( $(code_at HEAD) > $(code_at main) )) || die "versionCode $(code_at HEAD) must be above main's, $(code_at main)"
    else
      [ "$(images)" = "$version" ] || die "$deploy_file runs $(images | paste -sd' ' -), the branch says $version"
    fi
  done <<<"$new"
  # Whatever main has must be in the branch already, so main ends up with exactly the tree CI is about to check.
  git diff --quiet "$(git merge-base main HEAD)" main -- || die "main has changes $branch lacks: git merge main first"

  # The gate: CI green on this very commit, with every check of each part that comes out.
  sha=$(git rev-parse HEAD)
  if [ "$(git ls-remote origin "refs/heads/$branch" | cut -f1)" != "$sha" ]; then
    echo "pushing $branch for CI…"
    git push -q -u origin "$branch"
  fi
  run=$(run_of "$branch" "$sha")
  follow "$run" "$branch at ${sha::7}"

  message=$(
    echo "$kind $(paste -sd, - <<<"$new" | sed 's/,/, /g')"
    while read -r part version; do printf '\n%s %s\n\n%s\n' "$(title "$part")" "$version" "$(notes "$part" "$version")"; done <<<"$new"
  )
  git switch -q main
  git merge -q --no-ff "$branch" -m "$message" || { git merge --abort; git switch -q "$branch"; die "main didn't merge"; }
  git diff --quiet "$branch" main -- || die "main differs from $branch after the merge: look before publishing"
  while read -r part version; do
    git tag -a "$(prefix "$part")$version" -m "$(title "$part") $version"
    echo "main: $kind of $part $version, tagged $(prefix "$part")$version"
  done <<<"$new"

  target=dev
  if [ "$kind" = Hotfix ]; then
    target=$(git branch --list 'release/*' --format='%(refname:short)' | sed -n 1p)
    target=${target:-dev}
  fi
  git switch -q "$target"
  if ! git merge -q --no-ff "$branch" -m "Merge $branch into $target"; then
    echo "conflicts merging $branch into $target. Usually a CHANGELOG (keep both sides) and, into a release, the version"
    echo "lines: keep the release's, with versionCode = $(code_at "$branch") + 1 for the app and the release's number in both"
    echo "$number_file and $deploy_file for the server. CI checks them."
    echo "Resolve, git commit, git branch -d $branch, then: scripts/release.sh publish"
    exit 1
  fi
  git branch -d "$branch" >/dev/null
  echo "$target: $branch merged back; $branch deleted. Next: scripts/release.sh publish"
}

publish() {
  local tags tag sha run gone
  tags=$(git tag --points-at main --list 'v[0-9]*' 'cloud-v[0-9]*' | paste -sd' ' -)
  [ -n "$tags" ] || die "main has no version tag: finish a release or hotfix first"
  git fetch -q origin
  [ "$(git rev-parse main)" != "$(git rev-parse origin/main)" ] || die "origin/main is $tags already"
  # the remote copies of release and hotfix branches main now has go too
  gone=$(git branch -r --merged main --format='%(refname:short)' | sed -n 's#^origin/\(\(release\|hotfix\)/.*\)#:refs/heads/\1#p')
  # shellcheck disable=SC2086 # one refspec per word
  git push -q --atomic origin main dev $tags $gone
  sha=$(git rev-parse main)
  run=$(run_of main "$sha")
  follow "$run" "the release of $tags"
  for tag in $tags; do
    gh api "repos/{owner}/{repo}/releases/tags/$tag" --jq '"released " + .tag_name + ": " + .html_url + ([.assets[].name | "\n  " + .] | join(""))'
  done
}

status() {
  local part last base file
  for part in $parts; do
    last=$(last_tag "$part")
    echo "$part: last release ${last:-none yet}"
    for file in $(changelogs "$part"); do
      section "$file" Unreleased | grep '^- \|^###' | sed "1i\\  waiting in $file:" | sed '2,$s/^/    /' || true
    done
  done
  base=$(git describe --tags --abbrev=0 --match 'v[0-9]*' --match 'cloud-v[0-9]*' main 2>/dev/null || echo main)
  echo "merged into dev since $base:"
  git log --first-parent --format='  %h %s' "$base"..dev | sed -n 1,15p
  echo "open branches, oldest first:"
  git branch --list 'feature/*' 'release/*' 'hotfix/*' 'ccr-*' --sort=committerdate \
    --format='  %(committerdate:short) %(refname:short)'
}

case "${1:-}" in
  start) shift; start "$@" ;;
  hotfix) hotfix "${2:-}" ;;
  finish) finish ;;
  publish) publish ;;
  status) status ;;
  *) usage ;;
esac
