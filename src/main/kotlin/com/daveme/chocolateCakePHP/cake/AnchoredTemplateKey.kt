package com.daveme.chocolateCakePHP.cake

import com.daveme.chocolateCakePHP.core.Settings
import com.daveme.chocolateCakePHP.core.pluginPrefixOf

/**
 * Where a template key is under a templates directory.
 */
sealed interface TemplateAnchor {
    /**
     * Whether the key comes from the default path, which applies when the code sets no template
     * path.
     */
    val fromDefaultPath: Boolean

    /**
     * Under the template path [path], spelled with a trailing slash.
     */
    data class UnderPath(val path: String, override val fromDefaultPath: Boolean) : TemplateAnchor

    /**
     * At the templates root, because the template path is the controller's name.
     */
    data class ByRootRule(override val fromDefaultPath: Boolean) : TemplateAnchor

    /**
     * At the templates root, because the name starts with a slash.
     */
    object ByLeadingSlash : TemplateAnchor {
        override val fromDefaultPath = false
    }

    /**
     * At the templates root, because the name starts with a dot.
     */
    object ByLeadingDot : TemplateAnchor {
        override val fromDefaultPath = false
    }
}

/**
 * A path under a templates directory, without the extension, that a template name can have, with
 * the plugin its prefix names. [written] is the key before its `.`, `..` and empty parts were
 * resolved.
 */
data class AnchoredTemplateKey(
    val key: String,
    val plugin: String?,
    val anchor: TemplateAnchor,
    val written: String = key,
) {

    /**
     * The key of the data view file of this template for [extension], or null when it has none.
     * The subdirectory goes after the template path, or before the whole key by the root rule.
     */
    fun dataViewKey(extension: String, conventions: ViewConventions): String? =
        when (anchor) {
            is TemplateAnchor.UnderPath ->
                resolveTemplateKey(anchor.path + extension + "/" + written.removePrefix(anchor.path))
            is TemplateAnchor.ByRootRule ->
                if (conventions == ViewConventions.CakeTwo) null else resolveTemplateKey("$extension/$written")
            TemplateAnchor.ByLeadingSlash, TemplateAnchor.ByLeadingDot -> null
        }
}

/**
 * The paths under a templates directory that the template name [name] given in code can have in
 * [context], the default last.
 *
 * A name with a slash that is in a plugin, by its prefix or by the context, is at the templates root
 * for a template path equal to the controller's name, compared as written. The parts of each path are
 * resolved after that, and a path above the templates directory is left out.
 */
fun templateKeysOf(settings: Settings, name: String, context: TemplateContext): List<AnchoredTemplateKey> =
    unresolvedTemplateKeysOf(settings, name, context)
        .mapNotNull { anchoredKey -> resolveTemplateKey(anchoredKey.key)?.let { anchoredKey.copy(key = it) } }

/**
 * The keys [templateKeysOf] gives, before the parts of their paths are resolved, with those that
 * are above the templates directory.
 */
internal fun unresolvedTemplateKeysOf(
    settings: Settings,
    name: String,
    context: TemplateContext,
): List<AnchoredTemplateKey> {
    val prefix = settings.pluginPrefixOf(name)
    val plugin = prefix?.pluginName
    val rest = prefix?.rest ?: name
    val dotRooted = context.conventions.dotRootedPath(rest)
    return when {
        dotRooted != null -> listOf(AnchoredTemplateKey(dotRooted, plugin, TemplateAnchor.ByLeadingDot))
        rest.startsWith('/') -> listOf(AnchoredTemplateKey(rest.substring(1), plugin, TemplateAnchor.ByLeadingSlash))
        else -> keysUnderPaths(rest, plugin, context)
    }
}

// The keys of the name [rest], in [plugin] if its prefix names one, under each template path of
// [context] and then under the default path:
private fun keysUnderPaths(rest: String, plugin: String?, context: TemplateContext): List<AnchoredTemplateKey> {
    val inflected = inflectedTemplateName(rest)
    val followsRootRule = (plugin ?: context.plugin) != null && rest.contains('/') && context.controllerName != null
    fun isControllerName(path: String) = followsRootRule && path == context.controllerName

    val underTemplatePaths = context.templatePaths.map { path ->
        if (isControllerName(path)) {
            AnchoredTemplateKey(inflected, plugin, TemplateAnchor.ByRootRule(fromDefaultPath = false))
        } else {
            val directory = joinTemplateKey(path).let { if (it.isEmpty()) "" else "$it/" }
            AnchoredTemplateKey(
                joinTemplateKey(path, inflected),
                plugin,
                TemplateAnchor.UnderPath(directory, fromDefaultPath = false),
            )
        }
    }
    val underDefaultPath = if (isControllerName(context.defaultPath.removeSuffix("/"))) {
        AnchoredTemplateKey(inflected, plugin, TemplateAnchor.ByRootRule(fromDefaultPath = true))
    } else {
        AnchoredTemplateKey(
            context.defaultPath + inflected,
            plugin,
            TemplateAnchor.UnderPath(context.defaultPath, fromDefaultPath = true),
        )
    }
    return underTemplatePaths + underDefaultPath
}
