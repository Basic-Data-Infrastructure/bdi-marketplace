#!/usr/bin/env bash
# What one BDI Marketplace release run publishes (TDR-CORE-0116), checked before anything is built.
# BDI Core and BDI Marketplace are one artifact set with one version: BDI Marketplace releases only a
# version BDI Core has published, and never chooses one of its own.
#
# Usage:
#   release-plan.sh --version <version> [--candidate <x.y.z-rc.n>] --core <bdi-core-dir> [--repo <dir>]
#
#   --version    a candidate x.y.z-rc.n, built from HEAD; or a public x.y.z, which needs --candidate.
#   --candidate  for a public version: the BDI Marketplace candidate that followed the BDI Core
#                candidate BDI Core released as that version. Its commit is built.
#   --core       a full clone of bdi-core with its tags; a version is published by BDI Core when its
#                tag v<version> is there. (A BDI Core candidate's tag is pushed before its build:
#                the release workflow also checks the registry for it.) The candidate --candidate
#                names is published when its tag is in this repository: it is pushed after the upload.
#   --repo       the bdi-marketplace checkout (default: the current directory), a full clone with tags.
#
# Prints key=value lines for $GITHUB_OUTPUT and exits 0: version=<version>, commit=<sha to build>.
#
# The run tags v<version> only after its upload, so a tag means the version is published. Unlike BDI
# Core, BDI Marketplace hands out no numbers it must reserve: a failed run leaves the version free, and
# the next run builds it from main's HEAD again, fix included. A Marketplace candidate is the pair of a
# Marketplace commit and a BDI Core version, so one commit may follow several BDI Core candidates.
#
# On any refusal it prints nothing on stdout, the reason on stderr, and exits 2.
set -euo pipefail

readonly RELEASE_RE='^(0|[1-9][0-9]*)\.(0|[1-9][0-9]*)\.(0|[1-9][0-9]*)$'
readonly CANDIDATE_RE='^((0|[1-9][0-9]*)\.(0|[1-9][0-9]*)\.(0|[1-9][0-9]*))-rc\.([1-9][0-9]*)$'

die() {
  echo "release-plan: $*" >&2
  exit 2
}

# True when x.y.z $1 is higher than x.y.z $2.
core_gt() {
  [[ "$1" != "$2" && "$(printf '%s\n%s\n' "$1" "$2" | sort -V | tail -n 1)" == "$1" ]]
}

# True when version $1 ranks above version $2 by SemVer: x.y.z first, then a release above its
# candidates, then the candidate number as a number.
version_gt() {
  local a="$1" b="$2" a_core a_n b_core b_n
  a_core="${a%%-rc.*}" b_core="${b%%-rc.*}"
  if [[ "$a_core" != "$b_core" ]]; then
    core_gt "$a_core" "$b_core"
    return
  fi
  a_n="${a#"$a_core"}" b_n="${b#"$b_core"}"
  a_n="${a_n#-rc.}" b_n="${b_n#-rc.}"
  [[ -z "$a_n" && -n "$b_n" ]] && return 0
  [[ -n "$a_n" && -n "$b_n" ]] && ((a_n > b_n))
}

tag_commit() { # repo tag -> prints the commit, or fails when the tag does not exist
  git -C "$1" rev-parse -q --verify "refs/tags/$2^{commit}"
}

version="" version_given=false candidate="" candidate_given=false core="" repo="."
while (($#)); do
  case "$1" in
    --version | --candidate | --core | --repo)
      (($# >= 2)) || die "$1 needs a value"
      case "$1" in
        --version) version="$2" version_given=true ;;
        --candidate) candidate="$2" candidate_given=true ;;
        --core) core="$2" ;;
        --repo) repo="$2" ;;
      esac
      shift 2
      ;;
    *) die "unknown argument: $1" ;;
  esac
done

[[ "$version_given" == true ]] || die "--version is required: BDI Marketplace releases a version BDI Core has published"
[[ -n "$core" ]] || die "--core <bdi-core-dir> is required"
git -C "$core" rev-parse --verify --quiet 'HEAD^{commit}' >/dev/null || die "no BDI Core clone at $core"
git -C "$repo" rev-parse --verify --quiet 'HEAD^{commit}' >/dev/null || die "no commit at HEAD in $repo"

if [[ "$version" =~ $CANDIDATE_RE ]]; then
  public=false
elif [[ "$version" =~ $RELEASE_RE ]]; then
  public=true
else
  die "--version must be a public x.y.z or a candidate x.y.z-rc.n, got: '$version'"
fi

core_commit="$(tag_commit "$core" "v$version")" || die "BDI Core has not published $version: its tag v$version does not exist"
! tag_commit "$repo" "v$version" >/dev/null || die "the tag v$version exists already in BDI Marketplace: a version is never published twice"
while IFS= read -r name; do
  published="${name#v}"
  [[ "$published" =~ $CANDIDATE_RE || "$published" =~ $RELEASE_RE ]] || continue
  if ! version_gt "$version" "$published"; then
    die "$version is not above $published, which BDI Marketplace has published already"
  fi
done < <(git -C "$repo" tag --list 'v*')

# A candidate: from HEAD.
if [[ "$public" == false ]]; then
  [[ "$candidate_given" == false ]] || die "--candidate is only for a public version, not for the candidate $version"
  printf 'version=%s\ncommit=%s\n' "$version" "$(git -C "$repo" rev-parse 'HEAD^{commit}')"
  exit 0
fi

# A public version: from the Marketplace candidate that followed the BDI Core candidate released.
[[ "$candidate_given" == true ]] || die "a public version needs --candidate, the BDI Marketplace candidate tested with BDI Core"
[[ "$candidate" =~ $CANDIDATE_RE ]] || die "--candidate must be a candidate x.y.z-rc.n, got: '$candidate'"
released_from=""
while IFS= read -r name; do
  [[ "${name#v}" =~ $CANDIDATE_RE ]] && released_from="$name"
done < <(git -C "$core" tag --points-at "$core_commit" --list 'v*')
[[ "$released_from" == "v$candidate" ]] \
  || die "BDI Core released $version from ${released_from:-no candidate}, not from v$candidate: release the BDI Marketplace candidate with that version"
commit="$(tag_commit "$repo" "v$candidate")" || die "the candidate tag v$candidate does not exist in BDI Marketplace"
git -C "$repo" merge-base --is-ancestor "$commit" HEAD \
  || die "the candidate v$candidate is not on the branch this run releases from"
while IFS= read -r name; do
  [[ "${name#v}" =~ $RELEASE_RE ]] || continue
  die "the candidate's commit already carries the public version $name"
done < <(git -C "$repo" tag --points-at "$commit" --list 'v*')
printf 'version=%s\ncommit=%s\n' "$version" "$commit"
