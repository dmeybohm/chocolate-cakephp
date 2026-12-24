#!/bin/bash
#
# Check that the packages of the main source import each other only downwards
#
# Usage:
#   ./check-package-layers.sh [source-dir]
#
# Arguments:
#   source-dir: Directory of the root package (default: the main source of this checkout)
#
# Exit codes:
#   0 - Every package keeps to the layers
#   1 - A file breaks a rule, or there is no source to check
#

set -euo pipefail

SCRIPT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
ROOT_PACKAGE="com.daveme.chocolateCakePHP"

SOURCE_DIR="${1:-$SCRIPT_DIR/../src/main/kotlin/${ROOT_PACKAGE//.//}}"

if ! cd "$SOURCE_DIR" 2>/dev/null; then
    echo "No source directory at $SOURCE_DIR"
    exit 1
fi

# One tab-separated line for each package and import line of the project:
#   package <file> <package>
#   import  <file:line> <importing package> <imported package>
# where a package is named without the root package, which itself is "root".
RECORDS="$(find . -name '*.kt' -print0 | sort -z | xargs -0 -r awk -v root="$ROOT_PACKAGE" '
    BEGIN { OFS = "\t" }
    { sub(/\r$/, "") }
    FNR == 1 { package = "" }
    $1 == "package" {
        package = $2 == root ? "root" : substr($2, length(root) + 2)
        print "package", substr(FILENAME, 3), package
    }
    $1 == "import" && index($2, root ".") == 1 {
        # The names of packages start in lower case, and a name of the root has nothing after it
        # unless it is a class:
        name = substr($2, length(root) + 2)
        imported = name ~ /^[a-z][A-Za-z0-9_]*\./ ? substr(name, 1, index(name, ".") - 1) : "root"
        print "import", substr(FILENAME, 3) ":" FNR, package, imported
    }
')"

if [[ -z "$RECORDS" ]]; then
    echo "No Kotlin files in $SOURCE_DIR"
    exit 1
fi

VIOLATIONS="$(awk -F '\t' '
    $1 == "package" && $3 ~ /\./ {
        print $2 ": the package " $3 " is more than one level below the root"
    }
    $1 == "import" && $3 == "core" && $4 != "core" {
        print $2 ": core imports " $4 ", and may import no other package"
    }
    $1 == "import" && $3 == "cake" && $4 != "cake" && $4 != "core" {
        print $2 ": cake imports " $4 ", and may import only core"
    }
    $1 == "import" && $4 == "root" && $3 != "root" && $3 != "ui" {
        print $2 ": " $3 " imports the root, and only ui may"
    }
' <<< "$RECORDS")"

# tsort names the packages of each loop on stderr, one to a line:
LOOP="$(awk -F '\t' '$1 == "import" && $3 != $4 { print $3, $4 }' <<< "$RECORDS" \
    | sort -u | { tsort 2>&1 >/dev/null || true; } \
    | awk 'NF == 2 { print $2 }' | sort -u | tr '\n' ' ')"

if [[ -n "$LOOP" ]]; then
    VIOLATIONS+="${VIOLATIONS:+$'\n'}Packages import each other in a cycle: ${LOOP% }"$'\n'
    VIOLATIONS+="$(awk -F '\t' -v loop=" $LOOP" '
        $1 == "import" && $3 != $4 && index(loop, " " $3 " ") && index(loop, " " $4 " ") {
            print "  " $2 ": " $3 " imports " $4
        }
    ' <<< "$RECORDS")"
fi

if [[ -n "$VIOLATIONS" ]]; then
    echo "$VIOLATIONS"
    exit 1
fi

echo "Every package keeps to the layers"
