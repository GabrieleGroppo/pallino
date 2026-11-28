#!/usr/bin/env bash
# Releases and hotfixes the GitFlow way, numbered with SemVer (.claude/skills/gitflow and semver say why).
#   scripts/release.sh start X.Y.Z   release/X.Y.Z from dev: version bumped, CHANGELOG's [Unreleased] becomes [X.Y.Z]
#   scripts/release.sh hotfix        hotfix/X.Y.Z from main, Z = PATCH + 1: version bumped, a [X.Y.Z] section to fill
#   scripts/release.sh finish        on release/* or hotfix/*: the gate (CI green on the branch), then main, the tag,
#                                    dev (or the open release), and the branch deleted
#   scripts/release.sh publish       main, dev and the tag pushed together; the run on main followed to its release
#   scripts/release.sh status        the last version, what waits on dev, the open branches
set -euo pipefail
cd "$(dirname "$0")/.."

gradle=app/build.gradle.kts
changelog=CHANGELOG.md
semver='^(0|[1-9][0-9]*)\.(0|[1-9][0-9]*)\.(0|[1-9][0-9]*)$'

die() { echo "release: $*" >&2; exit 1; }
name_at() { git show "$1:$gradle" | sed -n 's/.*versionName = "\([^"]*\)".*/\1/p'; }
code_at() { git show "$1:$gradle" | sed -n 's/.*versionCode = \([0-9]*\).*/\1/p'; }
version_name() { sed -n 's/.*versionName = "\([^"]*\)".*/\1/p' "$gradle"; }
last_tag() { git describe --tags --abbrev=0 --match 'v[0-9]*' main 2>/dev/null || true; }
is_above() { [ "$1" != "$2" ] && [ "$(printf '%s\n%s\n' "$1" "$2" | sort -V | tail -1)" = "$1" ]; }
clean() { git diff --quiet && git diff --cached --quiet || die "uncommitted changes: commit or stash them first"; }
none_open() { local open; open=$(git branch --list "$1/*" --format='%(refname:short)'); [ -z "$open" ] || die "$open is open already"; }
# the lines of CHANGELOG.md under "## [$1]", up to the next "## " heading
section() { awk -v h="## [$1]" 'index($0, h) == 1 { on = 1; next } on && /^## / { exit } on' "$changelog"; }
has_entries() { section "$1" | grep '^- ' >/dev/null; }  # not grep -q: with pipefail an early exit fails awk

up_to_date() {  # the local branch has everything its copy on origin has
  git fetch -q origin "$1" 2>/dev/null || return 0
  git merge-base --is-ancestor "origin/$1" "$1" || die "$1 is behind origin/$1: git switch $1 && git merge --ff-only origin/$1"
}

bump() {  # versionName = $1, versionCode = main's + 1
  local code=$(( $(code_at main) + 1 ))
  sed -i -E "s/(versionName = \")[^\"]*(\")/\1$1\2/; s/(versionCode = )[0-9]+/\1$code/" "$gradle"
  [ "$(version_name)" = "$1" ] || die "versionName not written in $gradle"
}

run_of() {  # run_of <branch> <sha>: the id of build-apk.yml's run for that commit, once it shows up
  local run=""
  for _ in $(seq 1 24); do
    run=$(gh run list --workflow build-apk.yml --branch "$1" --commit "$2" --limit 1 --json databaseId --jq '.[0].databaseId // empty')
    [ -n "$run" ] && break
    sleep 5
  done
  [ -n "$run" ] || die "no CI run for $1 at ${2::7}"
  echo "$run"
}

follow() {  # follow <run> <what>: wait for it, and show the failing steps if it fails
  echo "following CI run $1 ($2)…"
  gh run watch "$1" --exit-status --interval 15 >/dev/null 2>&1 && return 0
  gh run view "$1" --log-failed | tail -30
  die "CI failed: $2"
}

start() {
  local version=${1:-} last
  [[ $version =~ $semver ]] || die "usage: scripts/release.sh start X.Y.Z (the semver skill says which)"
  clean; none_open release; up_to_date dev
  last=$(last_tag)
  [ -z "$last" ] || is_above "$version" "${last#v}" || die "$version is not above the last release, ${last#v}"
  ! git rev-parse -q --verify "refs/tags/v$version" >/dev/null || die "v$version exists already"
  has_entries Unreleased || die "$changelog has nothing under [Unreleased]: write what this release brings first"
  git switch -q -c "release/$version" dev
  bump "$version"
  sed -i "s/^## \[Unreleased\]\$/## [Unreleased]\n\n## [$version] - $(date +%F)/" "$changelog"
  git commit -q -am "Version $version"
  echo "release/$version: versionName $version, versionCode $(code_at HEAD), CHANGELOG dated."
  echo "Test it (scripts/check.sh, the emulator), commit fixes here, then: scripts/release.sh finish"
}

hotfix() {
  local last version
  clean; none_open hotfix; up_to_date main
  last=$(last_tag)
  [ -n "$last" ] || die "no v* tag on main: nothing released to fix yet"
  IFS=. read -r major minor patch <<<"${last#v}"
  version="$major.$minor.$((patch + 1))"
  git switch -q -c "hotfix/$version" main
  bump "$version"
  awk -v h="## [$version] - $(date +%F)" '
    !done && /^## \[/ && !/^## \[Unreleased\]/ { print h; print ""; print "### Fixed"; print ""; done = 1 }
    { print }
    END { if (!done) { print ""; print h; print ""; print "### Fixed" } }' "$changelog" >"$changelog.new"
  mv "$changelog.new" "$changelog"
  git commit -q -am "Version $version"
  echo "hotfix/$version from $last. Fix the bug with a test that fails without the fix, describe it under"
  echo "[$version] ### Fixed in $changelog, commit, then: scripts/release.sh finish"
}

finish() {
  local branch kind version sha run target message
  branch=$(git symbolic-ref --short HEAD)
  case "$branch" in
    release/*) kind=Release ;;
    hotfix/*) kind=Hotfix ;;
    *) die "finish runs on a release/* or hotfix/* branch, not on $branch" ;;
  esac
  version=${branch#*/}
  clean; up_to_date main; up_to_date dev
  [ "$(version_name)" = "$version" ] || die "versionName is $(version_name), the branch says $version"
  ! git rev-parse -q --verify "refs/tags/v$version" >/dev/null || die "v$version exists already"
  (( $(code_at HEAD) > $(code_at main) )) || die "versionCode $(code_at HEAD) must be above main's, $(code_at main)"
  has_entries "$version" || die "$changelog has nothing under [$version]"
  # Whatever main has must be in the branch already, so main ends up with exactly the tree CI is about to check.
  git diff --quiet "$(git merge-base main HEAD)" main -- || die "main has changes $branch lacks: git merge main first"

  # The gate: CI green on this very commit (tests, lint, secret scan, the signed APK: all of it on release/* and hotfix/*).
  sha=$(git rev-parse HEAD)
  if [ "$(git ls-remote origin "refs/heads/$branch" | cut -f1)" != "$sha" ]; then
    echo "pushing $branch for CI…"
    git push -q -u origin "$branch"
  fi
  run=$(run_of "$branch" "$sha")
  follow "$run" "$branch at ${sha::7}"

  message=$(printf '%s %s\n\n%s\n' "$kind" "$version" "$(section "$version" | sed '/./,$!d')")
  git switch -q main
  git merge -q --no-ff "$branch" -m "$message" || { git merge --abort; git switch -q "$branch"; die "main didn't merge"; }
  git diff --quiet "$branch" main -- || die "main differs from $branch after the merge: look before publishing"
  git tag -a "v$version" -m "Pallino $version"
  echo "main: $kind $version, tagged v$version"

  target=dev
  if [ "$kind" = Hotfix ]; then
    target=$(git branch --list 'release/*' --format='%(refname:short)' | sed -n 1p)
    target=${target:-dev}
  fi
  git switch -q "$target"
  if ! git merge -q --no-ff "$branch" -m "Merge $branch into $target"; then
    echo "conflicts merging $branch into $target. Usually the CHANGELOG (keep both sides) and, into a release,"
    echo "the version lines (keep the release's versionName, versionCode = $(code_at "$branch") + 1)."
    echo "Resolve, git commit, git branch -d $branch, then: scripts/release.sh publish"
    exit 1
  fi
  git branch -d "$branch" >/dev/null
  echo "$target: $branch merged back; $branch deleted. Next: scripts/release.sh publish"
}

publish() {
  local tag sha run gone
  tag=$(git tag --points-at main --list 'v[0-9]*' | sed -n 1p)
  [ -n "$tag" ] || die "main has no v* tag: finish a release or hotfix first"
  git fetch -q origin
  [ "$(git rev-parse main)" != "$(git rev-parse origin/main)" ] || die "origin/main is $tag already"
  # the remote copies of release and hotfix branches main now has go too
  gone=$(git branch -r --merged main --format='%(refname:short)' | sed -n 's#^origin/\(\(release\|hotfix\)/.*\)#:refs/heads/\1#p')
  # shellcheck disable=SC2086 # one refspec per word
  git push -q --atomic origin main dev "$tag" $gone
  sha=$(git rev-parse main)
  run=$(run_of main "$sha")
  follow "$run" "the release of $tag"
  gh release view "$tag" --json tagName,url,assets --jq '"released " + .tagName + ": " + ([.assets[].name] | join(", ")) + "\n" + .url'
}

status() {
  local last base
  last=$(last_tag)
  base=${last:-main}
  echo "last release: ${last:-none yet, main is $(name_at main)}; dev is $(name_at dev) (versionCode $(code_at dev))"
  echo "merged into dev since $base:"
  git log --first-parent --format='  %h %s' "$base"..dev | sed -n 1,15p
  echo "CHANGELOG [Unreleased]:"
  section Unreleased | grep '^- \|^###' | sed 's/^/  /' || echo "  (empty)"
  echo "open branches, oldest first:"
  git branch --list 'feature/*' 'release/*' 'hotfix/*' 'ccr-*' --sort=committerdate \
    --format='  %(committerdate:short) %(refname:short)'
}

case "${1:-}" in
  start) start "${2:-}" ;;
  hotfix) hotfix ;;
  finish) finish ;;
  publish) publish ;;
  status) status ;;
  *) sed -n '2,8p' "$0" | sed 's/^# \{0,1\}//'; exit 2 ;;
esac
