#!/usr/bin/env bash
set -euo pipefail

ROOT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
TARGET_DIR="${ROOT_DIR}/src/main/proto/shared"
PROTO_DIR="${INTERVIEW_PROTO_DIR:-${ROOT_DIR}/../Interview-proto}"
REPO_SLUG="NgMinPhuc/Interview-proto"

FILES=(
  "common/common.proto"
  "identity/identity.proto"
  "interview/interview.proto"
  "cv/cv_service.proto"
)

REF="${1:-}"
if [ -z "${REF}" ] && [ -f "${TARGET_DIR}/SOURCE" ]; then
  # SOURCE: line 1 = commit SHA, optional line 2 = "ref=<tag>"
  REF="$(sed -n 's/^ref=//p' "${TARGET_DIR}/SOURCE" | head -n1 | tr -d '[:space:]')"
  [ -n "${REF}" ] || REF="$(head -n1 "${TARGET_DIR}/SOURCE" | tr -d '[:space:]')"
fi

if [ -z "${REF}" ]; then
  echo "Usage: $0 <interview-proto-tag vX.Y.Z | 40-char sha>" >&2
  exit 1
fi

TAG=""
if [[ "${REF}" =~ ^[0-9a-f]{40}$ ]]; then
  SHA="${REF}"
elif [[ "${REF}" =~ ^v[0-9]+\.[0-9]+\.[0-9]+$ ]]; then
  TAG="${REF}"
  SHA=""
  if [ -d "${PROTO_DIR}/.git" ]; then
    SHA="$(git -C "${PROTO_DIR}" rev-parse --verify --quiet "refs/tags/${TAG}^{commit}" || true)"
  fi
  if [ -z "${SHA}" ]; then
    SHA="$(git ls-remote "https://github.com/${REPO_SLUG}.git" "refs/tags/${TAG}^{}" "refs/tags/${TAG}" \
      | awk '{print $1}' | head -n1)"
  fi
  if ! [[ "${SHA}" =~ ^[0-9a-f]{40}$ ]]; then
    echo "Error: tag '${TAG}' not found in ${REPO_SLUG}" >&2
    exit 1
  fi
else
  echo "Error: expected a tag like v0.1.0 or a 40-character git SHA, got '${REF}'" >&2
  exit 1
fi

rm -rf "${TARGET_DIR}"
mkdir -p "${TARGET_DIR}"

if [ -d "${PROTO_DIR}/.git" ] && git -C "${PROTO_DIR}" cat-file -e "${SHA}^{commit}" 2>/dev/null; then
  echo "Syncing protos from local ${PROTO_DIR} @ ${SHA}"
  for f in "${FILES[@]}"; do
    mkdir -p "${TARGET_DIR}/$(dirname "${f}")"
    git -C "${PROTO_DIR}" show "${SHA}:proto/${f}" > "${TARGET_DIR}/${f}"
  done
else
  TMP_DIR="$(mktemp -d)"
  trap 'rm -rf "${TMP_DIR}"' EXIT
  echo "Syncing protos from GitHub ${REPO_SLUG} @ ${SHA}"
  if command -v gh >/dev/null 2>&1 && gh auth status >/dev/null 2>&1; then
    for f in "${FILES[@]}"; do
      mkdir -p "${TARGET_DIR}/$(dirname "${f}")"
      gh api "repos/${REPO_SLUG}/contents/proto/${f}?ref=${SHA}" --jq '.content' | base64 -d > "${TARGET_DIR}/${f}"
    done
  else
    git clone --quiet "https://github.com/${REPO_SLUG}.git" "${TMP_DIR}/proto"
    for f in "${FILES[@]}"; do
      mkdir -p "${TARGET_DIR}/$(dirname "${f}")"
      git -C "${TMP_DIR}/proto" show "${SHA}:proto/${f}" > "${TARGET_DIR}/${f}"
    done
  fi
fi

{
  printf '%s\n' "${SHA}"
  [ -z "${TAG}" ] || printf 'ref=%s\n' "${TAG}"
} > "${TARGET_DIR}/SOURCE"
echo "Synced ${#FILES[@]} proto files to ${TARGET_DIR} (SOURCE=${SHA}${TAG:+ ref=${TAG}})"
