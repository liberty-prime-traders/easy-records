#!/usr/bin/env bash
set -euo pipefail

LANE="${1:-regression}"
PROJECT_ROOT="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"

case "$LANE" in
  smoke)          GRADLE_TASK="cucumberSmokeTest" ;;
  kafka-producer) GRADLE_TASK="cucumberKafkaProducerTest" ;;
  kafka-consumer) GRADLE_TASK="cucumberKafkaConsumerTest" ;;
  regression)     GRADLE_TASK="cucumberRegressionTest" ;;
  folder)
    FOLDER="${2:?Usage: ./scripts/cucumber.sh folder <path under features> [workers]}"
    WORKERS="${3:-4}"
    cd "$PROJECT_ROOT"
    exec ./gradlew cucumberParallel --parallel -Pcucumber.folder="$FOLDER" -Pcucumber.workers="$WORKERS"
    ;;
  *)
    echo "Usage: ./scripts/cucumber.sh [smoke|kafka-producer|kafka-consumer|regression]"
    echo "       ./scripts/cucumber.sh folder <path under features> [workers]"
    exit 1
    ;;
esac

cd "$PROJECT_ROOT"
./gradlew "$GRADLE_TASK"
