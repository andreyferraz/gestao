#!/bin/bash
set -euo pipefail

export JAVA_HOME="$(/usr/libexec/java_home -v 21)"
export PATH="$JAVA_HOME/bin:$PATH"

SCRIPT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
LOCAL_ENV_FILE="$SCRIPT_DIR/.env.local"

if [ -z "${APP_ENCRYPTION_KEY:-}" ]; then
  if [ ! -f "$LOCAL_ENV_FILE" ]; then
    (
      umask 077
      echo "APP_ENCRYPTION_KEY=$(openssl rand -base64 32)" > "$LOCAL_ENV_FILE"
    )
    echo "Chave local gerada em .env.local (nao versionada no Git)."
  fi
  set -a
  # shellcheck disable=SC1090
  source "$LOCAL_ENV_FILE"
  set +a
fi

export APP_SECURITY_ENCRYPTION_REQUIRED="${APP_SECURITY_ENCRYPTION_REQUIRED:-true}"

echo "Usando Java: $(java -version 2>&1 | head -1)"
exec ./mvnw spring-boot:run "$@"
