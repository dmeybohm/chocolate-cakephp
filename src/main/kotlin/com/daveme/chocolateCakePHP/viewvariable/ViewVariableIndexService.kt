package com.daveme.chocolateCakePHP.viewvariable

import com.daveme.chocolateCakePHP.cake.ViewFile
import com.daveme.chocolateCakePHP.core.Settings
import com.daveme.chocolateCakePHP.view.ViewFileCache
import com.intellij.openapi.project.Project
import com.intellij.openapi.util.RecursionManager
import com.intellij.openapi.vfs.VirtualFile
import com.intellij.psi.PsiFile
import com.intellij.psi.PsiManager
import com.intellij.psi.search.GlobalSearchScope
import com.intellij.psi.util.PsiModificationTracker
import com.intellij.util.indexing.FileBasedIndex
import com.jetbrains.php.lang.PhpLanguage
import com.jetbrains.php.lang.psi.resolve.types.PhpType

/**
 * The type of a view variable, and where it is set: the offset in the `$this->set()` call in a
 * controller, or of the variable in the first assignment to it in a view file.
 */
data class ViewVariableValue(
    val possiblyIncompleteType: String,
    val startOffset: Int
) {
    val phpType: PhpType
        get() {
            val result = PhpType()
            possiblyIncompleteType.split("|").forEach {
                result.add(it)
            }
            return result
        }
}

/**
 * View variables by name.
 */
class ViewVariables : HashMap<ViewVariableName, ViewVariableValue>()

/**
 * One syntactic call; offsets identify calls independently of their indirect container names.
 */
data class ViewVariableCall(val offset: Int, val entries: List<RawViewVar>)

/**
 * Ordered, syntax-only records. Structural equality is required by the index externalizer.
 */
data class ViewVariablesWithRawVars(val calls: MutableList<ViewVariableCall> = mutableListOf())

/**
 * The records of one file under a key of the index.
 */
private data class FileRecords(val file: VirtualFile, val records: ViewVariablesWithRawVars)

/**
 * The variables a view file is given and their types, read from [ViewVariableIndexExtension].
 */
object ViewVariableIndexService {

    // A source has an offset in a file, which an edit moves before the file is saved:
    private val sourcesCache = ViewFileCache<List<ViewVariableSource>>(
        "com.daveme.chocolateCakePHP.viewvariable.ViewVariableSourceWalk",
    ) { project -> listOf(PsiModificationTracker.getInstance(project).forLanguage(PhpLanguage.INSTANCE)) }

    // The names come from the index and from the PSI of the sources, which both follow unsaved edits:
    private val namesCache = ViewFileCache<Set<ViewVariableName>>(
        "com.daveme.chocolateCakePHP.viewvariable.ViewVariableNames",
    ) { project -> listOf(PsiModificationTracker.getInstance(project).forLanguage(PhpLanguage.INSTANCE)) }

    /**
     * Visit every source that can contribute variables to [viewFile]: for every `element()` or
     * `render()` call in a view file that renders it, the `set()` calls before that call, and
     * for a direct call the data it passes; and every controller or cell action that renders it.
     * [process] returns false to stop early. See [ViewVariableSourceWalk].
     */
    private fun forEachContributingSource(
        settings: Settings,
        viewFile: ViewFile,
        process: (ViewVariableSource) -> Boolean
    ) {
        val sources = sourcesCache.get(settings.project, viewFile) {
            ViewVariableSourceWalk(settings, viewFile).sources()
        }
        for (source in sources) {
            if (!process(source)) return
        }
    }

    /**
     * The type of the variable [variableName] in [viewFile], which is the union of its types over
     * every source that sets it, or an empty type when none does. Call it in a read action, with
     * the indexes ready.
     */
    fun variableType(
        settings: Settings,
        viewFile: ViewFile,
        variableName: String,
    ): PhpType {
        // Resolving a passed value may re-enter here for the calling template (see
        // RawViewVar.resolveLocalVariableType). Two elements passing each other's variables
        // would otherwise recurse without end; the inner frame yields no type instead.
        return RecursionManager.doPreventingRecursion(Pair(viewFile, variableName), false) {
            val result = PhpType()
            forEachContributingSource(settings, viewFile) { source ->
                variableTypeOfSource(settings.project, source, variableName)?.let { result.add(it) }
                true
            }
            result
        } ?: PhpType()
    }

    private fun variableTypeOfSource(
        project: Project,
        source: ViewVariableSource,
        variableName: String
    ): PhpType? {
        val result = PhpType()
        for ((file, records) in lookupRawVars(project, source)) {
            val psiFile = PsiManager.getInstance(project).findFile(file)
            sourceEntries(records, psiFile, source is ViewVariableSource.ElementCallData)
                .filter { it.variableName == variableName }
                .forEach { result.add(it.resolveType(project, psiFile)) }
        }
        return result.takeUnless { it.types.isEmpty() }
    }

    /**
     * The records [source] contributes. Finish index access before loading PSI, expanding
     * arguments, or resolving types.
     *
     * A view-set or element-data source reads only its own file, since other files can share
     * its canonical key.
     */
    private fun lookupRawVars(
        project: Project,
        source: ViewVariableSource,
    ): List<FileRecords> {
        val result = mutableListOf<FileRecords>()
        val scope = GlobalSearchScope.allScope(project)
        val inFile = when (source) {
            is ViewVariableSource.ViewSet -> source.file
            is ViewVariableSource.ElementCallData -> source.file
            is ViewVariableSource.ControllerAction -> null
        }
        FileBasedIndex.getInstance().processValues(
            VIEW_VARIABLE_INDEX_KEY,
            source.key,
            inFile,
            { file, records ->
                result.add(FileRecords(file, records))
                true
            },
            scope,
        )
        if (source is ViewVariableSource.ViewSet) {
            return result.map { (file, records) ->
                val calls = records.calls.filterTo(mutableListOf()) { it.offset < source.visibleBefore }
                FileRecords(file, ViewVariablesWithRawVars(calls))
            }
        }
        if (source is ViewVariableSource.ElementCallData) {
            return result.map { (file, records) ->
                val calls = records.calls.filterTo(mutableListOf()) { it.offset == source.callOffset }
                FileRecords(file, ViewVariablesWithRawVars(calls))
            }
        }
        return result.sortedBy { it.file.path }
    }

    /**
     * set() calls overwrite in source order; separate element renderings are alternatives.
     */
    private fun sourceEntries(
        records: ViewVariablesWithRawVars,
        psiFile: PsiFile?,
        elementData: Boolean
    ): List<RawViewVar> {
        val calls = records.calls.map { call ->
            call.entries.flatMap { concreteEntries(it, psiFile) }
                .associateBy { it.variableName }.values.toList()
        }
        return if (elementData) {
            calls.flatten()
        } else {
            calls.flatten().associateBy { it.variableName }.values.toList()
        }
    }

    /**
     * Every variable available in [viewFile], with its resolved type.
     *
     * Sources are alternatives: a `set()` in another file or passed element data may not apply
     * on every render, so a variable's type is the union over every source that sets it, like
     * [variableType]. Within one source, `set()` calls overwrite in call order. Call it in a read
     * action, with the indexes ready.
     */
    fun variables(
        settings: Settings,
        viewFile: ViewFile,
    ): ViewVariables {
        val result = ViewVariables()
        forEachContributingSource(settings, viewFile) { source ->
            lookupRawVars(settings.project, source).forEach { (file, records) ->
                val sourcePsiFile = PsiManager.getInstance(settings.project).findFile(file)
                sourceEntries(records, sourcePsiFile, source is ViewVariableSource.ElementCallData).forEach { entry ->
                    val resolvedType = PhpType().also { it.add(entry.resolveType(settings.project, sourcePsiFile)) }
                    val previous = result[entry.variableName]
                    if (previous != null) {
                        resolvedType.add(previous.phpType)
                    }
                    result[entry.variableName] = ViewVariableValue(
                        resolvedType.toString(),
                        previous?.startOffset ?: entry.offset,
                    )
                }
            }
            true
        }
        return result
    }

    /**
     * Whether [viewFile] is given the variable [variableName]. This is faster than [variableType], as
     * it resolves no type. Call it in a read action, with the indexes ready.
     */
    fun hasVariable(
        settings: Settings,
        viewFile: ViewFile,
        variableName: String
    ): Boolean =
        variableName in namesCache.get(settings.project, viewFile) { variableNames(settings, viewFile) }

    private fun variableNames(
        settings: Settings,
        viewFile: ViewFile,
    ): Set<ViewVariableName> {
        val names = HashSet<ViewVariableName>()
        forEachContributingSource(settings, viewFile) { source ->
            addVariableNamesOfSource(settings.project, source, names)
            true
        }
        return names
    }

    /**
     * Add the names of the variables of one source to [names], without resolving their types.
     *
     * Static patterns (PAIR, ARRAY, COMPACT, TUPLE) are read from stored records with no PSI
     * loading; dynamic patterns (VARIABLE_ARRAY, VARIABLE_COMPACT, VARIABLE_PAIR, MIXED_TUPLE)
     * need the source file's PSI to find the assignment that names the variables.
     */
    private fun addVariableNamesOfSource(
        project: Project,
        source: ViewVariableSource,
        names: MutableSet<ViewVariableName>
    ) {
        for ((file, records) in lookupRawVars(project, source)) {
            val (indirect, direct) = records.calls.flatMap { it.entries }.partition { it.varKind in DYNAMIC_KINDS }
            direct.mapTo(names) { it.variableName }
            if (indirect.isNotEmpty()) {
                val psiFile = PsiManager.getInstance(project).findFile(file)
                indirect.flatMap { concreteEntries(it, psiFile) }.mapTo(names) { it.variableName }
            }
        }
    }
}
