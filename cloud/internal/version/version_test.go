package version

import (
	"regexp"
	"testing"
)

func TestString(t *testing.T) {
	// scripts/release.sh and CI read Number with a pattern: it stays a plain X.Y.Z.
	if !regexp.MustCompile(`^(0|[1-9][0-9]*)\.(0|[1-9][0-9]*)\.(0|[1-9][0-9]*)$`).MatchString(Number) {
		t.Fatalf("Number %q is not X.Y.Z", Number)
	}
	defer func(build string) { Build = build }(Build)
	for _, tc := range []struct{ build, want string }{
		{"", Number},
		{"42", Number + "+build.42"},
	} {
		Build = tc.build
		if got := String(); got != tc.want {
			t.Errorf("Build %q: String() = %q, want %q", tc.build, got, tc.want)
		}
	}
}
