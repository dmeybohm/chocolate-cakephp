package com.daveme.chocolateCakePHP.view.template.index

import com.daveme.chocolateCakePHP.*
import com.daveme.chocolateCakePHP.Settings
import com.daveme.chocolateCakePHP.cake.TemplateContext
import com.daveme.chocolateCakePHP.cake.TemplateDirStructure
import com.daveme.chocolateCakePHP.cake.TemplatesDir
import com.daveme.chocolateCakePHP.cake.actionOwnerKindOf
import com.daveme.chocolateCakePHP.cake.camelCaseToUnderscore
import com.daveme.chocolateCakePHP.cake.cellDirNameFromSourceFile
import com.daveme.chocolateCakePHP.cake.controllerPathFromControllerFile
import com.daveme.chocolateCakePHP.cake.inflectedTemplateName
import com.daveme.chocolateCakePHP.cake.isActionName
import com.daveme.chocolateCakePHP.cake.isCakeCellFile
import com.daveme.chocolateCakePHP.cake.joinViewPath
import com.daveme.chocolateCakePHP.cake.parseCellName
import com.daveme.chocolateCakePHP.cake.renderedTemplateName
import com.daveme.chocolateCakePHP.cake.resolveViewPath
import com.daveme.chocolateCakePHP.cake.templateNamesUnderPaths
import com.daveme.chocolateCakePHP.php.TemplateNameContext
import com.daveme.chocolateCakePHP.view.template.templatePathSetterMethods
import com.daveme.chocolateCakePHP.cake.templatesDirectoryOfViewFile
import com.daveme.chocolateCakePHP.php.stringLiteralValue
import com.daveme.chocolateCakePHP.view.template.endOfRelativeName
import com.daveme.chocolateCakePHP.view.template.templateKeysOf
import com.daveme.chocolateCakePHP.view.template.viewFileOf
import com.intellij.openapi.project.Project
import com.intellij.psi.util.PsiTreeUtil
import com.jetbrains.php.lang.psi.elements.PhpClass
import com.intellij.openapi.project.guessProjectDir
import com.intellij.openapi.vfs.VirtualFile
import com.intellij.openapi.diagnostic.thisLogger
import com.intellij.psi.PsiFile
import com.intellij.util.indexing.DataIndexer
import com.intellij.util.indexing.FileContent

/**
 * How the view names in one file resolve, by the conventions of its template directory structure.
 */
class ReferencePluginContext(val structure: TemplateDirStructure, private val settings: Settings) {

    /**
     * A view name without its plugin prefix, and the plugin the prefix names.
     */
    fun split(name: String): Pair<String, String?> = structure.resolveName(name, settings)
}

private fun referencePluginContext(
    project: Project,
    settings: Settings,
    file: VirtualFile,
    isController: Boolean
): ReferencePluginContext? =
    TemplateDirStructure.ofSourceFile(project, settings, file, isController)?.let { ReferencePluginContext(it, settings) }

object ViewFileDataIndexer : DataIndexer<String, List<ViewReferenceData>, FileContent> {
    val logger = this.thisLogger()

    override fun map(inputData: FileContent): MutableMap<String, List<ViewReferenceData>> {
        val result = mutableMapOf<String, List<ViewReferenceData>>()
        val psiFile = inputData.psiFile
        val project = psiFile.project
        val projectDir = project.guessProjectDir() ?: return result
        val settings = Settings.getInstance(project)

        if (!settings.enabled) {
            return result
        }

        val virtualFile = psiFile.virtualFile
        if (virtualFile.nameWithoutExtension.endsWith("Test")) {
            return result
        }

        // Use AST traversal instead of PSI for method calls
        val rootNode = psiFile.node ?: return result
        val ctx = TemplateNameContext()
        val astRenderCalls = findMethodCallsByName(rootNode, "render", ctx)
            .filter { it.receiverText == "this" }
        val astElementCalls = findMethodCallsByName(rootNode, "element", ctx)
            .filter { it.receiverText == "this" && it.firstParameterValues.isNotEmpty() }
        val astViewLayoutCalls = if (!inputData.contentAsText.contains("layout", ignoreCase = true)) {
            emptyList()
        } else {
            listOf("setLayout", "layout").flatMap { name ->
                findMethodCallsByName(rootNode, name, ctx)
                    .filter { it.receiverText == "this" && it.firstParameterValues.isNotEmpty() }
                    .map { it.copy(methodName = name) }
            }
        }
        val astViewFieldAssignments = findFieldAssignments(rootNode, "view", ctx)
            .filter { it.receiverText == "this" && it.assignedValues.isNotEmpty() }
        val astLayoutAssignments = findFieldAssignments(rootNode, "layout", ctx)
            .filter { it.receiverText == "this" && it.assignedValues.isNotEmpty() }

        // Early bailout: Quick text scan before AST traversal for viewBuilder calls
        val astViewBuilderCalls = if (!inputData.contentAsText.contains("viewBuilder", ignoreCase = true)) {
            // Skip viewBuilder parsing entirely
            emptyList()
        } else {
            findViewBuilderCalls(rootNode, ctx)
                .filter { it.parameterValues.isNotEmpty() }
        }

        val astCellReferences = if (!settings.cakeThreeOrLaterEnabled || !inputData.contentAsText.contains("cell", ignoreCase = true)) {
            emptyList()
        } else {
            findCellReferences(rootNode, ctx)
        }

        val actionOwnerKind = actionOwnerKindOf(settings, virtualFile)
        val isController = actionOwnerKind != null
        if (
            astRenderCalls.isEmpty() &&
            astElementCalls.isEmpty() &&
            astViewFieldAssignments.isEmpty() &&
            astLayoutAssignments.isEmpty() &&
            astViewLayoutCalls.isEmpty() &&
            astViewBuilderCalls.isEmpty() &&
            astCellReferences.isEmpty() &&
            !isController
        ) {
            return result
        }

        val pluginContext = referencePluginContext(project, settings, virtualFile, isController)
        if (!rendersWithoutLayout(project, settings, virtualFile)) {
            for (structure in TemplateDirStructure.layoutStructuresOf(project, settings, virtualFile, isController)) {
                indexLayoutReferences(result, psiFile, astRenderCalls, astLayoutAssignments, astViewLayoutCalls,
                    astViewBuilderCalls, isController, structure, settings)
            }
        }
        // Use AST traversal instead of PSI for method declarations
        val astMethods = if (actionOwnerKind == null) emptyList() else findMethodDeclarations(rootNode)
            .filter { it.isPublic && isActionName(it.name, actionOwnerKind) }

        val renderingStructure = TemplateDirStructure.ofRenderingFile(project, settings, virtualFile)
        val astViewPathAssignments = if (
            !renderingStructure.readsViewPathProperty || !inputData.contentAsText.contains("viewPath")
        ) {
            emptyList()
        } else {
            findFieldAssignments(rootNode, "viewPath", ctx)
                .filter { it.fieldName == "viewPath" }
        }
        val templatePathSetters = templatePathSettersOf(astViewBuilderCalls, astViewPathAssignments)
        val templatePathsByMethod = templatePathSetters.groupBy { it.containingMethodStartOffset }
        val plugin = renderingStructure.pluginOf(virtualFile, projectDir, settings)

        indexRenderCalls(result, project, projectDir, astRenderCalls, virtualFile, renderingStructure, plugin, templatePathsByMethod, settings)
        indexElementCalls(result, astElementCalls, templatesDirectoryOfViewFile(project, settings, virtualFile), pluginContext, settings)
        indexViewFieldAssignments(result, projectDir, astViewFieldAssignments, virtualFile, renderingStructure, plugin, templatePathsByMethod, settings)
        indexViewBuilderCalls(result, projectDir, astViewBuilderCalls, virtualFile, renderingStructure, plugin, templatePathsByMethod, settings)
        indexActionsUnderTemplatePaths(result, templatePathSetters, astMethods)
        indexCellReferences(result, projectDir, astCellReferences, virtualFile, settings)

        if (isController) {
            indexImplicitRender(result, projectDir, astMethods, virtualFile)
        }

        return result
    }

    private fun indexRenderCalls(
        result: MutableMap<String, List<ViewReferenceData>>,
        project: Project,
        projectDir: VirtualFile,
        renderCalls: List<MethodCallInfo>,
        virtualFile: VirtualFile,
        structure: TemplateDirStructure,
        plugin: String?,
        templatePathsByMethod: Map<Int, List<TemplatePathSetterInfo>>,
        settings: Settings
    ) {
        if (renderCalls.isEmpty()) {
            return
        }

        val viewPathPrefix = viewPathPrefixFromSourceFile(projectDir, virtualFile)
            ?: return

        val isViewFile = viewFileOf(project, settings, virtualFile) != null
        for (renderCall in renderCalls) {
            // render() renders at once, so a path set after it does not apply to it:
            val paths = pathsOf(templatePathsByMethod[renderCall.containingMethodStartOffset].orEmpty()
                .filter { setter -> setter.offset < renderCall.offset })
            val context = templateContextOf(virtualFile, structure, plugin, viewPathPrefix, paths)
            for (name in renderCall.firstParameterValues) {
                if (isViewFile && addRelativeRender(result, renderCall, name, structure, settings)) {
                    continue
                }
                for (key in templateKeysOf(name, context, settings)) {
                    addViewReference(result, key.key, ViewReferenceData(
                        methodName = renderCall.methodName,
                        elementType = ElementType.METHOD_REFERENCE,
                        offset = renderCall.offset,
                        pluginPrefix = key.plugin
                    ))
                }
            }
        }
    }

    // Adds a view file's render() of the relative name [name], or returns false for any other name:
    private fun addRelativeRender(
        result: MutableMap<String, List<ViewReferenceData>>,
        renderCall: MethodCallInfo,
        name: String,
        structure: TemplateDirStructure,
        settings: Settings
    ): Boolean {
        val (path, plugin) = structure.resolveName(name, settings)
        if (path.startsWith("/") || structure.dotRootedPath(path) != null) {
            return false
        }
        val end = endOfRelativeName(inflectedTemplateName(path))
        if (end.isNotEmpty()) {
            addViewReference(result, relativeRenderKey(end), ViewReferenceData(
                methodName = renderCall.methodName,
                elementType = ElementType.METHOD_REFERENCE,
                offset = renderCall.offset,
                pluginPrefix = plugin,
                relativeName = name
            ))
        }
        return true
    }

    // A view file's context has no controller name:
    private fun templateContextOf(
        file: VirtualFile,
        structure: TemplateDirStructure,
        plugin: String?,
        viewPathPrefix: ViewPathPrefix,
        paths: List<String>,
    ) =
        TemplateContext(structure = structure, plugin = plugin, templatePaths = paths, defaultPath = viewPathPrefix.prefix,
            controllerName = controllerPathFromControllerFile(file)?.name)

    private fun templatePathSettersOf(
        builderCalls: List<ViewBuilderCallInfo>,
        viewPathAssignments: List<FieldAssignmentInfo>
    ): List<TemplatePathSetterInfo> {
        val calls = builderCalls.filter { it.methodName in templatePathSetterMethods }.map {
            TemplatePathSetterInfo(it.methodName, it.parameterValues, it.offset, it.containingMethodStartOffset, it.containingMethodName)
        }
        val assignments = viewPathAssignments.map {
            TemplatePathSetterInfo(it.fieldName, it.assignedValues, it.offset, it.containingMethodStartOffset, it.containingMethodName)
        }
        return (calls + assignments).filter { it.containingMethodStartOffset >= 0 }
    }

    private fun pathsOf(templatePathSetters: List<TemplatePathSetterInfo>): List<String> =
        templatePathSetters.flatMap { it.values }.distinct()

    private fun indexElementCalls(
        result: MutableMap<String, List<ViewReferenceData>>,
        elementCalls: List<MethodCallInfo>,
        templatesDir: TemplatesDir?,
        pluginContext: ReferencePluginContext?,
        settings: Settings
    ) {
        if (elementCalls.isEmpty() || templatesDir == null) {
            return
        }

        setViewPath(elementCalls, elementPathPrefix(templatesDir), result, pluginContext, settings, fileName = { it })
    }

    private fun indexViewFieldAssignments(
        result: MutableMap<String, List<ViewReferenceData>>,
        projectDir: VirtualFile,
        fieldAssignments: List<FieldAssignmentInfo>,
        virtualFile: VirtualFile,
        structure: TemplateDirStructure,
        plugin: String?,
        templatePathsByMethod: Map<Int, List<TemplatePathSetterInfo>>,
        settings: Settings
    ) {
        if (fieldAssignments.isEmpty()) {
            return
        }

        val viewPathPrefix = viewPathPrefixFromSourceFile(projectDir, virtualFile)
            ?: return

        for (assignment in fieldAssignments) {
            // The template is rendered after the action, so every path in the method applies to it:
            val paths = pathsOf(templatePathsByMethod[assignment.containingMethodStartOffset].orEmpty())
            val context = templateContextOf(virtualFile, structure, plugin, viewPathPrefix, paths)
            for (assignedValue in assignment.assignedValues) {
                for (key in templateKeysOf(assignedValue, context, settings)) {
                    addViewReference(result, key.key, ViewReferenceData(
                        methodName = assignment.fieldName,
                        elementType = ElementType.FIELD_ASSIGNMENT,
                        offset = assignment.offset,
                        pluginPrefix = key.plugin
                    ))
                }
            }
        }
    }

    private fun indexViewBuilderCalls(
        result: MutableMap<String, List<ViewReferenceData>>,
        projectDir: VirtualFile,
        builderCalls: List<ViewBuilderCallInfo>,
        virtualFile: VirtualFile,
        structure: TemplateDirStructure,
        plugin: String?,
        templatePathsByMethod: Map<Int, List<TemplatePathSetterInfo>>,
        settings: Settings
    ) {
        if (builderCalls.isEmpty()) {
            return
        }

        val viewPathPrefix = viewPathPrefixFromSourceFile(projectDir, virtualFile)
            ?: return

        fun add(call: ViewBuilderCallInfo, path: String, plugin: String? = null) {
            if (path.isEmpty() || path == "/") {
                return
            }
            addViewReference(result, fullExplicitViewPath(viewPathPrefix, RenderPath(path)), ViewReferenceData(
                methodName = call.methodName,
                elementType = ElementType.VIEW_BUILDER,
                offset = call.offset,
                pluginPrefix = plugin,
                containingMethod = call.containingMethodName
            ))
        }

        // The builder renders the last path and the last template it was given, whichever
        // came first, so every path in the method applies to every template in it:
        for (call in builderCalls.filter { it.methodName == "setTemplate" }) {
            val paths = pathsOf(templatePathsByMethod[call.containingMethodStartOffset].orEmpty())
            val context = templateContextOf(virtualFile, structure, plugin, viewPathPrefix, paths)
            for (name in call.parameterValues) {
                templateKeysOf(name, context, settings).forEach { add(call, "/" + it.key, it.plugin) }
            }
        }
    }

    // An action that renders by default may end up with its own name under the path:
    private fun indexActionsUnderTemplatePaths(
        result: MutableMap<String, List<ViewReferenceData>>,
        templatePathSetters: List<TemplatePathSetterInfo>,
        renderingMethods: List<MethodInfo>
    ) {
        val renderingMethodOffsets = renderingMethods.map { it.offset }.toSet()
        for (setter in templatePathSetters) {
            val methodName = setter.containingMethodName ?: continue
            if (setter.containingMethodStartOffset !in renderingMethodOffsets) {
                continue
            }
            for (path in setter.values) {
                val key = resolveViewPath(joinViewPath(path, methodName.camelCaseToUnderscore())) ?: continue
                addViewReference(result, key, ViewReferenceData(
                    methodName = setter.name,
                    elementType = ElementType.TEMPLATE_PATH,
                    offset = setter.offset,
                    containingMethod = methodName
                ))
            }
        }
    }

    private fun indexCellReferences(
        result: MutableMap<String, List<ViewReferenceData>>,
        projectDir: VirtualFile,
        cellReferences: List<CellReferenceInfo>,
        virtualFile: VirtualFile,
        settings: Settings
    ) {
        if (cellReferences.isEmpty()) {
            return
        }

        val cellDirName = cellDirNameFromSourceFile(projectDir, virtualFile)

        for (reference in cellReferences) {
            for (cellString in reference.cellNames) {
                val cellName = parseCellName(cellString) ?: continue
                val templates = reference.templates?.map { renderedTemplateName(it, settings) }
                    ?: listOf(cellName.actionOrDefault.camelCaseToUnderscore())
                for (template in templates) {
                    if (template.isEmpty() || template.startsWith("/")) {
                        continue
                    }
                    val key = resolveViewPath("${cellDirName}/${cellName.name}/${template}") ?: continue
                    addViewReference(result, key, ViewReferenceData(
                        methodName = reference.methodName,
                        elementType = ElementType.CELL_RENDER,
                        offset = reference.offset,
                        pluginPrefix = cellName.plugin
                    ))
                }
            }
        }
    }

    private fun indexImplicitRender(
        result: MutableMap<String, List<ViewReferenceData>>,
        projectDir: VirtualFile,
        methods: List<MethodInfo>,
        controllerFile: VirtualFile,
    ) {
        // todo check for $this->autoRender = false
        if (methods.isEmpty()) {
            return
        }

        val viewPathPrefix = viewPathPrefixFromSourceFile(projectDir, controllerFile)
            ?: return

        methods.forEach { method ->
            val fullViewPath = fullImplicitViewPath(
                viewPathPrefix,
                method.name
            )
            val oldList = result.getOrDefault(fullViewPath, emptyList())
            val newViewReferenceData = ViewReferenceData(
                methodName = method.name,
                elementType = ElementType.METHOD,
                offset = method.offset,
                pluginPrefix = null
            )
            val newList = oldList + listOf(newViewReferenceData)
            result[fullViewPath] = newList
        }
    }

    private fun setViewPath(
        methodCalls: List<MethodCallInfo>,
        viewPathPrefix: ViewPathPrefix,
        result: MutableMap<String, List<ViewReferenceData>>,
        pluginContext: ReferencePluginContext?,
        settings: Settings,
        fileName: (String) -> String,
        templatePaths: (MethodCallInfo) -> List<String> = { emptyList() }
    ) {
        for (methodCall in methodCalls) {
            val paths = templatePaths(methodCall)
            for (parameterText in methodCall.firstParameterValues) {
                val (path, plugin) = pluginContext?.split(parameterText) ?: (parameterText to null)
                val name = fileName(path)

                if (name.isEmpty()) {
                    continue
                }
                val contents = if (plugin != null)
                    listOf(RenderPath(name))
                else
                    templateNamesUnderPaths(name, paths).map { RenderPath(it) }
                for (content in contents) {
                    val key = resolveViewPath(fullExplicitViewPath(viewPathPrefix, content)) ?: continue
                    addViewReference(result, key, ViewReferenceData(
                        methodName = methodCall.methodName,
                        elementType = ElementType.METHOD_REFERENCE,
                        offset = methodCall.offset,
                        pluginPrefix = plugin
                    ))
                }
            }
        }
    }

    // A cell turns the layout off, so a layout named in its class names nothing, and neither does
    // one named in its template, except where the template can turn it back on:
    private fun rendersWithoutLayout(project: Project, settings: Settings, file: VirtualFile): Boolean {
        if (settings.cakeThreeOrLaterEnabled && isCakeCellFile(file)) {
            return true
        }
        val viewFile = viewFileOf(project, settings, file) ?: return false
        return viewFile.structure.isCellKey(viewFile.templateKey) && !viewFile.structure.cellTemplatesNameLayouts
    }

    // Layout names are relative to the layout directory, whatever file names them:
    private fun indexLayoutReferences(
        result: MutableMap<String, List<ViewReferenceData>>,
        psiFile: PsiFile,
        renderCalls: List<MethodCallInfo>,
        layoutAssignments: List<FieldAssignmentInfo>,
        viewLayoutCalls: List<MethodCallInfo>,
        viewBuilderCalls: List<ViewBuilderCallInfo>,
        isController: Boolean,
        structure: TemplateDirStructure,
        settings: Settings
    ) {
        val layoutDirectory = structure.layoutDirectory ?: return
        fun addLayout(name: String, data: (String?) -> ViewReferenceData) {
            val (layoutName, pluginPrefix) = structure.resolveName(name, settings)
            if (layoutName.isNotEmpty() && !layoutName.startsWith("/")) {
                val key = resolveViewPath("$layoutDirectory/$layoutName") ?: return
                addViewReference(result, key, data(pluginPrefix))
            }
        }
        for (call in renderCalls) {
            for (name in call.secondParameterValues) {
                addLayout(name) { ViewReferenceData(call.methodName, ElementType.METHOD_REFERENCE, call.offset, it) }
            }
        }
        for (call in viewBuilderCalls.filter { it.methodName in structure.layoutSetters }) {
            for (name in call.parameterValues) {
                addLayout(name) { ViewReferenceData(call.methodName, ElementType.VIEW_BUILDER, call.methodNameOffset, it) }
            }
        }
        if (!isController) {
            for (call in viewLayoutCalls.filter { it.methodName in structure.layoutSetters }) {
                for (name in call.firstParameterValues) {
                    addLayout(name) { ViewReferenceData(call.methodName, ElementType.METHOD_REFERENCE, call.offset, it) }
                }
            }
        }
        if (isController && !structure.readsLayoutProperty) {
            return
        }
        for (assignment in layoutAssignments) {
            for (name in assignment.assignedValues) {
                addLayout(name) { ViewReferenceData(assignment.fieldName, ElementType.FIELD_ASSIGNMENT, assignment.offset, it) }
            }
        }
        if (!isController) {
            return
        }
        for (phpClass in PsiTreeUtil.findChildrenOfType(psiFile, PhpClass::class.java)) {
            val field = phpClass.findOwnFieldByName("layout", false) ?: continue
            val name = field.defaultValue?.node?.stringLiteralValue() ?: continue
            addLayout(name) { ViewReferenceData("layout", ElementType.FIELD, field.textOffset, it) }
        }
    }

    private fun addViewReference(
        result: MutableMap<String, List<ViewReferenceData>>,
        fullViewPath: String,
        data: ViewReferenceData
    ) {
        val oldList = result.getOrDefault(fullViewPath, emptyList())
        result[fullViewPath] = oldList + listOf(data)
    }

}
