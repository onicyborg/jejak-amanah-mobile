#!/usr/bin/env bash
# Salin kontrak terbaru dari backend lalu generate ulang client Kotlin.
set -euo pipefail
cd "$(dirname "$0")/.."
cp ../jejak-amanah-backend/openapi.json openapi.json
./gradlew generateApiClient
