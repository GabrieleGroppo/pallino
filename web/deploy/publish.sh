#!/bin/sh
# The entrypoint of pallino-web's image (Dockerfile): it puts the build it carries in /web, the volume pallino-cloud
# serves the app from (its WEB_DIR, in cloud/deploy/compose.yaml), and exits. The server reads the files at each
# request, so a build put there is served at once, without a restart.
#
# A build already there is replaced file by file, and a request never finds half a file or a page without its code:
# - each file is written next to its place under a hidden name, which the server never serves, and renamed onto it;
# - the hashed files (_app/immutable) come first, and those of earlier builds stay 30 days: a tab still open on an
#   earlier build loads them when it needs them;
# - index.html comes last, so that it names only files already there;
# - any other file the new build no longer has goes at once.
set -eu

src=/srv/pallino-web
dest=${1:-/web}

if [ ! -f "$src/index.html" ]; then
	echo "publish: no build in $src" >&2
	exit 1
fi
if [ ! -d "$dest" ] || [ ! -w "$dest" ]; then
	echo "publish: $dest is not a directory this container can write: mount the volume there" >&2
	exit 1
fi

# put ./path: the build's file at path, in its place in $dest
put() {
	dir=$(dirname "$1")
	tmp="$dest/$dir/.$(basename "$1").new"
	mkdir -p "$dest/$dir"
	cp "$1" "$tmp"
	mv -f "$tmp" "$dest/$1"
}

cd "$src"
# a hashed file's name says its content: one already there is the same
find . -type f -path './_app/immutable/*' | while read -r f; do
	if [ ! -f "$dest/$f" ]; then put "$f"; fi
done
find . -type f ! -path './_app/immutable/*' ! -path ./index.html | while read -r f; do
	put "$f"
done
put ./index.html

# What this build doesn't have: a hashed file once it is 30 days old (its time is when it was put there), any other
# at once, leftovers of an interrupted run included.
cd "$dest"
find . -type f | while read -r f; do
	if [ -e "$src/$f" ]; then continue; fi
	case "$f" in
	./_app/immutable/*)
		if [ -n "$(find "$f" -mtime +30)" ]; then rm -f "$f"; fi
		;;
	*)
		rm -f "$f"
		;;
	esac
done
find . -mindepth 1 -type d -empty -delete

echo "publish: pallino-web ${PALLINO_WEB_REVISION:-(local build)} is in $dest"
