#!/usr/bin/env bash
# Vérifications locales, identiques à la CI GitHub Actions (.github/workflows/android.yml),
# à lancer avant un push tant que GitHub Actions n'est pas disponible sur le compte.
#   ./verifier.sh            (options transmises à Gradle, ex. --offline)
set -euo pipefail
cd "$(dirname "$0")"
./gradlew testDebugUnitTest assembleDebug "$@"   # ex. ./verifier.sh --offline
printf '\n\033[1m== Tout est vert\033[0m\n'
