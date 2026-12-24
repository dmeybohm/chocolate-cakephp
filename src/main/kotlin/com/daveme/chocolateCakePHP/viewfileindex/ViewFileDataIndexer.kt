package com.daveme.chocolateCakePHP.viewfileindex

import com.daveme.chocolateCakePHP.cake.TemplateContext
import com.daveme.chocolateCakePHP.cake.ViewConventions
import com.daveme.chocolateCakePHP.cake.actionOwnerKindOf
import com.daveme.chocolateCakePHP.cake.camelCaseToUnderscore
import com.daveme.chocolateCakePHP.cake.cellDirNameFromSourceFile
import com.daveme.chocolateCakePHP.cake.controllerPathFromControllerFile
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
import com.daveme.chocolateCakePHP.cake.templatesDirectoryOfViewFile
import com.daveme.chocolateCakePHP.cake.viewFileOf
import com.daveme.chocolateCakePHP.core.ScopeAssignments
import com.daveme.chocolateCakePHP.core.Settings
import com.daveme.chocolateCakePHP.core.stringLiteralValue
import com.intellij.openapi.project.Project
import com.intellij.openapi.project.guessProjectDir
import com.intellij.openapi.vfs.VirtualFile
import com.intellij.psi.PsiFile
import com.intellij.psi.util.PsiTreeUtil
import com.intellij.util.indexing.DataIndexer
import com.intellij.util.indexing.FileContent
import com.jetbrains.php.lang.psi.elements.PhpClass

/**
 * How the view names in one file resolve, by the conventions of its CakePHP version.
 */
class ReferencePluginContext(val conventions: ViewConventions, private val settings: Settings) {

    /**
     * A view name without its plugin prefix, and the plugin the prefix names.
     */
    fun split(name: String): Pair<String, String?> = conventions.resolveName(name, settings)
}

private fun referencePluginContext(
    project: Project,
    settings: Settings,
    file: VirtualFile,
    isController: Boolean
): ReferencePluginContext? =
    ViewConventions.ofSourceFile(project, settings, file, isController)?.let { ReferencePluginContext(it, settings) }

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
        val ctx = ScopeAssignments()
        val renderCalls = findMethodCallsByName(rootNode, "render", ctx)
            .filter { it.receiverText == "this" }
        val elementCalls = findMethodCallsByName(rootNode, "element", ctx)
            .filter { it.receiverText == "this" && it.firstParameterValues.isNotEmpty() }
        val viewLayoutCalls = if (!inputData.contentAsText.contains("layout", ignoreCase = true)) {
            emptyList()
        } else {
            listOf("setLayout", "layout").flatMap { name ->
                findMethodCallsByName(rootNode, name, ctx)
                    .filter { it.receiverText == "this" && it.firstParameterValues.isNotEmpty() }
                    .map { it.copy(methodName = name) }
            }
        }
        val viewFieldAssignments = findFieldAssignments(rootNode, "view", ctx)
            .filter { it.receiverText == "this" && it.assignedValues.isNotEmpty() }
        val layoutAssignments = findFieldAssignments(rootNode, "layout", ctx)
            .filter { it.receiverText == "this" && it.assignedValues.isNotEmpty() }

        val viewBuilderCalls = if (!inputData.contentAsText.contains("viewBuilder", ignoreCase = true)) {
            emptyList()
        } else {
            findViewBuilderCalls(rootNode, ctx)
                .filter { it.parameterValues.isNotEmpty() }
        }

        val cellReferences = if (!settings.cakeThreeOrLaterEnabled ||
            !inputData.contentAsText.contains("cell", ignoreCase = true)
        ) {
            emptyList()
        } else {
            findCellReferences(rootNode, ctx)
        }

        val actionOwnerKind = actionOwnerKindOf(settings, virtualFile)
        val isController = actionOwnerKind != null
        if (
            renderCalls.isEmpty() &&
            elementCalls.isEmpty() &&
            viewFieldAssignments.isEmpty() &&
            layoutAssignments.isEmpty() &&
            viewLayoutCalls.isEmpty() &&
            viewBuilderCalls.isEmpty() &&
            cellReferences.isEmpty() &&
            !isController
        ) {
            return mutableMapOf()
        }

        val methods = if (actionOwnerKind == null) {
            emptyList()
        } else {
            findMethodDeclarations(rootNode)
            .filter { it.isPublic && isActionName(it.name, actionOwnerKind) }
        }

        val renderingConventions = ViewConventions.ofRenderingFile(project, settings, virtualFile)
        val viewPathAssignments = if (
            !renderingConventions.readsViewPathProperty || !inputData.contentAsText.contains("viewPath")
        ) {
            emptyList()
        } else {
            findFieldAssignments(rootNode, "viewPath", ctx)
                .filter { it.fieldName == "viewPath" }
        }
        val templatePathSetters = templatePathSettersOf(viewBuilderCalls, viewPathAssignments)

        val references = SourceFileReferences(
            project, projectDir, settings, psiFile, isController, renderingConventions,
            templatePathSetters.groupBy { it.containingMethodStartOffset }
        )
        references.indexLayoutReferences(renderCalls, layoutAssignments, viewLayoutCalls, viewBuilderCalls)
        references.indexRenderCalls(renderCalls)
        references.indexElementCalls(elementCalls)
        references.indexViewFieldAssignments(viewFieldAssignments)
        references.indexViewBuilderCalls(viewBuilderCalls)
        references.indexActionsUnderTemplatePaths(templatePathSetters, methods)
        references.indexCellReferences(cellReferences)

        if (isController) {
            references.indexImplicitRender(methods)
        }

        return references.byTemplateKey
    }
}

private fun templatePathSettersOf(
    builderCalls: List<ViewBuilderCallInfo>,
    viewPathAssignments: List<FieldAssignmentInfo>
): List<TemplatePathSetterInfo> {
    val calls = builderCalls.filter { it.methodName in templatePathSetterMethods }.map {
        TemplatePathSetterInfo(
            it.methodName,
            it.parameterValues,
            it.offset,
            it.containingMethodStartOffset,
            it.containingMethodName,
        )
    }
    val assignments = viewPathAssignments.map {
        TemplatePathSetterInfo(
            it.fieldName,
            it.assignedValues,
            it.offset,
            it.containingMethodStartOffset,
            it.containingMethodName,
        )
    }
    return (calls + assignments).filter { it.containingMethodStartOffset >= 0 }
}

private fun pathsOf(templatePathSetters: List<TemplatePathSetterInfo>): List<String> =
    templatePathSetters.flatMap { it.values }.distinct()

/**
 * The view references of one file, by the key of the template each one names.
 */
private class SourceFileReferences(
    private val project: Project,
    private val projectDir: VirtualFile,
    private val settings: Settings,
    private val psiFile: PsiFile,
    private val isController: Boolean,
    private val conventions: ViewConventions,
    private val templatePathsByMethod: Map<Int, List<TemplatePathSetterInfo>>,
) {
    val byTemplateKey = mutableMapOf<String, List<ViewReferenceData>>()

    private val file = psiFile.virtualFile
    private val plugin = conventions.pluginOf(file, projectDir, settings)

    // Layout names are relative to the layout directory, whatever file names them:
    fun indexLayoutReferences(
        renderCalls: List<MethodCallInfo>,
        layoutAssignments: List<FieldAssignmentInfo>,
        viewLayoutCalls: List<MethodCallInfo>,
        viewBuilderCalls: List<ViewBuilderCallInfo>
    ) {
        if (rendersWithoutLayout()) {
            return
        }
        for (conventions in ViewConventions.layoutConventionsOf(project, settings, file, isController)) {
            val layoutDirectory = conventions.layoutDirectory ?: continue
            fun addLayout(name: String, data: (String?) -> ViewReferenceData) {
                val (layoutName, pluginPrefix) = conventions.resolveName(name, settings)
                if (layoutName.isNotEmpty() && !layoutName.startsWith("/")) {
                    val key = resolveTemplateKey("$layoutDirectory/$layoutName") ?: return
                    add(key, data(pluginPrefix))
                }
            }
            for (call in renderCalls) {
                for (name in call.secondParameterValues) {
                    addLayout(name) {
                        ViewReferenceData(call.methodName, ViewReferenceKind.METHOD_REFERENCE, call.offset, it)
                    }
                }
            }
            for (call in viewBuilderCalls.filter { it.methodName in conventions.layoutSetters }) {
                for (name in call.parameterValues) {
                    addLayout(name) {
                        ViewReferenceData(call.methodName, ViewReferenceKind.VIEW_BUILDER, call.methodNameOffset, it)
                    }
                }
            }
            if (!isController) {
                for (call in viewLayoutCalls.filter { it.methodName in conventions.layoutSetters }) {
                    for (name in call.firstParameterValues) {
                        addLayout(name) {
                            ViewReferenceData(call.methodName, ViewReferenceKind.METHOD_REFERENCE, call.offset, it)
                        }
                    }
                }
            }
            if (isController && !conventions.readsLayoutProperty) {
                continue
            }
            for (assignment in layoutAssignments) {
                for (name in assignment.assignedValues) {
                    addLayout(name) {
                        ViewReferenceData(
                            assignment.fieldName,
                            ViewReferenceKind.FIELD_ASSIGNMENT,
                            assignment.offset,
                            it,
                        )
                    }
                }
            }
            if (!isController) {
                continue
            }
            for (phpClass in PsiTreeUtil.findChildrenOfType(psiFile, PhpClass::class.java)) {
                val field = phpClass.findOwnFieldByName("layout", false) ?: continue
                val name = field.defaultValue?.node?.stringLiteralValue() ?: continue
                addLayout(name) { ViewReferenceData("layout", ViewReferenceKind.FIELD, field.textOffset, it) }
            }
        }
    }

    // A cell turns the layout off, so a layout named in its class names nothing, and neither does
    // one named in its template, except where the template can turn it back on:
    private fun rendersWithoutLayout(): Boolean {
        if (settings.cakeThreeOrLaterEnabled && isCakeCellFile(file)) {
            return true
        }
        val viewFile = viewFileOf(project, settings, file) ?: return false
        return viewFile.conventions.isCellKey(viewFile.templateKey) && !viewFile.conventions.cellTemplatesNameLayouts
    }

    fun indexRenderCalls(renderCalls: List<MethodCallInfo>) {
        if (renderCalls.isEmpty()) {
            return
        }

        val defaultPath = defaultPathOfSourceFile(projectDir, file)
            ?: return

        val isViewFile = viewFileOf(project, settings, file) != null
        for (renderCall in renderCalls) {
            // render() renders at once, so a path set after it does not apply to it:
            val paths = pathsOf(templatePathsByMethod[renderCall.containingMethodStartOffset].orEmpty()
                .filter { setter -> setter.offset < renderCall.offset })
            val context = templateContextOf(defaultPath, paths)
            for (name in renderCall.firstParameterValues) {
                if (isViewFile && addRelativeRender(renderCall, name)) {
                    continue
                }
                for (key in templateKeysOf(name, context, settings)) {
                    add(key.key, ViewReferenceData(
                        methodName = renderCall.methodName,
                        kind = ViewReferenceKind.METHOD_REFERENCE,
                        offset = renderCall.offset,
                        pluginPrefix = key.plugin
                    ))
                }
            }
        }
    }

    // Adds a view file's render() of the relative name [name], or returns false for any other name:
    private fun addRelativeRender(renderCall: MethodCallInfo, name: String): Boolean {
        val (path, plugin) = conventions.resolveName(name, settings)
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
                relativeName = name
            ))
        }
        return true
    }

    // A view file's context has no controller name:
    private fun templateContextOf(defaultPath: String, paths: List<String>) =
        TemplateContext(conventions = conventions, plugin = plugin, templatePaths = paths, defaultPath = defaultPath,
            controllerName = controllerPathFromControllerFile(file)?.name)

    fun indexElementCalls(elementCalls: List<MethodCallInfo>) {
        if (elementCalls.isEmpty()) {
            return
        }

        val templatesDir = templatesDirectoryOfViewFile(project, settings, file) ?: return
        val directory = templatesDir.conventions.elementDirectory + "/"
        val pluginContext = referencePluginContext(project, settings, file, isController)

        for (elementCall in elementCalls) {
            for (parameterText in elementCall.firstParameterValues) {
                val (name, plugin) = pluginContext?.split(parameterText) ?: (parameterText to null)
                if (name.isEmpty()) {
                    continue
                }
                val key = resolveTemplateKey(templateKeyOfName(directory, name)) ?: continue
                add(key, ViewReferenceData(
                    methodName = elementCall.methodName,
                    kind = ViewReferenceKind.METHOD_REFERENCE,
                    offset = elementCall.offset,
                    pluginPrefix = plugin
                ))
            }
        }
    }

    fun indexViewFieldAssignments(fieldAssignments: List<FieldAssignmentInfo>) {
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
                for (key in templateKeysOf(assignedValue, context, settings)) {
                    add(key.key, ViewReferenceData(
                        methodName = assignment.fieldName,
                        kind = ViewReferenceKind.FIELD_ASSIGNMENT,
                        offset = assignment.offset,
                        pluginPrefix = key.plugin
                    ))
                }
            }
        }
    }

    fun indexViewBuilderCalls(builderCalls: List<ViewBuilderCallInfo>) {
        if (builderCalls.isEmpty()) {
            return
        }

        val defaultPath = defaultPathOfSourceFile(projectDir, file)
            ?: return

        fun addCall(call: ViewBuilderCallInfo, path: String, plugin: String? = null) {
            if (path.isEmpty() || path == "/") {
                return
            }
            add(templateKeyOfName(defaultPath, path), ViewReferenceData(
                methodName = call.methodName,
                kind = ViewReferenceKind.VIEW_BUILDER,
                offset = call.offset,
                pluginPrefix = plugin,
                containingMethod = call.containingMethodName
            ))
        }

        // The builder renders the last path and the last template it was given, whichever
        // came first, so every path in the method applies to every template in it:
        for (call in builderCalls.filter { it.methodName == "setTemplate" }) {
            val paths = pathsOf(templatePathsByMethod[call.containingMethodStartOffset].orEmpty())
            val context = templateContextOf(defaultPath, paths)
            for (name in call.parameterValues) {
                templateKeysOf(name, context, settings).forEach { addCall(call, "/" + it.key, it.plugin) }
            }
        }
    }

    // An action that renders by default may end up with its own name under the path:
    fun indexActionsUnderTemplatePaths(
        templatePathSetters: List<TemplatePathSetterInfo>,
        renderingMethods: List<MethodInfo>,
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
                    containingMethod = methodName
                ))
            }
        }
    }

    fun indexCellReferences(cellReferences: List<CellReferenceInfo>) {
        if (cellReferences.isEmpty()) {
            return
        }

        val cellDirName = cellDirNameFromSourceFile(projectDir, file)

        for (reference in cellReferences) {
            for (cellString in reference.cellNames) {
                val cellName = parseCellName(cellString) ?: continue
                val templates = reference.templates?.map { renderedTemplateName(it, settings) }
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
                        pluginPrefix = cellName.plugin
                    ))
                }
            }
        }
    }

    fun indexImplicitRender(methods: List<MethodInfo>) {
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
                pluginPrefix = null
            ))
        }
    }

    private fun add(templateKey: String, data: ViewReferenceData) {
        byTemplateKey[templateKey] = byTemplateKey.getOrDefault(templateKey, emptyList()) + data
    }
}
