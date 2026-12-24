#!/bin/bash
#
# Tests for check-package-layers.sh
#

set -uo pipefail

SCRIPT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
SCRIPT_UNDER_TEST="$SCRIPT_DIR/check-package-layers.sh"
ROOT_PACKAGE="com.daveme.chocolateCakePHP"

TEMP_DIR="$(mktemp -d)"
trap 'rm -rf "$TEMP_DIR"' EXIT

# Test counter
TESTS_RUN=0
TESTS_PASSED=0
TESTS_FAILED=0

# Helper functions
pass() {
    echo "✓ $1"
    ((TESTS_PASSED++))
    ((TESTS_RUN++))
}

fail() {
    echo "✗ $1"
    if [ $# -gt 1 ]; then
        echo "  $2"
    fi
    ((TESTS_FAILED++))
    ((TESTS_RUN++))
}

# Writes <dir>/<file> in the package <package> ("" for the root), importing the names that follow
source_file() {
    local dir="$1" file="$2" package="$3"
    shift 3
    mkdir -p "$(dirname "$dir/$file")"
    {
        echo "package $ROOT_PACKAGE${package:+.$package}"
        echo ""
        echo "import com.intellij.openapi.project.Project"
        local name
        for name in "$@"; do
            echo "import $ROOT_PACKAGE.$name"
        done
    } > "$dir/$file"
}

# Writes a source tree that keeps to the layers
layered_source() {
    local dir="$1"
    rm -rf "$dir"
    source_file "$dir" Wiring.kt "" core.Settings model.Tables
    source_file "$dir" core/Settings.kt core
    source_file "$dir" cake/Cells.kt cake core.Settings
    source_file "$dir" controller/Markers.kt controller cake.Cells core.Settings
    source_file "$dir" model/Tables.kt model cake.isTable controller.Markers
    source_file "$dir" routing/Routes.kt routing cake.Cells
    source_file "$dir" ui/Form.kt ui rebuildIndexes routing.Routes
}

expect_pass() {
    local name="$1" output
    if output="$("$SCRIPT_UNDER_TEST" "$TEMP_DIR/src" 2>&1)"; then
        pass "$name"
    else
        fail "$name" "$output"
    fi
}

# Expects a failure whose output is the lines given
expect_failure() {
    local name="$1" output expected
    shift
    expected="$(printf '%s\n' "$@")"
    if output="$("$SCRIPT_UNDER_TEST" "$TEMP_DIR/src" 2>&1)"; then
        fail "$name" "Passed, and should fail"
    elif [[ "$output" != "$expected" ]]; then
        fail "$name" "Got: $output"
    else
        pass "$name"
    fi
}

test_layered_source_passes() {
    layered_source "$TEMP_DIR/src"
    expect_pass "Source that keeps to the layers passes"
}

test_core_importing_a_package_fails() {
    layered_source "$TEMP_DIR/src"
    source_file "$TEMP_DIR/src" core/Names.kt core routing.Routes
    # routing imports cake, which imports core, so this is a cycle too:
    expect_failure "An import in core fails" \
        "core/Names.kt:4: core imports routing, and may import no other package" \
        "Packages import each other in a cycle: cake core routing" \
        "  cake/Cells.kt:4: cake imports core" \
        "  core/Names.kt:4: core imports routing" \
        "  routing/Routes.kt:4: routing imports cake"
}

test_cake_importing_a_feature_fails() {
    layered_source "$TEMP_DIR/src"
    source_file "$TEMP_DIR/src" entity/Entities.kt entity
    source_file "$TEMP_DIR/src" cake/Names.kt cake core.Settings entity.Entities
    expect_failure "An import of a feature in cake fails" \
        "cake/Names.kt:5: cake imports entity, and may import only core"
}

test_nested_package_fails() {
    layered_source "$TEMP_DIR/src"
    source_file "$TEMP_DIR/src" routing/rules/Rules.kt routing.rules
    expect_failure "A package two levels down fails" \
        "routing/rules/Rules.kt: the package routing.rules is more than one level below the root"
}

test_importing_a_class_of_the_root_fails() {
    layered_source "$TEMP_DIR/src"
    source_file "$TEMP_DIR/src" routing/Names.kt routing Wiring
    expect_failure "An import of a class of the root fails" \
        "routing/Names.kt:4: routing imports the root, and only ui may"
}

test_importing_a_member_of_the_root_fails() {
    layered_source "$TEMP_DIR/src"
    source_file "$TEMP_DIR/src" routing/Names.kt routing Wiring.KEY
    expect_failure "An import of a member of a class of the root fails" \
        "routing/Names.kt:4: routing imports the root, and only ui may"
}

test_importing_a_function_of_the_root_fails() {
    layered_source "$TEMP_DIR/src"
    source_file "$TEMP_DIR/src" routing/Names.kt routing rebuildIndexes
    expect_failure "An import of a function of the root fails" \
        "routing/Names.kt:4: routing imports the root, and only ui may"
}

test_cycle_fails() {
    layered_source "$TEMP_DIR/src"
    source_file "$TEMP_DIR/src" controller/Names.kt controller model.Tables
    expect_failure "A cycle fails, and names the files that import each other" \
        "Packages import each other in a cycle: controller model" \
        "  controller/Names.kt:4: controller imports model" \
        "  model/Tables.kt:5: model imports controller"
}

test_missing_source_fails() {
    rm -rf "$TEMP_DIR/src"
    expect_failure "A missing source directory fails" "No source directory at $TEMP_DIR/src"
}

test_empty_source_fails() {
    rm -rf "$TEMP_DIR/src"
    mkdir -p "$TEMP_DIR/src"
    expect_failure "A source directory with no Kotlin files fails" "No Kotlin files in $TEMP_DIR/src"
}

# The default source is that of the script's own checkout, and not of a worktree inside it
test_nested_worktree_is_not_read() {
    local checkout="$TEMP_DIR/checkout" path="src/main/kotlin/${ROOT_PACKAGE//.//}" output
    layered_source "$checkout/$path"
    layered_source "$checkout/worktree/other/$path"
    source_file "$checkout/worktree/other/$path" core/Names.kt core routing.Routes
    mkdir -p "$checkout/scripts"
    cp "$SCRIPT_UNDER_TEST" "$checkout/scripts/"
    if output="$("$checkout/scripts/check-package-layers.sh" 2>&1)"; then
        pass "A nested worktree is not read"
    else
        fail "A nested worktree is not read" "$output"
    fi
}

# Run all tests
echo "Running check-package-layers.sh tests..."
echo ""

test_layered_source_passes
test_core_importing_a_package_fails
test_cake_importing_a_feature_fails
test_nested_package_fails
test_importing_a_class_of_the_root_fails
test_importing_a_member_of_the_root_fails
test_importing_a_function_of_the_root_fails
test_cycle_fails
test_missing_source_fails
test_empty_source_fails
test_nested_worktree_is_not_read

# Summary
echo ""
echo "================================"
echo "Tests run: $TESTS_RUN"
echo "Passed: $TESTS_PASSED"
echo "Failed: $TESTS_FAILED"
echo "================================"

[ $TESTS_FAILED -eq 0 ] && exit 0 || exit 1
