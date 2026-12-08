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
  files)
    FILES="${2:?Usage: ./scripts/cucumber.sh files <feature file>[,<feature file>...] [workers]}"
    WORKERS="${3:-4}"
    cd "$PROJECT_ROOT"
    FEATURES_ROOT="src/cucumberTest/resources/features"
    FEATURE_PATHS=""
    IFS=',' read -r -a FILE_LIST <<< "$FILES"
    for FILE in "${FILE_LIST[@]}"; do
      FILE="${FILE#"${FILE%%[![:space:]]*}"}"
      FILE="${FILE#"$PROJECT_ROOT"/}"
      if [[ -f "$FILE" ]]; then
        RESOLVED="$FILE"
      elif [[ -f "$FEATURES_ROOT/$FILE" ]]; then
        RESOLVED="$FEATURES_ROOT/$FILE"
      else
        echo "Feature file not found: $FILE (give a project path or a path under $FEATURES_ROOT)" >&2
        exit 1
      fi
      FEATURE_PATHS="${FEATURE_PATHS:+$FEATURE_PATHS,}$RESOLVED"
    done
    clear_previous_worker_output
    exec ./gradlew cucumberParallel -Pcucumber.featurePaths="$FEATURE_PATHS" -Pcucumber.workers="$WORKERS" --continue
    ;;
  *)
    echo "Usage: ./scripts/cucumber.sh [regression [workers]|smoke|kafka-producer|kafka-consumer]"
    echo "       ./scripts/cucumber.sh folder <path under features>[,<path>...] [workers]"
    echo "       ./scripts/cucumber.sh files <feature file>[,<feature file>...] [workers]"
    exit 1
    ;;
esac

cd "$PROJECT_ROOT"
./gradlew "$GRADLE_TASK"
