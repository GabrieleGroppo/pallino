// Package version says which Pallino Cloud is running. Numbers follow SemVer (.claude/skills/semver): Number is set
// by scripts/release.sh at every release and hotfix, and CI adds its run number as build metadata.
package version

// Number is the version, X.Y.Z. On dev it is the last release's; 0.0.0 until the first one.
const Number = "0.21.0"

// Build is CI's run number, written at build time:
//
//	go build -ldflags "-X github.com/GabrieleGroppo/pallino-cloud/internal/version.Build=N"
//
// It is empty in a local build.
var Build string

// String is Number with Build as SemVer build metadata: "0.1.0+build.42", or "0.1.0" without a build number.
func String() string {
	if Build == "" {
		return Number
	}
	return Number + "+build." + Build
}
