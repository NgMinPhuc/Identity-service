#!/usr/bin/env bash
set -euo pipefail

# Generate an RS256 PKCS#8 private key for Identity-service into ./secrets/jwt_private.pem.
# Usage: ./scripts/gen-jwt-key.sh [--force]

SCRIPT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
ROOT_DIR="$(cd "$SCRIPT_DIR/.." && pwd)"
SECRETS_DIR="$ROOT_DIR/secrets"
KEY_FILE="$SECRETS_DIR/jwt_private.pem"

if [ -f "$KEY_FILE" ] && [ "${1:-}" != "--force" ]; then
  echo "Key already exists at $KEY_FILE (pass --force to overwrite)."
  exit 0
fi

mkdir -p "$SECRETS_DIR"
chmod 700 "$SECRETS_DIR"

openssl genpkey -algorithm RSA -pkeyopt rsa_keygen_bits:2048 -out "$KEY_FILE"
# Readable by the non-root container user when bind-mounted read-only; parent dir is 0700.
chmod 644 "$KEY_FILE"

echo "Generated RS256 PKCS#8 private key at $KEY_FILE"
echo "Set JWT_KEY_ID (e.g. identity-$(date +%Y-%m)) in your .env file."
