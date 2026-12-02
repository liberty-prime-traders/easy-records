#!/usr/bin/env bash
set -euo pipefail

LANE="${1:-regression}"
PROJECT_ROOT="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"

# The JaCoCo agent appends to an existing exec file and the coverage reports merge every cucumberWorker*.exec, so a
# parallel run starts without the files of earlier runs, including workers a larger earlier run had and this one lacks.
# The JUnit XML is cleared too: each worker task cleans its own results folder, but a run with fewer workers leaves the
# folders of the workers it does not start, and their old failures read as current ones.
clear_previous_worker_output() {
  rm -rf "$PROJECT_ROOT"/build/test-results/cucumberWorker*
  rm -f "$PROJECT_ROOT"/build/jacoco/cucumberWorker*.exec "$PROJECT_ROOT"/build/reports/cucumber-worker-*.html \
    "$PROJECT_ROOT"/build/reports/cucumber-worker-*.json
}

case "$LANE" in
  smoke)          GRADLE_TASK="cucumberSmokeTest" ;;
  kafka-producer) GRADLE_TASK="cucumberKafkaProducerTest" ;;
  kafka-consumer) GRADLE_TASK="cucumberKafkaConsumerTest" ;;
  regression)
    WORKERS="${2:-4}"
    cd "$PROJECT_ROOT"
    clear_previous_worker_output
    exec ./gradlew cucumberParallel -Pcucumber.workers="$WORKERS" --continue
    ;;
  folder)
    FOLDER="${2:?Usage: ./scripts/cucumber.sh folder <path>[,<path>...] [workers]}"
    WORKERS="${3:-4}"
    cd "$PROJECT_ROOT"
    clear_previous_worker_output
    exec ./gradlew cucumberParallel -Pcucumber.folder="$FOLDER" -Pcucumber.workers="$WORKERS" --continue
    ;;
  *)
    echo "Usage: ./scripts/cucumber.sh [regression [workers]|smoke|kafka-producer|kafka-consumer]"
    echo "       ./scripts/cucumber.sh folder <path under features>[,<path>...] [workers]"
    exit 1
    ;;
esac

cd "$PROJECT_ROOT"
./gradlew "$GRADLE_TASK"
