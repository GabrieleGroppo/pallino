#!/usr/bin/env python3
"""The four DORA metrics of the app or of the server, read from the tags that scripts/release.sh puts on main.

Usage: scripts/dora.py [android|cloud] [--since YYYY-MM-DD]

- Deployment frequency: how often a version comes out (the median gap between two releases).
- Lead time for changes: from a commit to the first release that has it (median and 90th percentile).
- Change failure rate: hotfixes out of all releases (a hotfix says the version before it failed).
- Time to restore: from the version that failed to its hotfix.

Each metric is placed on the levels of the DORA reports (orders of magnitude, see the course slides). For one
developer the levels are a direction, not a grade: the point is to watch whether releases stay small and frequent.
"""
import argparse
import datetime as dt
import re
import statistics
import subprocess
import sys

DAY = 86400
# each part's tags, and where its commits are: at its folder, or, before December 2026, at the root of the repository it
# came from (the server's) or of this one (the app's)
PARTS = {
    "android": ("v", ["android", "core", "app"]),
    "cloud": ("cloud-v", ["cloud", "web", "core", "cmd", "internal", "migrations", "deploy"]),
}
SEMVER = r"(0|[1-9]\d*)\.(0|[1-9]\d*)\.(0|[1-9]\d*)$"


def git(*args):
    return subprocess.run(["git", *args], check=True, capture_output=True, text=True).stdout


def releases(prefix, since):
    """(tag, unix time, is_hotfix) for every version of a part, oldest first. A hotfix is told by its merge into main."""
    rows = []
    for line in git("for-each-ref", f"refs/tags/{prefix}*", "--format=%(refname:short)\t%(creatordate:unix)").splitlines():
        tag, when = line.split("\t")
        if not re.match(prefix + SEMVER, tag) or int(when) < since:
            continue
        subject = git("log", "-1", "--format=%s", f"{tag}^{{commit}}").strip()
        rows.append((tag, int(when), subject.startswith("Hotfix ")))
    return sorted(rows, key=lambda r: r[1])


def lead_times(rows, paths):
    """Seconds from each commit to the release that first contains it: the commits its merge brought into main."""
    times = []
    for tag, when, _ in rows:
        for ct in git("log", "--no-merges", "--format=%ct", f"{tag}^1..{tag}", "--", *paths).split():
            times.append(when - int(ct))
    return times


def human(seconds):
    if seconds < 3600:
        return f"{seconds / 60:.0f} min"
    if seconds < DAY:
        return f"{seconds / 3600:.1f} h"
    return f"{seconds / DAY:.1f} days"


def level(value, limits):
    """The first level whose limit the value is within, from Elite to Low."""
    for name, limit in zip(("Elite", "High", "Medium"), limits):
        if value <= limit:
            return name
    return "Low"


def main():
    parser = argparse.ArgumentParser(description=__doc__.split("\n")[0])
    parser.add_argument("part", nargs="?", choices=PARTS, default="android")
    parser.add_argument("--since", help="only releases from this day (YYYY-MM-DD)")
    args = parser.parse_args()
    since = int(dt.datetime.fromisoformat(args.since).timestamp()) if args.since else 0
    prefix, paths = PARTS[args.part]
    rows = releases(prefix, since)
    if not rows:
        sys.exit(f"no {prefix}X.Y.Z tags yet: the metrics start with the first release (scripts/release.sh)")

    first, last = dt.date.fromtimestamp(rows[0][1]), dt.date.fromtimestamp(rows[-1][1])
    hotfixes = [r for r in rows if r[2]]
    print(f"{len(rows)} releases from {first} to {last} ({rows[0][0]} … {rows[-1][0]}), {len(hotfixes)} hotfixes")

    gaps = [b[1] - a[1] for a, b in zip(rows, rows[1:])]
    if gaps:
        gap = statistics.median(gaps)
        print(f"Deployment frequency: one release every {human(gap)} (median)"
              f"  [{level(gap, (DAY, 7 * DAY, 30 * DAY))}]")
    else:
        print("Deployment frequency: one release so far")

    leads = sorted(lead_times(rows, paths))
    if leads:
        median, p90 = statistics.median(leads), leads[int(0.9 * (len(leads) - 1))]
        print(f"Lead time for changes: {human(median)} median, {human(p90)} for 9 commits in 10"
              f"  [{level(median, (DAY, 7 * DAY, 30 * DAY))}]")

    rate = 100 * len(hotfixes) / len(rows)
    print(f"Change failure rate: {rate:.0f}% ({len(hotfixes)} of {len(rows)})  [{level(rate, (5, 10, 30))}]")

    restores = [rows[i][1] - rows[i - 1][1] for i, r in enumerate(rows) if r[2] and i]
    if restores:
        restore = statistics.median(restores)
        print(f"Time to restore: {human(restore)} median, from the failed release to its hotfix"
              f"  [{level(restore, (3600, DAY, 7 * DAY))}]")
    else:
        print("Time to restore: no hotfix so far")


if __name__ == "__main__":
    main()
