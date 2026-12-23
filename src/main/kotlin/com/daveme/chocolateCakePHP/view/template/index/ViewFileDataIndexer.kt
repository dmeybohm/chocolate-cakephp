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
import com.daveme.chocolateCakePHP.cake.templatePathSetterMethods
import com.daveme.chocolateCakePHP.cake.templatesDirectoryOfViewFile
import com.daveme.chocolateCakePHP.php.isAssignmentExpression
import com.daveme.chocolateCakePHP.php.isClassMethod
import com.daveme.chocolateCakePHP.php.isFieldReference
import com.daveme.chocolateCakePHP.php.isMethodReference
import com.daveme.chocolateCakePHP.php.isModifierList
import com.daveme.chocolateCakePHP.php.isParameterList
import com.daveme.chocolateCakePHP.php.isVariable
import com.daveme.chocolateCakePHP.php.stringLiteralValue
import com.daveme.chocolateCakePHP.view.template.endOfRelativeName
import com.daveme.chocolateCakePHP.view.template.templateKeysOf
import com.daveme.chocolateCakePHP.view.template.viewFileOf
import com.intellij.openapi.project.Project
import com.intellij.psi.util.PsiTreeUtil
import com.jetbrains.php.lang.psi.elements.PhpClass
import com.intellij.openapi.project.guessProjectDir
import com.intellij.openapi.vfs.VirtualFile
import com.intellij.lang.ASTNode
import com.intellij.openapi.diagnostic.thisLogger
import com.intellij.psi.PsiFile
import com.intellij.psi.TokenType
import com.intellij.util.indexing.DataIndexer
import com.intellij.util.indexing.FileContent
import com.jetbrains.php.lang.lexer.PhpTokenTypes

private val viewBuilderMethods = templatePathSetterMethods + setOf("setTemplate", "setLayout", "layout")

// Data structures for AST-level parsing
data class MethodCallInfo(
    val methodName: String,
    val receiverText: String?,
    val firstParameterValues: List<String>,  // All literal values the first parameter can take
    val offset: Int,
    val secondParameterValues: List<String> = emptyList(),
    val containingMethodStartOffset: Int = -1  // Offset of containing CLASS_METHOD node, or -1 outside one
)

data class MethodInfo(
    val name: String,
    val isPublic: Boolean,
    val offset: Int
)

data class FieldAssignmentInfo(
    val fieldName: String,
    val receiverText: String?,
    val assignedValues: List<String>,  // All literal values the assigned expression can take
    val offset: Int,
    val containingMethodStartOffset: Int = -1,  // Offset of containing CLASS_METHOD node, or -1 outside one
    val containingMethodName: String? = null    // Name of the containing method, if any
)

data class ViewBuilderCallInfo(
    val methodName: String,            // One of viewBuilderMethods, as spelled there
    val parameterValues: List<String>, // All literal names or paths the parameter can take
    val offset: Int,
    val containingMethodStartOffset: Int,  // Offset of containing CLASS_METHOD node
    val containingMethodName: String?,     // Name of the containing method, if any
    val methodNameOffset: Int             // Offset of the method name, so a reference resolves to this call
)

/**
 * A place in a method where code sets the template path.
 */
data class TemplatePathSetterInfo(
    val name: String,                  // The method called, or the field assigned
    val values: List<String>,          // All literal paths it can set
    val offset: Int,
    val containingMethodStartOffset: Int,
    val containingMethodName: String?
)

data class CellReferenceInfo(
    val methodName: String,            // "cell" or "render"
    val cellNames: List<String>,       // All literal cell strings, such as "Plugin.Name::action"
    val templates: List<String>?,      // The render() templates, or null for the action's own template
    val offset: Int                    // Offset of the method name, so the reference resolves to this call
)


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

    // AST-based parsing implementation (tested and proven)
    private fun findMethodCallsByName(node: ASTNode, methodName: String, ctx: TemplateNameContext): List<MethodCallInfo> {
        val result = mutableListOf<MethodCallInfo>()
        findMethodCallsRecursive(node, methodName, result, ctx, -1)
        return result
    }
    
    private fun findMethodCallsRecursive(
        node: ASTNode,
        targetMethodName: String,
        result: MutableList<MethodCallInfo>,
        ctx: TemplateNameContext,
        containingMethodOffset: Int
    ) {
        val currentMethodOffset = if (node.isClassMethod()) node.startOffset else containingMethodOffset

        // Check if this node represents a method reference
        if (isMethodReference(node)) {
            val methodCall = parseMethodCall(node, targetMethodName, ctx)
            if (methodCall != null) {
                result.add(methodCall.copy(containingMethodStartOffset = currentMethodOffset))
            }
        }
        
        // Recursively check child nodes - avoid toList() allocation
        var child = node.firstChildNode
        while (child != null) {
            findMethodCallsRecursive(child, targetMethodName, result, ctx, currentMethodOffset)
            child = child.treeNext
        }
    }
    
    private fun isMethodReference(node: ASTNode): Boolean {
        return node.isMethodReference()
    }
    
    private fun parseMethodCall(node: ASTNode, targetMethodName: String, ctx: TemplateNameContext): MethodCallInfo? {
        // Look for VARIABLE, arrow, identifier, parameter list pattern
        var receiverName: String? = null
        var methodName: String? = null
        var parameterValues: List<String> = emptyList()
        var secondParameterValues: List<String> = emptyList()
        
        // Parse structure based on AST: VARIABLE -> arrow -> identifier -> (...) - avoid toList()
        var child = node.firstChildNode
        while (child != null) {
            when {
                child.isVariable() -> {
                    receiverName = child.text.removePrefix("$")
                }
                child.elementType == PhpTokenTypes.IDENTIFIER -> {
                    methodName = child.text
                }
                child.isParameterList() -> {
                    // The first parameter names the view or element, and render()'s second the layout:
                    var parameterIndex = 0
                    var paramChild = child.firstChildNode
                    while (paramChild != null && parameterIndex < 2) {
                        // Skip whitespace and commas to find the actual parameters
                        if (paramChild.elementType != TokenType.WHITE_SPACE && paramChild.elementType != PhpTokenTypes.opCOMMA) {
                            if (parameterIndex == 0) {
                                parameterValues = extractTemplateNames(paramChild, ctx)
                            } else {
                                secondParameterValues = extractTemplateNames(paramChild, ctx)
                            }
                            parameterIndex++
                        }
                        paramChild = paramChild.treeNext
                    }
                }
            }
            child = child.treeNext
        }
        
        // Only return if method name matches target and we have all required parts
        if (methodName?.equals(targetMethodName, ignoreCase = true) == true && 
            receiverName != null && (parameterValues.isNotEmpty() || secondParameterValues.isNotEmpty())) {
            return MethodCallInfo(
                methodName = methodName,
                receiverText = receiverName,
                firstParameterValues = parameterValues,
                offset = node.startOffset,
                secondParameterValues = secondParameterValues
            )
        }
        
        return null
    }

    private fun findMethodDeclarations(node: ASTNode): List<MethodInfo> {
        val result = mutableListOf<MethodInfo>()
        findMethodDeclarationsRecursive(node, result)
        return result
    }
    
    private fun findMethodDeclarationsRecursive(node: ASTNode, result: MutableList<MethodInfo>) {
        // Check if this node represents a method declaration
        if (isMethodDeclaration(node)) {
            val methodInfo = parseMethodDeclaration(node)
            if (methodInfo != null) {
                result.add(methodInfo)
            }
        }
        
        // Recursively check child nodes - avoid toList() allocation
        var child = node.firstChildNode
        while (child != null) {
            findMethodDeclarationsRecursive(child, result)
            child = child.treeNext
        }
    }
    
    private fun isMethodDeclaration(node: ASTNode): Boolean {
        return node.isClassMethod()
    }
    
    private fun parseMethodDeclaration(node: ASTNode): MethodInfo? {
        var isPublic = true  // PHP default visibility is public if unspecified
        var methodName: String? = null

        var child = node.firstChildNode
        while (child != null) {
            when {
                child.isModifierList() -> {
                    var m = child.firstChildNode
                    while (m != null) {
                        when (m.elementType) {
                            PhpTokenTypes.kwPUBLIC    -> isPublic = true
                            PhpTokenTypes.kwPRIVATE,
                            PhpTokenTypes.kwPROTECTED -> isPublic = false
                        }
                        m = m.treeNext
                    }
                }
                child.elementType == PhpTokenTypes.IDENTIFIER -> methodName = child.text
            }
            child = child.treeNext
        }

        return methodName?.let {
            MethodInfo(name = it, isPublic = isPublic, offset = node.startOffset)
        }
    }

    private fun findFieldAssignments(node: ASTNode, fieldName: String, ctx: TemplateNameContext): List<FieldAssignmentInfo> {
        val result = mutableListOf<FieldAssignmentInfo>()
        findFieldAssignmentsRecursive(node, fieldName, result, ctx, -1, null)
        return result
    }

    private fun findFieldAssignmentsRecursive(
        node: ASTNode,
        targetFieldName: String,
        result: MutableList<FieldAssignmentInfo>,
        ctx: TemplateNameContext,
        containingMethodOffset: Int,
        containingMethodName: String?
    ) {
        val isMethod = node.isClassMethod()
        val currentMethodOffset = if (isMethod) node.startOffset else containingMethodOffset
        val currentMethodName = if (isMethod) parseMethodDeclaration(node)?.name else containingMethodName

        // Check if this node represents an assignment expression
        if (node.isAssignmentExpression()) {
            val fieldAssignment = parseFieldAssignment(node, targetFieldName, ctx)
            if (fieldAssignment != null) {
                result.add(fieldAssignment.copy(
                    containingMethodStartOffset = currentMethodOffset,
                    containingMethodName = currentMethodName
                ))
            }
        }

        // Recursively check child nodes
        var child = node.firstChildNode
        while (child != null) {
            findFieldAssignmentsRecursive(child, targetFieldName, result, ctx, currentMethodOffset, currentMethodName)
            child = child.treeNext
        }
    }

    private fun parseFieldAssignment(node: ASTNode, targetFieldName: String, ctx: TemplateNameContext): FieldAssignmentInfo? {
        // Look for: $this->view = 'template_name'   (or a ternary / match of template names)
        // AST structure: ASSIGNMENT_EXPRESSION -> FIELD_REFERENCE (left) -> "=" -> <expression> (right)
        var fieldReference: ASTNode? = null
        var assignedValues: List<String> = emptyList()

        var child = node.firstChildNode
        while (child != null) {
            when {
                fieldReference == null && child.isFieldReference() -> {
                    fieldReference = child
                }
                fieldReference != null && isExpressionNode(child) -> {
                    assignedValues = extractTemplateNames(child, ctx)
                }
            }
            child = child.treeNext
        }

        // Parse the field reference to ensure it's the target field of $this
        if (fieldReference != null && assignedValues.isNotEmpty()) {
            var receiverName: String? = null
            var fieldName: String? = null

            var refChild = fieldReference.firstChildNode
            while (refChild != null) {
                when {
                    refChild.isVariable() -> {
                        receiverName = refChild.text.removePrefix("$")
                    }
                    refChild.elementType == PhpTokenTypes.IDENTIFIER -> {
                        fieldName = refChild.text
                    }
                }
                refChild = refChild.treeNext
            }

            if (receiverName == "this" && fieldName?.equals(targetFieldName, ignoreCase = true) == true) {
                return FieldAssignmentInfo(
                    fieldName = fieldName,
                    receiverText = receiverName,
                    assignedValues = assignedValues,
                    offset = fieldReference.startOffset
                )
            }
        }

        return null
    }

    private fun findViewBuilderCalls(node: ASTNode, ctx: TemplateNameContext): List<ViewBuilderCallInfo> {
        val result = mutableListOf<ViewBuilderCallInfo>()
        findViewBuilderCallsRecursive(node, result, ctx, -1, null)
        return result
    }

    private fun findViewBuilderCallsRecursive(
        node: ASTNode,
        result: MutableList<ViewBuilderCallInfo>,
        ctx: TemplateNameContext,
        containingMethodOffset: Int,
        containingMethodName: String?
    ) {
        // Track when we enter a CLASS_METHOD
        val isMethod = node.isClassMethod()
        val currentMethodOffset = if (isMethod) node.startOffset else containingMethodOffset
        val currentMethodName = if (isMethod) parseMethodDeclaration(node)?.name else containingMethodName

        // Recursively check child nodes
        var child = node.firstChildNode
        while (child != null) {
            findViewBuilderCallsRecursive(child, result, ctx, currentMethodOffset, currentMethodName)
            child = child.treeNext
        }

        // Calls in a chain share a start offset, so the receivers go first to keep source order
        if (node.isMethodReference()) {
            val viewBuilderCall = parseViewBuilderCall(node, currentMethodOffset, currentMethodName, ctx)
            if (viewBuilderCall != null) {
                result.add(viewBuilderCall)
            }
        }
    }

    private fun parseViewBuilderCall(
        node: ASTNode,
        containingMethodOffset: Int,
        containingMethodName: String?,
        ctx: TemplateNameContext
    ): ViewBuilderCallInfo? {
        // Look for a view builder method whose receiver chain ends at $this->viewBuilder(),
        // through any setters:
        //   1. $this->viewBuilder()->setTemplate('name')
        //   2. $this->viewBuilder()->setLayout('name')->setTemplatePath('path')->setTemplate('name')
        //
        // Each call in a chain is returned separately to preserve state tracking behavior.
        //
        // AST structure:
        //   METHOD_REFERENCE (setTemplate)
        //     -> receiver: METHOD_REFERENCE (setTemplatePath)
        //         -> receiver: METHOD_REFERENCE (viewBuilder)
        //             -> receiver: VARIABLE ($this)

        // Quick check: get method name first for early rejection
        val methodName = getMethodName(node)?.let { name ->
            viewBuilderMethods.firstOrNull { it.equals(name, ignoreCase = true) }
        } ?: return null  // Early exit for non-target methods

        // Now parse the rest of the structure
        var parameterValues: List<String> = emptyList()
        var receiverMethodRef: ASTNode? = null

        // Parse the outer method reference
        var child = node.firstChildNode
        while (child != null) {
            when {
                child.isMethodReference() -> {
                    receiverMethodRef = child
                }
                child.isParameterList() -> {
                    // Extract single string parameter
                    val significantChildren = mutableListOf<ASTNode>()
                    var paramChild = child.firstChildNode
                    while (paramChild != null) {
                        if (paramChild.elementType != TokenType.WHITE_SPACE && paramChild.elementType != PhpTokenTypes.opCOMMA) {
                            significantChildren.add(paramChild)
                        }
                        paramChild = paramChild.treeNext
                    }
                    if (significantChildren.size == 1) {
                        parameterValues = extractTemplateNames(significantChildren[0], ctx)
                    }
                }
            }
            child = child.treeNext
        }

        if (receiverMethodRef == null || !isViewBuilderChain(receiverMethodRef)) {
            return null
        }
        val methodNameOffset = getMethodNameOffset(node) ?: return null

        // Use passed-in offset instead of walking up tree
        return ViewBuilderCallInfo(
            methodName = methodName,
            parameterValues = parameterValues,
            offset = node.startOffset,
            containingMethodStartOffset = containingMethodOffset,
            containingMethodName = containingMethodName,
            methodNameOffset = methodNameOffset
        )
    }

    private fun isViewBuilderChain(node: ASTNode): Boolean {
        var current: ASTNode? = node
        while (current != null) {
            if (isViewBuilderMethodCall(current)) {
                return true
            }
            current = getReceiverMethodRef(current)
        }
        return false
    }

    /**
     * Get the method name from a METHOD_REFERENCE node
     */
    private fun getMethodName(node: ASTNode): String? {
        var child = node.firstChildNode
        while (child != null) {
            if (child.elementType == PhpTokenTypes.IDENTIFIER) {
                return child.text
            }
            child = child.treeNext
        }
        return null
    }

    /**
     * Get the receiver METHOD_REFERENCE from a METHOD_REFERENCE node
     */
    private fun getReceiverMethodRef(node: ASTNode): ASTNode? {
        var child = node.firstChildNode
        while (child != null) {
            if (child.isMethodReference()) {
                return child
            }
            child = child.treeNext
        }
        return null
    }

    private fun isViewBuilderMethodCall(node: ASTNode): Boolean {
        // Check if this is a METHOD_REFERENCE with name "viewBuilder" and receiver "$this"
        var receiverVariable: String? = null
        var methodName: String? = null

        var child = node.firstChildNode
        while (child != null) {
            when {
                child.isVariable() -> {
                    receiverVariable = child.text.removePrefix("$")
                }
                child.elementType == PhpTokenTypes.IDENTIFIER -> {
                    methodName = child.text
                }
            }
            child = child.treeNext
        }

        return receiverVariable == "this" && methodName.equals("viewBuilder", ignoreCase = true)
    }

    private fun findCellReferences(node: ASTNode, ctx: TemplateNameContext): List<CellReferenceInfo> {
        val result = mutableListOf<CellReferenceInfo>()
        findCellReferencesRecursive(node, result, ctx)
        return result
    }

    private fun findCellReferencesRecursive(
        node: ASTNode,
        result: MutableList<CellReferenceInfo>,
        ctx: TemplateNameContext
    ) {
        if (node.isMethodReference()) {
            val cellReference = parseCellReference(node, ctx)
            if (cellReference != null) {
                result.add(cellReference)
            }
        }
        var child = node.firstChildNode
        while (child != null) {
            findCellReferencesRecursive(child, result, ctx)
            child = child.treeNext
        }
    }

    private fun parseCellReference(node: ASTNode, ctx: TemplateNameContext): CellReferenceInfo? {
        // Look for:
        //   1. $this->cell('Name') or $this->_View->cell('Name')
        //   2. $this->cell('Name')->render('template')
        //   3. $cell = $this->cell('Name'); $cell->render('template')
        // A render() with no template renders the action's own template, so it is indexed like
        // a bare cell() call. The cell() call itself is left out when an indexed render() stands
        // for it: chained directly, or as the only later use of the variable it is assigned to.
        val methodName = getMethodName(node) ?: return null
        val offset = getMethodNameOffset(node) ?: return null
        if (methodName.equals("cell", ignoreCase = true)) {
            if (!isCellCall(node) || isReceiverOfIndexedRender(node, ctx) || isOnlyRenderedThroughVariable(node, ctx)) {
                return null
            }
            val cellNames = firstParameterValues(node, ctx)
            if (cellNames.isEmpty()) {
                return null
            }
            return CellReferenceInfo(methodName, cellNames, null, offset)
        }
        if (!methodName.equals("render", ignoreCase = true)) {
            return null
        }
        val receiver = node.firstChildNode ?: return null
        val cellCalls = when {
            receiver.isMethodReference() -> listOf(receiver)
            receiver.isVariable() -> assignedValueNodes(receiver, ctx)
            else -> emptyList()
        }.filter { it.isMethodReference() && isCellCall(it) }
        val cellNames = cellCalls.flatMap { firstParameterValues(it, ctx) }.distinct()
        val templates = renderTemplates(node, ctx)
        if (cellNames.isEmpty() || templates == null) {
            return null
        }
        return CellReferenceInfo(methodName, cellNames, templates.ifEmpty { null }, offset)
    }

    /**
     * The templates a render() call names: empty when it has no template argument, and null
     * when the argument does not resolve to any template name.
     */
    private fun renderTemplates(renderNode: ASTNode, ctx: TemplateNameContext): List<String>? {
        val argument = firstParameterNode(renderNode) ?: return emptyList()
        return extractTemplateNames(argument, ctx).ifEmpty { null }
    }

    private fun isCellCall(node: ASTNode): Boolean {
        if (getMethodName(node)?.equals("cell", ignoreCase = true) != true) {
            return false
        }
        val receiver = node.firstChildNode ?: return false
        return when {
            receiver.isVariable() -> receiver.text == "\$this"
            receiver.isFieldReference() -> {
                val fieldReceiver = receiver.firstChildNode
                fieldReceiver != null && fieldReceiver.isVariable() && fieldReceiver.text == "\$this" &&
                    getIdentifierText(receiver) == "_View"
            }
            else -> false
        }
    }

    private fun isReceiverOfIndexedRender(node: ASTNode, ctx: TemplateNameContext): Boolean {
        val parent = node.treeParent ?: return false
        return parent.isMethodReference() &&
            parent.firstChildNode == node &&
            getMethodName(parent)?.equals("render", ignoreCase = true) == true &&
            renderTemplates(parent, ctx) != null
    }

    // $cell = $this->cell('Name'), where every later use of $cell is an indexed $cell->render()
    private fun isOnlyRenderedThroughVariable(node: ASTNode, ctx: TemplateNameContext): Boolean {
        val uses = laterUsesOfAssignedVariable(node) ?: return false
        return uses.isNotEmpty() && uses.all { isReceiverOfIndexedRender(it, ctx) }
    }

    private fun firstParameterValues(node: ASTNode, ctx: TemplateNameContext): List<String> {
        val parameter = firstParameterNode(node) ?: return emptyList()
        return extractTemplateNames(parameter, ctx)
    }

    private fun firstParameterNode(node: ASTNode): ASTNode? {
        var child = node.firstChildNode
        while (child != null) {
            if (child.isParameterList()) {
                var paramChild = child.firstChildNode
                while (paramChild != null) {
                    if (paramChild.elementType != TokenType.WHITE_SPACE && paramChild.elementType != PhpTokenTypes.opCOMMA) {
                        return paramChild
                    }
                    paramChild = paramChild.treeNext
                }
                return null
            }
            child = child.treeNext
        }
        return null
    }

    private fun getMethodNameOffset(node: ASTNode): Int? {
        var child = node.firstChildNode
        while (child != null) {
            if (child.elementType == PhpTokenTypes.IDENTIFIER) {
                return child.startOffset
            }
            child = child.treeNext
        }
        return null
    }

    private fun getIdentifierText(node: ASTNode): String? {
        var child = node.firstChildNode
        while (child != null) {
            if (child.elementType == PhpTokenTypes.IDENTIFIER) {
                return child.text
            }
            child = child.treeNext
        }
        return null
    }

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
