#!/usr/bin/env bash
# Run backend tests inside a Maven Docker container with a cached .m2 volume.
# Usage: ./run-tests.sh   (from the backend dir, or anywhere — auto-detects)
set -euo pipefail
DIR="$(cd "$(dirname "$0")" && pwd)"
echo "Running Maven tests in: $DIR"
MSYS_NO_PATHCONV=1 docker run --rm \
  -v "$DIR:/app" \
  -v sentinel-maven-cache:/root/.m2 \
  -w /app \
  maven:3.9-eclipse-temurin-21 \
  mvn -B -e clean test "$@"
