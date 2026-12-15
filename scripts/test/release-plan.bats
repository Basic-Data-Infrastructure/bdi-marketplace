#!/usr/bin/env bats
# scripts/publish/release-plan.sh against two fixture git repositories, one for BDI Core and one for
# BDI Marketplace: BDI Marketplace releases only a version BDI Core has published, with the same
# number (TDR-CORE-0116). A candidate is built from HEAD; a public version from the commit of the
# Marketplace candidate that followed the BDI Core candidate BDI Core released. A version is tagged
# only after its upload, so a tag means published. Every refusal exits 2 before anything is built.
#
# Run: bats scripts/test/release-plan.bats

bats_require_minimum_version 1.5.0

load test-helper

setup() {
  bash_at_least_4_1 "${BASH_VERSINFO[0]}" "${BASH_VERSINFO[1]}"
  SCRIPT="$BATS_TEST_DIRNAME/../publish/release-plan.sh"
  unset GIT_DIR GIT_WORK_TREE GIT_INDEX_FILE GIT_OBJECT_DIRECTORY GIT_CEILING_DIRECTORIES
  export GIT_AUTHOR_NAME=test GIT_AUTHOR_EMAIL=test@example.invalid
  export GIT_COMMITTER_NAME=test GIT_COMMITTER_EMAIL=test@example.invalid
  export GIT_CONFIG_NOSYSTEM=1 GIT_CONFIG_GLOBAL=/dev/null
  CORE="$BATS_TEST_TMPDIR/core" M="$BATS_TEST_TMPDIR/marketplace"
  git init -q -b main "$CORE"
  git init -q -b main "$M"
  commit "$CORE" "chore: seed"
  commit "$M" "chore: seed"
}

commit() { # repo message
  git -C "$1" -c core.hooksPath=/dev/null -c commit.gpgsign=false commit -q --allow-empty -m "$2"
}

tag() { # repo name [commit]
  git -C "$1" -c tag.gpgsign=false tag -a "$2" -m "$2" "${3:-HEAD}"
}

sha() { # repo rev
  git -C "$1" rev-parse "$2^{commit}"
}

plan() { # args...
  run --separate-stderr "$SCRIPT" --repo "$M" --core "$CORE" "$@"
}

assert_plan() { # expected-lines...
  [ "$status" -eq 0 ]
  [ "$output" = "$(printf '%s\n' "$@")" ]
}

assert_refused() { # stderr-fragment
  [ "$status" -eq 2 ]
  [ -z "$output" ]
  [[ "$stderr" == *"$1"* ]]
}

# --- A candidate -----------------------------------------------------------------------------------

@test "a BDI Core candidate is followed from HEAD" {
  tag "$CORE" v1.0.4-rc.1
  plan --version 1.0.4-rc.1
  assert_plan "version=1.0.4-rc.1" "commit=$(sha "$M" HEAD)"
}

@test "a version whose earlier run failed before its tag is planned again, from the fixed HEAD" {
  # No tag was pushed for the failed run, so the version is still free.
  tag "$CORE" v1.0.4-rc.1
  commit "$M" "fix: what made the release build fail"
  plan --version 1.0.4-rc.1
  assert_plan "version=1.0.4-rc.1" "commit=$(sha "$M" HEAD)"
}

@test "a version BDI Core has not published is refused, naming the version" {
  plan --version 1.0.4-rc.1
  assert_refused "BDI Core has not published 1.0.4-rc.1"
}

@test "a candidate BDI Marketplace has already published is refused" {
  tag "$CORE" v1.0.4-rc.1
  tag "$M" v1.0.4-rc.1
  commit "$M" "fix: one"
  plan --version 1.0.4-rc.1
  assert_refused "v1.0.4-rc.1 exists"
}

@test "a candidate not above every version BDI Marketplace has published is refused" {
  tag "$CORE" v1.0.4-rc.2
  tag "$CORE" v1.0.4-rc.3
  tag "$M" v1.0.4-rc.3
  commit "$M" "fix: one"
  plan --version 1.0.4-rc.2
  assert_refused "not above 1.0.4-rc.3"
}

@test "candidate numbers compare as numbers: rc.10 follows rc.9" {
  tag "$CORE" v1.0.4-rc.10
  tag "$M" v1.0.4-rc.9
  commit "$M" "fix: one"
  plan --version 1.0.4-rc.10
  assert_plan "version=1.0.4-rc.10" "commit=$(sha "$M" HEAD)"
}

@test "a candidate of a version below a public version BDI Marketplace has published is refused" {
  tag "$CORE" v1.0.4-rc.5
  tag "$M" v1.0.5
  commit "$M" "fix: one"
  plan --version 1.0.4-rc.5
  assert_refused "not above 1.0.5"
}

@test "a later BDI Core candidate is followed on a commit that already followed an earlier one" {
  # A Marketplace candidate is the pair of a Marketplace commit and a BDI Core version.
  tag "$CORE" v1.0.4-rc.1
  tag "$CORE" v1.0.4-rc.2
  tag "$M" v1.0.4-rc.1
  plan --version 1.0.4-rc.2
  assert_plan "version=1.0.4-rc.2" "commit=$(sha "$M" HEAD)"
}

@test "a candidate with a candidate input is refused" {
  tag "$CORE" v1.0.4-rc.1
  plan --version 1.0.4-rc.1 --candidate 1.0.4-rc.1
  assert_refused "--candidate"
}

# --- A public version ------------------------------------------------------------------------------

@test "a public version is built from the Marketplace candidate that followed the BDI Core candidate released" {
  tag "$CORE" v1.0.4-rc.2
  tag "$CORE" v1.0.4
  tag "$M" v1.0.4-rc.2
  local tested
  tested="$(sha "$M" HEAD)"
  commit "$M" "fix: a later change nobody tested with BDI Core 1.0.4"
  plan --version 1.0.4 --candidate 1.0.4-rc.2
  assert_plan "version=1.0.4" "commit=$tested"
}

@test "a public version BDI Core has not published is refused" {
  tag "$CORE" v1.0.4-rc.2
  tag "$M" v1.0.4-rc.2
  plan --version 1.0.4 --candidate 1.0.4-rc.2
  assert_refused "BDI Core has not published 1.0.4"
}

@test "a candidate other than the one BDI Core released is refused, naming the right one" {
  tag "$CORE" v1.0.4-rc.1
  commit "$CORE" "fix: one"
  tag "$CORE" v1.0.4-rc.2
  tag "$CORE" v1.0.4
  tag "$M" v1.0.4-rc.1
  commit "$M" "fix: one"
  tag "$M" v1.0.4-rc.2
  plan --version 1.0.4 --candidate 1.0.4-rc.1
  assert_refused "BDI Core released 1.0.4 from v1.0.4-rc.2"
}

@test "a public version without a candidate, or with one BDI Marketplace never published, is refused" {
  tag "$CORE" v1.0.4-rc.1
  tag "$CORE" v1.0.4
  plan --version 1.0.4
  assert_refused "--candidate"
  plan --version 1.0.4 --candidate 1.0.4-rc.1
  assert_refused "v1.0.4-rc.1 does not exist in BDI Marketplace"
}

@test "a Marketplace candidate not on the branch is refused" {
  tag "$CORE" v1.0.4-rc.1
  tag "$CORE" v1.0.4
  git -C "$M" switch -q -c elsewhere
  commit "$M" "fix: off main"
  tag "$M" v1.0.4-rc.1
  git -C "$M" switch -q main
  plan --version 1.0.4 --candidate 1.0.4-rc.1
  assert_refused "not on the branch"
}

@test "a public version BDI Marketplace has already published is refused" {
  tag "$CORE" v1.0.4-rc.1
  tag "$CORE" v1.0.4
  tag "$M" v1.0.4-rc.1
  tag "$M" v1.0.4
  plan --version 1.0.4 --candidate 1.0.4-rc.1
  assert_refused "v1.0.4 exists"
}

# --- Bad input -------------------------------------------------------------------------------------

@test "a version of any other form is refused" {
  local version
  for version in 1.0.4-build.1 1.0.4-rc.0 1.0.4-SNAPSHOT 1.0.4-rc.1-SNAPSHOT 1.0.4+5 v1.0.4 1.0 ''; do
    plan --version "$version"
    assert_refused "--version"
  done
}

@test "a missing version, a missing BDI Core checkout and an unknown argument are refused" {
  plan
  assert_refused "--version"
  run --separate-stderr "$SCRIPT" --repo "$M" --version 1.0.4-rc.1
  assert_refused "--core"
  plan --version 1.0.4-rc.1 --bogus
  assert_refused "--bogus"
}
