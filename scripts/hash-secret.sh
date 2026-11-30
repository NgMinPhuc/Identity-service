#!/usr/bin/env bash
# Prints a BCrypt (cost 12) hash of the secret read from stdin. The secret is never passed in argv.
# Used for ADMIN_BOOTSTRAP_PASSWORD_HASH and SERVICE_CLIENT_*_SECRET_HASH.
#   printf '%s' 'my-secret' | ./scripts/hash-secret.sh
# Backends, first available wins: local htpasswd, Docker (httpd:2.4-alpine), python3 bcrypt.
set -euo pipefail

COST=12

if [ -t 0 ]; then
  printf 'Secret (input hidden): ' >&2
  IFS= read -rs secret
  printf '\n' >&2
else
  IFS= read -r secret || [ -n "${secret:-}" ]
fi

if [ -z "${secret:-}" ]; then
  echo "error: empty secret" >&2
  exit 1
fi

# `htpasswd -inBC` reads the password from stdin and prints "<user>:<hash>"; keep only the hash.
hash_with() {
  printf '%s' "$secret" | "$@" | head -n 1 | cut -d: -f2-
}

if command -v htpasswd >/dev/null 2>&1; then
  hash_with htpasswd -inBC "$COST" u
elif command -v docker >/dev/null 2>&1 && docker info >/dev/null 2>&1; then
  hash_with docker run --rm -i httpd:2.4-alpine htpasswd -inBC "$COST" u
elif command -v python3 >/dev/null 2>&1 && python3 -c 'import bcrypt' >/dev/null 2>&1; then
  printf '%s' "$secret" | python3 -c '
import sys, bcrypt
print(bcrypt.hashpw(sys.stdin.buffer.read(), bcrypt.gensalt(rounds=12, prefix=b"2b")).decode())'
else
  echo "error: need one of: htpasswd, a running Docker daemon, or python3 with the 'bcrypt' module (pip install bcrypt)" >&2
  exit 1
fi
