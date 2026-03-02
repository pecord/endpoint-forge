#!/usr/bin/env bash
# ─────────────────────────────────────────────────────────────
# dev.sh — Build helper for endpoint-security-pipeline
# Works in Git Bash on Windows + native Linux/macOS
# ─────────────────────────────────────────────────────────────
set -euo pipefail

# ── Colors ──────────────────────────────────────────────────
RED='\033[0;31m'
GREEN='\033[0;32m'
YELLOW='\033[1;33m'
CYAN='\033[0;36m'
NC='\033[0m' # No Color

ok()   { echo -e "${GREEN}[OK]${NC} $*"; }
fail() { echo -e "${RED}[FAIL]${NC} $*"; }
info() { echo -e "${CYAN}[INFO]${NC} $*"; }
warn() { echo -e "${YELLOW}[WARN]${NC} $*"; }

# ── Auto-detect JAVA_HOME ──────────────────────────────────
detect_java() {
    if [ -n "${JAVA_HOME:-}" ]; then
        return
    fi
    local candidates=(
        "/c/Program Files/Eclipse Adoptium/jdk-25.0.2.10-hotspot"
        "C:/Program Files/Eclipse Adoptium/jdk-25.0.2.10-hotspot"
        "/usr/lib/jvm/temurin-25-jdk"
        "/usr/lib/jvm/java-25-openjdk"
        "$HOME/.sdkman/candidates/java/current"
    )
    for dir in "${candidates[@]}"; do
        if [ -d "$dir" ]; then
            export JAVA_HOME="$dir"
            info "Auto-detected JAVA_HOME=$JAVA_HOME"
            return
        fi
    done
    warn "JAVA_HOME not set and auto-detect failed. Gradle will try to find Java."
}

# ── Gradle wrapper ─────────────────────────────────────────
gw() {
    detect_java
    ./gradlew "$@"
}

# ── Commands ───────────────────────────────────────────────
cmd_build() {
    info "Running clean build + test..."
    gw clean build
    ok "Build successful"
}

cmd_test() {
    info "Running tests..."
    gw test
    ok "All tests passed"
}

cmd_run() {
    info "Building bootJar..."
    gw bootJar
    local jar
    jar=$(find build/libs -name "*.jar" ! -name "*-plain.jar" | head -1)
    if [ -z "$jar" ]; then
        fail "No bootJar found in build/libs/"
        exit 1
    fi
    info "Starting application: $jar"
    detect_java
    "$JAVA_HOME/bin/java" -jar "$jar"
}

cmd_docker() {
    info "Starting Docker Compose..."
    docker-compose up --build
}

cmd_down() {
    info "Stopping Docker Compose..."
    docker-compose down -v
    ok "Docker Compose stopped"
}

cmd_logs() {
    docker-compose logs -f app
}

cmd_smoke() {
    local base="http://localhost:8080"
    info "Running smoke tests against $base"

    # Check if jq is available
    local fmt="cat"
    if command -v jq &>/dev/null; then
        fmt="jq ."
    fi

    echo ""
    info "1. Get admin token"
    local token_response
    token_response=$(curl -sf -X POST "$base/api/v1/auth/token" \
        -H "Content-Type: application/json" \
        -d '{"username":"admin","password":"admin123"}')
    echo "$token_response" | $fmt
    local token
    token=$(echo "$token_response" | grep -o '"token":"[^"]*"' | cut -d'"' -f4)
    if [ -z "$token" ]; then
        fail "Failed to get token"
        exit 1
    fi
    ok "Got token"

    echo ""
    info "2. GET /api/v1/alerts (admin)"
    curl -sf "$base/api/v1/alerts" \
        -H "Authorization: Bearer $token" | $fmt
    echo ""
    ok "Alerts endpoint OK"

    echo ""
    info "3. GET /api/v1/summary (fleet summary, admin)"
    curl -sf "$base/api/v1/summary" \
        -H "Authorization: Bearer $token" | $fmt
    echo ""
    ok "Fleet summary endpoint OK"

    echo ""
    info "4. GET /actuator/health"
    curl -sf "$base/actuator/health" | $fmt
    echo ""
    ok "Health endpoint OK"

    echo ""
    ok "All smoke tests passed"
}

cmd_lint() {
    info "Running static analysis + format check..."
    local exit_code=0

    info "Running Spotless format check..."
    if gw spotlessCheck; then
        ok "Spotless: clean"
    else
        fail "Spotless: format violations (run ./dev.sh format to fix)"
        exit_code=1
    fi

    info "Running PMD..."
    if gw pmdMain pmdTest; then
        ok "PMD: clean"
    else
        fail "PMD: found issues (see build/reports/pmd/)"
        exit_code=1
    fi

    info "Running SpotBugs..."
    if gw spotbugsMain; then
        ok "SpotBugs: clean"
    else
        fail "SpotBugs: found issues (see build/reports/spotbugs/)"
        exit_code=1
    fi

    if [ $exit_code -eq 0 ]; then
        ok "All static analysis passed"
    else
        fail "Static analysis found issues"
    fi
    return $exit_code
}

cmd_format() {
    info "Auto-formatting with Spotless + palantir-java-format..."
    gw spotlessApply
    ok "Formatting complete"
}

cmd_clean() {
    info "Cleaning build artifacts..."
    gw clean
    ok "Clean complete"
}

cmd_help() {
    echo ""
    echo "Usage: ./dev.sh <command>"
    echo ""
    echo "Commands:"
    echo "  build    Clean build + test"
    echo "  test     Run tests only"
    echo "  run      Build bootJar + run locally (no Docker)"
    echo "  docker   docker-compose up --build"
    echo "  down     docker-compose down -v"
    echo "  logs     docker-compose logs -f app"
    echo "  smoke    Get token + hit all endpoints (smoke test)"
    echo "  lint     Run Spotless + PMD + SpotBugs static analysis"
    echo "  format   Auto-format code with palantir-java-format"
    echo "  clean    Clean build artifacts"
    echo "  help     Show this help"
    echo ""
}

# ── Main ───────────────────────────────────────────────────
case "${1:-help}" in
    build)  cmd_build  ;;
    test)   cmd_test   ;;
    run)    cmd_run    ;;
    docker) cmd_docker ;;
    down)   cmd_down   ;;
    logs)   cmd_logs   ;;
    smoke)  cmd_smoke  ;;
    lint)   cmd_lint   ;;
    format) cmd_format ;;
    clean)  cmd_clean  ;;
    help)   cmd_help   ;;
    *)
        fail "Unknown command: $1"
        cmd_help
        exit 1
        ;;
esac
