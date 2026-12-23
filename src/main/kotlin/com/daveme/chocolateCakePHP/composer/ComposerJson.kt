package com.daveme.chocolateCakePHP.composer

import com.daveme.chocolateCakePHP.php.removeFromEnd

/**
 * The facts the plugin needs from a project's composer.json.
 */
data class ComposerInfo(
    val cakePhpMajorVersions: Set<Int>? = null,
    val cakePhpSpecificMajorVersion: Int? = null,
    val cakePhpUnversionedAlternative: Boolean = false,
    val appDirectory: String? = null,
)

private val REQUIRE_PATH = listOf("require")
private val PSR4_PATH = listOf("autoload", "psr-4")

/**
 * Extract CakePHP-related facts from the contents of a composer.json file.
 *
 * - [ComposerInfo.cakePhpMajorVersions] is the set of major versions the
 *   `cakephp/cakephp` constraint in `require` allows, or null if absent.
 * - [ComposerInfo.cakePhpSpecificMajorVersion] is the highest major version
 *   the constraint allows, or null when an alternative has no upper bound.
 * - [ComposerInfo.cakePhpUnversionedAlternative] is true when that constraint
 *   has an alternative with no version number, such as `dev-master`.
 * - [ComposerInfo.appDirectory] is the directory mapped to [namespace] under
 *   `autoload.psr-4`, with any trailing slash removed, or null if absent.
 *
 * Uses [scanJsonEntries], so malformed input yields whatever facts survive
 * rather than failing. Duplicate keys are last-wins at every level, as in
 * Composer's own `json_decode`: a repeated `require` or `autoload` block
 * replaces the earlier one, and a repeated key inside a block does too.
 */
fun parseComposerJson(contents: String, namespace: String): ComposerInfo {
    val entries = scanJsonEntries(contents)
    val targetNamespace = canonicalNamespace(namespace)
    val cakePhpConstraint = membersOfLastObject(entries, REQUIRE_PATH)
        .lastOrNull { it.key == "cakephp/cakephp" }
        ?.let { it.value ?: "" }
    return ComposerInfo(
        cakePhpMajorVersions = cakePhpConstraint?.let { constraintMajorVersions(it) },
        cakePhpSpecificMajorVersion = cakePhpConstraint?.let { constraintSpecificMajorVersion(it) },
        cakePhpUnversionedAlternative = cakePhpConstraint
            ?.let { hasUnversionedAlternative(it) } ?: false,
        appDirectory = membersOfLastObject(entries, PSR4_PATH)
            .lastOrNull { canonicalNamespace(it.key) == targetNamespace }
            ?.value
            ?.removeFromEnd("/"),
    )
}

private val ALTERNATIVE_SEPARATOR = Regex("""\|\|?""")
private val LEADING_MAJOR_VERSION = Regex("""^[<>=!^~\s]*v?(\d+)""")

/**
 * The major versions a Composer version constraint selects, one per `||`
 * alternative: the highest a bounded alternative allows, which is what
 * Composer installs, and otherwise the alternative's lower bound.
 * Alternatives that do not start with a version number, such as
 * `dev-master` or `*`, contribute nothing.
 */
fun constraintMajorVersions(constraint: String): Set<Int> =
    constraint.split(ALTERNATIVE_SEPARATOR)
        .mapNotNull { alternativeHighestMajor(it) ?: leadingMajorVersion(it) }
        .toSet()

private val PLAIN_CONSTRAINT = Regex("""^\s*[\^~]?v?(\d+)(?:\.(?:\d+|\*|x))*\s*$""")
private val HYPHEN_RANGE = Regex("""^\s*v?\d+(?:\.\d+)*\s+-\s+v?(\d+)(?:\.\d+)*\s*$""")
private val UPPER_BOUND = Regex("""(<=?)\s*v?(\d+)(?:\.(\d+))?(?:\.(\d+))?""")
private val LOWER_BOUND = Regex(""">=?\s*v?(\d+)""")

/**
 * The highest major version a Composer version constraint allows, or null
 * when it cannot be told: a plain form (`5.0.*`, `^4.3`, `~3.10`) names its
 * own major, an operator form takes it from its upper bound (`<4.0` allows
 * up to 3, `<4.1` or `<=4.0` up to 4) and a hyphen range from its end. A
 * lower bound is optional, so `<5.0` allows up to 4. An alternative with no
 * upper bound, such as `>=4.0` or `dev-master`, allows anything, so the
 * whole constraint is unknown.
 */
fun constraintSpecificMajorVersion(constraint: String): Int? {
    val majors = constraint.split(ALTERNATIVE_SEPARATOR).map { alternativeHighestMajor(it) }
    return if (majors.all { it != null }) majors.filterNotNull().maxOrNull() else null
}

private fun alternativeHighestMajor(alternative: String): Int? {
    PLAIN_CONSTRAINT.matchEntire(alternative)?.let { return it.groupValues[1].toInt() }
    HYPHEN_RANGE.matchEntire(alternative)?.let { return it.groupValues[1].toInt() }
    val upper = UPPER_BOUND.findAll(alternative).map { match ->
        val (operator, major, minor, patch) = match.destructured
        val startsTheMajor = (minor.ifEmpty { "0" }.toInt() == 0) && (patch.ifEmpty { "0" }.toInt() == 0)
        if (operator == "<" && startsTheMajor) major.toInt() - 1 else major.toInt()
    }.minOrNull() ?: return null
    val lower = LOWER_BOUND.findAll(alternative).mapNotNull { it.groupValues[1].toIntOrNull() }.maxOrNull() ?: 0
    return upper.takeIf { it >= lower }
}

/**
 * Whether a Composer version constraint has an alternative that does not
 * start with a version number, such as `dev-master` or `*`.
 */
fun hasUnversionedAlternative(constraint: String): Boolean =
    constraint.split(ALTERNATIVE_SEPARATOR)
        .any { leadingMajorVersion(it) == null }

private fun leadingMajorVersion(alternative: String): Int? =
    LEADING_MAJOR_VERSION.find(alternative.trim())?.groupValues?.get(1)?.toIntOrNull()

/**
 * The direct members of the last object found at [path], in document order.
 *
 * The scanner emits an object's key (with a null value) before the entries
 * inside it, so the last object at [path] is the run of entries with that
 * exact path that follows the last opener of [path] inside the last object
 * at its parent path. Members of earlier duplicate objects are excluded.
 */
private fun membersOfLastObject(entries: List<JsonEntry>, path: List<String>): List<JsonEntry> {
    var range = entries.indices
    for (depth in 1..path.size) {
        val parentPath = path.subList(0, depth - 1)
        val key = path[depth - 1]
        val opener = (range.last downTo range.first).firstOrNull {
            entries[it].path == parentPath && entries[it].key == key
        } ?: return emptyList()
        // The object ends at the next member of its parent, or at the end of the parent.
        val end = (opener + 1..range.last).firstOrNull { entries[it].path == parentPath }
            ?: range.last + 1
        range = opener + 1 until end
    }
    return range.map { entries[it] }.filter { it.path == path }
}

/**
 * Normalise a namespace for comparison: no leading backslash, exactly one
 * trailing backslash. Applied to both the namespace from config/app.php and
 * the psr-4 key from composer.json, so `\App`, `App`, `App\` and `\App\`
 * all compare equal.
 */
private fun canonicalNamespace(namespace: String): String =
    namespace.trim('\\') + "\\"

