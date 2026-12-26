package com.daveme.chocolateCakePHP.viewfileindex

import com.daveme.chocolateCakePHP.cake.TemplateContext
import com.daveme.chocolateCakePHP.cake.ViewConventions
import com.daveme.chocolateCakePHP.cake.ViewName
import com.daveme.chocolateCakePHP.cake.actionOwnerKindOf
import com.daveme.chocolateCakePHP.cake.camelCaseToUnderscore
import com.daveme.chocolateCakePHP.cake.cellDirNameOfSourceFile
import com.daveme.chocolateCakePHP.cake.controllerPathOfControllerFile
import com.daveme.chocolateCakePHP.cake.defaultPathOfSourceFile
import com.daveme.chocolateCakePHP.cake.endOfRelativeName
import com.daveme.chocolateCakePHP.cake.inflectedTemplateName
import com.daveme.chocolateCakePHP.cake.isActionName
import com.daveme.chocolateCakePHP.cake.isCakeCellFile
import com.daveme.chocolateCakePHP.cake.joinTemplateKey
import com.daveme.chocolateCakePHP.cake.parseCellName
import com.daveme.chocolateCakePHP.cake.renderedTemplateName
import com.daveme.chocolateCakePHP.cake.resolveTemplateKey
import com.daveme.chocolateCakePHP.cake.templateKeyOfAction
import com.daveme.chocolateCakePHP.cake.templateKeyOfName
import com.daveme.chocolateCakePHP.cake.templateKeysOf
import com.daveme.chocolateCakePHP.cake.templatePathSetterMethods
import com.daveme.chocolateCakePHP.cake.templatesDirOfViewFile
import com.daveme.chocolateCakePHP.cake.viewFileOf
import com.daveme.chocolateCakePHP.core.MethodDeclaration
import com.daveme.chocolateCakePHP.core.ScopeAssignments
import com.daveme.chocolateCakePHP.core.Settings
import com.daveme.chocolateCakePHP.core.methodDeclarations
import com.daveme.chocolateCakePHP.core.stringLiteralValue
import com.intellij.lang.ASTNode
import com.intellij.openapi.project.guessProjectDir
import com.intellij.openapi.vfs.VirtualFile
import com.intellij.psi.PsiFile
import com.intellij.psi.util.PsiTreeUtil
import com.intellij.util.indexing.DataIndexer
import com.intellij.util.indexing.FileContent
import com.jetbrains.php.lang.psi.elements.PhpClass

object ViewFileDataIndexer : DataIndexer<String, List<ViewReferenceData>, FileContent> {

    override fun map(inputData: FileContent): MutableMap<String, List<ViewReferenceData>> {
        val psiFile = inputData.psiFile
        val project = psiFile.project
        val projectDir = project.guessProjectDir() ?: return mutableMapOf()
        val settings = Settings.getInstance(project)

        if (!settings.enabled) {
            return mutableMapOf()
        }

        val virtualFile = psiFile.virtualFile
        if (virtualFile.nameWithoutExtension.endsWith("Test")) {
            return mutableMapOf()
        }

        val rootNode = psiFile.node ?: return mutableMapOf()
        val scopeAssignments = ScopeAssignments()
        val text = inputData.contentAsText
        val scan = scanViewReferences(settings, rootNode, text, scopeAssignments)

        val actionOwnerKind = actionOwnerKindOf(settings, virtualFile)
        val isController = actionOwnerKind != null
        if (scan.isEmpty() && !isController) {
            return mutableMapOf()
        }

        val methods = if (actionOwnerKind == null) {
            emptyList()
        } else {
            rootNode.methodDeclarations()
                .filter { it.isPublic && isActionName(it.name, actionOwnerKind) }
        }

        val renderingConventions = ViewConventions.ofRenderingFile(settings, virtualFile)
        val viewPathAssignments = if (
            !renderingConventions.readsViewPathProperty || !text.contains("viewPath")
        ) {
            emptyList()
        } else {
            findFieldAssignments(rootNode, "viewPath", scopeAssignments)
                .filter { it.fieldName == "viewPath" }
        }
        val templatePathSetters = scannedTemplatePathSetters(scan.viewBuilderCalls, viewPathAssignments)

        val references = SourceFileReferences(
            projectDir,
            settings,
            psiFile,
            isController,
            renderingConventions,
            templatePathSetters.groupBy { it.containingMethodStartOffset },
        )
        references.indexLayoutReferences(scan)
        references.indexRenderCalls(scan.renderCalls)
        references.indexElementCalls(scan.elementCalls)
        references.indexViewFieldAssignments(scan.viewFieldAssignments)
        references.indexViewBuilderCalls(scan.viewBuilderCalls)
        references.indexActionsUnderTemplatePaths(templatePathSetters, methods)
        references.indexCellReferences(scan.cellReferences)

        if (isController) {
            references.indexImplicitRender(methods)
        }

        return references.byTemplateKey
    }
}

/**
 * The calls and assignments of one file that name a view, a layout, an element or a cell.
 */
private class ScannedReferences(
    val renderCalls: List<ScannedMethodCall>,
    val elementCalls: List<ScannedMethodCall>,
    val viewLayoutCalls: List<ScannedMethodCall>,
    val viewFieldAssignments: List<ScannedFieldAssignment>,
    val layoutAssignments: List<ScannedFieldAssignment>,
    val viewBuilderCalls: List<ScannedViewBuilderCall>,
    val cellReferences: List<ScannedCellReference>,
) {
    fun isEmpty(): Boolean =
        renderCalls.isEmpty() &&
            elementCalls.isEmpty() &&
            viewLayoutCalls.isEmpty() &&
            viewFieldAssignments.isEmpty() &&
            layoutAssignments.isEmpty() &&
            viewBuilderCalls.isEmpty() &&
            cellReferences.isEmpty()
}

// The text of the file is searched first, to not walk it for calls it does not have:
private fun scanViewReferences(
    settings: Settings,
    rootNode: ASTNode,
    text: CharSequence,
    scopeAssignments: ScopeAssignments
): ScannedReferences {
    fun callsOnThis(methodName: String) =
        findMethodCallsByName(rootNode, methodName, scopeAssignments).filter { it.receiverText == "this" }

    fun assignmentsOnThis(fieldName: String) =
        findFieldAssignments(rootNode, fieldName, scopeAssignments)
            .filter { it.receiverText == "this" && it.assignedValues.isNotEmpty() }

    val hasLayout = text.contains("layout", ignoreCase = true)
    val hasViewBuilder = text.contains("viewBuilder", ignoreCase = true)
    val hasCell = settings.cakeThreeOrLaterEnabled && text.contains("cell", ignoreCase = true)
    return ScannedReferences(
        renderCalls = callsOnThis("render"),
        elementCalls = callsOnThis("element").filter { it.firstParameterValues.isNotEmpty() },
        viewLayoutCalls = if (hasLayout) {
            listOf("setLayout", "layout").flatMap { name ->
                callsOnThis(name)
                    .filter { it.firstParameterValues.isNotEmpty() }
                    .map { it.copy(methodName = name) }
            }
        } else {
            emptyList()
        },
        viewFieldAssignments = assignmentsOnThis("view"),
        layoutAssignments = assignmentsOnThis("layout"),
        viewBuilderCalls = if (hasViewBuilder) {
            findViewBuilderCalls(rootNode, scopeAssignments).filter { it.parameterValues.isNotEmpty() }
        } else {
            emptyList()
        },
        cellReferences = if (hasCell) findCellReferences(rootNode, scopeAssignments) else emptyList(),
    )
}

private fun scannedTemplatePathSetters(
    builderCalls: List<ScannedViewBuilderCall>,
    viewPathAssignments: List<ScannedFieldAssignment>
): List<ScannedTemplatePathSetter> {
    val calls = builderCalls.filter { it.methodName in templatePathSetterMethods }.map {
        ScannedTemplatePathSetter(
            it.methodName,
            it.parameterValues,
            it.offset,
            it.containingMethodStartOffset,
            it.containingMethodName,
        )
    }
    val assignments = viewPathAssignments.map {
        ScannedTemplatePathSetter(
            it.fieldName,
            it.assignedValues,
            it.offset,
            it.containingMethodStartOffset,
            it.containingMethodName,
        )
    }
    return (calls + assignments).filter { it.containingMethodStartOffset != null }
}

private fun pathsOf(templatePathSetters: List<ScannedTemplatePathSetter>): List<String> =
    templatePathSetters.flatMap { it.values }.distinct()

/**
 * A layout name a file gives, with the reference to index for it once its plugin prefix is read.
 */
private class LayoutName(val name: String, val reference: (pluginPrefix: String?) -> ViewReferenceData)

/**
 * The view references of one file, by the key of the template each one names.
 */
private class SourceFileReferences(
    private val projectDir: VirtualFile,
    private val settings: Settings,
    private val psiFile: PsiFile,
    private val isController: Boolean,
    private val conventions: ViewConventions,
    private val templatePathsByMethod: Map<Int?, List<ScannedTemplatePathSetter>>,
) {
    val byTemplateKey = mutableMapOf<String, List<ViewReferenceData>>()

    private val file = psiFile.virtualFile
    private val plugin = conventions.pluginOf(settings, file, projectDir)

    // Layout names are relative to the layout directory, whatever file names them:
    fun indexLayoutReferences(scan: ScannedReferences) {
        if (rendersWithoutLayout()) {
            return
        }
        for (conventions in ViewConventions.layoutConventionsOf(settings, file, isController)) {
            val layoutDir = conventions.layoutDir ?: continue
            for (layout in layoutNamesOf(scan, conventions)) {
                val (layoutName, pluginPrefix) = conventions.resolveName(settings, layout.name)
                if (layoutName.isEmpty() || layoutName.startsWith("/")) {
                    continue
                }
                val key = resolveTemplateKey("$layoutDir/$layoutName") ?: continue
                add(key, layout.reference(pluginPrefix))
            }
        }
    }

    // The layout names the file gives where [conventions] read them:
    private fun layoutNamesOf(scan: ScannedReferences, conventions: ViewConventions): List<LayoutName> {
        fun namesOf(values: List<String>, methodName: String, kind: ViewReferenceKind, offset: Int) =
            values.map { name -> LayoutName(name) { ViewReferenceData(methodName, kind, offset, it) } }

        val setterCalls = scan.viewBuilderCalls.filter { it.methodName in conventions.layoutSetters }
        val viewCalls = if (isController) {
            emptyList()
        } else {
            scan.viewLayoutCalls.filter { it.methodName in conventions.layoutSetters }
        }
        val readsAssignments = !isController || conventions.readsLayoutProperty
        val assignments = if (readsAssignments) scan.layoutAssignments else emptyList()
        val classes = if (isController && conventions.readsLayoutProperty) {
            PsiTreeUtil.findChildrenOfType(psiFile, PhpClass::class.java)
        } else {
            emptyList()
        }
        return scan.renderCalls.flatMap {
            namesOf(it.secondParameterValues, it.methodName, ViewReferenceKind.METHOD_REFERENCE, it.offset)
        } + setterCalls.flatMap {
            namesOf(it.parameterValues, it.methodName, ViewReferenceKind.VIEW_BUILDER, it.methodNameOffset)
        } + viewCalls.flatMap {
            namesOf(it.firstParameterValues, it.methodName, ViewReferenceKind.METHOD_REFERENCE, it.offset)
        } + assignments.flatMap {
            namesOf(it.assignedValues, it.fieldName, ViewReferenceKind.FIELD_ASSIGNMENT, it.offset)
        } + classes.mapNotNull { it.findOwnFieldByName("layout", false) }.flatMap {
            val name = it.defaultValue?.node?.stringLiteralValue()
            namesOf(listOfNotNull(name), "layout", ViewReferenceKind.FIELD, it.textOffset)
        }
    }

    // A cell turns the layout off, so a layout named in its class names nothing, and neither does
    // one named in its template, except where the template can turn it back on:
    private fun rendersWithoutLayout(): Boolean {
        if (settings.cakeThreeOrLaterEnabled && isCakeCellFile(file)) {
            return true
        }
        val viewFile = viewFileOf(settings, file) ?: return false
        return viewFile.conventions.isCellKey(viewFile.templateKey) && !viewFile.conventions.cellTemplatesNameLayouts
    }

    fun indexRenderCalls(renderCalls: List<ScannedMethodCall>) {
        if (renderCalls.isEmpty()) {
            return
        }

        val defaultPath = defaultPathOfSourceFile(projectDir, file)
            ?: return

        val isViewFile = viewFileOf(settings, file) != null
        for (renderCall in renderCalls) {
            // render() renders at once, so a path set after it does not apply to it:
            val paths = pathsOf(templatePathsByMethod[renderCall.containingMethodStartOffset].orEmpty()
                .filter { setter -> setter.offset < renderCall.offset })
            val context = templateContextOf(defaultPath, paths)
            for (name in renderCall.firstParameterValues) {
                if (isViewFile && addRelativeRender(renderCall, name)) {
                    continue
                }
                for (anchoredKey in templateKeysOf(settings, name, context)) {
                    add(anchoredKey.key, ViewReferenceData(
                        methodName = renderCall.methodName,
                        kind = ViewReferenceKind.METHOD_REFERENCE,
                        offset = renderCall.offset,
                        pluginPrefix = anchoredKey.plugin,
                    ))
                }
            }
        }
    }

    // Adds a view file's render() of the relative name [name], or returns false for any other name:
    private fun addRelativeRender(renderCall: ScannedMethodCall, name: String): Boolean {
        val (path, plugin) = conventions.resolveName(settings, name)
        if (path.startsWith("/") || conventions.dotRootedPath(path) != null) {
            return false
        }
        val end = endOfRelativeName(inflectedTemplateName(path))
        if (end.isNotEmpty()) {
            add(relativeRenderKey(end), ViewReferenceData(
                methodName = renderCall.methodName,
                kind = ViewReferenceKind.METHOD_REFERENCE,
                offset = renderCall.offset,
                pluginPrefix = plugin,
                relativeName = name,
            ))
        }
        return true
    }

    // A view file's context has no controller name:
    private fun templateContextOf(defaultPath: String, paths: List<String>) =
        TemplateContext(
            conventions = conventions,
            plugin = plugin,
            templatePaths = paths,
            defaultPath = defaultPath,
            controllerName = controllerPathOfControllerFile(file)?.name,
        )

    fun indexElementCalls(elementCalls: List<ScannedMethodCall>) {
        if (elementCalls.isEmpty()) {
            return
        }

        val templatesDir = templatesDirOfViewFile(settings, file) ?: return
        val directory = templatesDir.conventions.elementDir + "/"
        val sourceConventions = ViewConventions.ofSourceFile(settings, file, isController)

        for (elementCall in elementCalls) {
            for (parameterText in elementCall.firstParameterValues) {
                val (name, plugin) = sourceConventions?.resolveName(settings, parameterText)
                    ?: ViewName(parameterText, null)
                if (name.isEmpty()) {
                    continue
                }
                val key = resolveTemplateKey(templateKeyOfName(directory, name)) ?: continue
                add(key, ViewReferenceData(
                    methodName = elementCall.methodName,
                    kind = ViewReferenceKind.METHOD_REFERENCE,
                    offset = elementCall.offset,
                    pluginPrefix = plugin,
                ))
            }
        }
    }

    fun indexViewFieldAssignments(fieldAssignments: List<ScannedFieldAssignment>) {
        if (fieldAssignments.isEmpty()) {
            return
        }

        val defaultPath = defaultPathOfSourceFile(projectDir, file)
            ?: return

        for (assignment in fieldAssignments) {
            // The template is rendered after the action, so every path in the method applies to it:
            val paths = pathsOf(templatePathsByMethod[assignment.containingMethodStartOffset].orEmpty())
            val context = templateContextOf(defaultPath, paths)
            for (assignedValue in assignment.assignedValues) {
                for (anchoredKey in templateKeysOf(settings, assignedValue, context)) {
                    add(anchoredKey.key, ViewReferenceData(
                        methodName = assignment.fieldName,
                        kind = ViewReferenceKind.FIELD_ASSIGNMENT,
                        offset = assignment.offset,
                        pluginPrefix = anchoredKey.plugin,
                    ))
                }
            }
        }
    }

    fun indexViewBuilderCalls(builderCalls: List<ScannedViewBuilderCall>) {
        if (builderCalls.isEmpty()) {
            return
        }

        val defaultPath = defaultPathOfSourceFile(projectDir, file)
            ?: return

        fun addCall(call: ScannedViewBuilderCall, path: String, plugin: String? = null) {
            if (path.isEmpty() || path == "/") {
                return
            }
            add(templateKeyOfName(defaultPath, path), ViewReferenceData(
                methodName = call.methodName,
                kind = ViewReferenceKind.VIEW_BUILDER,
                offset = call.offset,
                pluginPrefix = plugin,
                containingMethod = call.containingMethodName,
            ))
        }

        // The builder renders the last path and the last template it was given, whichever
        // came first, so every path in the method applies to every template in it:
        for (call in builderCalls.filter { it.methodName == "setTemplate" }) {
            val paths = pathsOf(templatePathsByMethod[call.containingMethodStartOffset].orEmpty())
            val context = templateContextOf(defaultPath, paths)
            for (name in call.parameterValues) {
                templateKeysOf(settings, name, context).forEach { anchoredKey ->
                    addCall(call, "/" + anchoredKey.key, anchoredKey.plugin)
                }
            }
        }
    }

    // An action that renders by default may end up with its own name under the path:
    fun indexActionsUnderTemplatePaths(
        templatePathSetters: List<ScannedTemplatePathSetter>,
        renderingMethods: List<MethodDeclaration>,
    ) {
        val renderingMethodOffsets = renderingMethods.map { it.offset }.toSet()
        for (setter in templatePathSetters) {
            val methodName = setter.containingMethodName ?: continue
            if (setter.containingMethodStartOffset !in renderingMethodOffsets) {
                continue
            }
            for (path in setter.values) {
                val key = resolveTemplateKey(joinTemplateKey(path, methodName.camelCaseToUnderscore())) ?: continue
                add(key, ViewReferenceData(
                    methodName = setter.name,
                    kind = ViewReferenceKind.TEMPLATE_PATH,
                    offset = setter.offset,
                    containingMethod = methodName,
                ))
            }
        }
    }

    fun indexCellReferences(cellReferences: List<ScannedCellReference>) {
        if (cellReferences.isEmpty()) {
            return
        }

        val cellDirName = cellDirNameOfSourceFile(projectDir, file)

        for (reference in cellReferences) {
            for (cellString in reference.cellNames) {
                val cellName = parseCellName(cellString) ?: continue
                val templates = reference.templates?.map { renderedTemplateName(settings, it) }
                    ?: listOf(cellName.actionOrDefault.camelCaseToUnderscore())
                for (template in templates) {
                    if (template.isEmpty() || template.startsWith("/")) {
                        continue
                    }
                    val key = resolveTemplateKey("${cellDirName}/${cellName.name}/${template}") ?: continue
                    add(key, ViewReferenceData(
                        methodName = reference.methodName,
                        kind = ViewReferenceKind.CELL_RENDER,
                        offset = reference.offset,
                        pluginPrefix = cellName.plugin,
                    ))
                }
            }
        }
    }

    fun indexImplicitRender(methods: List<MethodDeclaration>) {
        // todo check for $this->autoRender = false
        if (methods.isEmpty()) {
            return
        }

        val defaultPath = defaultPathOfSourceFile(projectDir, file)
            ?: return

        methods.forEach { method ->
            add(templateKeyOfAction(defaultPath, method.name), ViewReferenceData(
                methodName = method.name,
                kind = ViewReferenceKind.METHOD,
                offset = method.offset,
                pluginPrefix = null,
            ))
        }
    }

    private fun add(templateKey: String, data: ViewReferenceData) {
        byTemplateKey[templateKey] = byTemplateKey.getOrDefault(templateKey, emptyList()) + data
    }
}
