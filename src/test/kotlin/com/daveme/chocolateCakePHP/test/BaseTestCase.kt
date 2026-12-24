package com.daveme.chocolateCakePHP.test

import com.daveme.chocolateCakePHP.INDEXED_STATE_KEY
import com.daveme.chocolateCakePHP.allIndexesRebuildRequester
import com.daveme.chocolateCakePHP.cake.ViewConventions
import com.daveme.chocolateCakePHP.cake.ViewFile
import com.daveme.chocolateCakePHP.cake.viewFileOf
import com.daveme.chocolateCakePHP.controller.ControllerMethodLineMarker
import com.daveme.chocolateCakePHP.core.PluginConfig
import com.daveme.chocolateCakePHP.core.Settings
import com.daveme.chocolateCakePHP.core.SettingsState
import com.daveme.chocolateCakePHP.core.lookupCompleteType
import com.daveme.chocolateCakePHP.rememberIndexedState
import com.daveme.chocolateCakePHP.view.ClassTemplateLookup
import com.daveme.chocolateCakePHP.view.MethodTemplateNames
import com.daveme.chocolateCakePHP.view.NavigateToViewPopupHandler
import com.daveme.chocolateCakePHP.view.TemplateRoots
import com.daveme.chocolateCakePHP.view.directReferencesTo
import com.daveme.chocolateCakePHP.view.templateKeysOf
import com.daveme.chocolateCakePHP.viewvariable.ViewVariableIndexService
import com.intellij.codeInsight.daemon.LineMarkerInfo
import com.intellij.codeInsight.daemon.LineMarkerProvider
import com.intellij.codeInsight.daemon.LineMarkerProviders
import com.intellij.codeInsight.daemon.RelatedItemLineMarkerInfo
import com.intellij.codeInsight.lookup.LookupElement
import com.intellij.codeInsight.lookup.LookupElementPresentation
import com.intellij.codeInsight.lookup.LookupElementRenderer
import com.intellij.codeInsight.navigation.actions.GotoDeclarationHandler
import com.intellij.ide.util.PropertiesComponent
import com.intellij.lang.annotation.HighlightSeverity
import com.intellij.navigation.GotoRelatedItem
import com.intellij.navigation.GotoRelatedProvider
import com.intellij.openapi.fileEditor.FileDocumentManager
import com.intellij.openapi.project.guessProjectDir
import com.intellij.openapi.ui.DialogWrapper
import com.intellij.openapi.util.Disposer
import com.intellij.openapi.util.RecursionManager
import com.intellij.openapi.vfs.newvfs.impl.VfsRootAccess
import com.intellij.psi.PsiElement
import com.intellij.psi.PsiFile
import com.intellij.psi.PsiManager
import com.intellij.psi.impl.PsiManagerEx
import com.intellij.psi.util.PsiTreeUtil
import com.intellij.testFramework.LightProjectDescriptor
import com.intellij.testFramework.TestApplicationManager
import com.intellij.testFramework.fixtures.BasePlatformTestCase
import com.intellij.util.ui.ListTableModel
import com.intellij.util.ui.UIUtil
import com.jetbrains.php.lang.inspections.PhpUndefinedVariableInspection
import com.jetbrains.php.lang.psi.elements.FieldReference
import com.jetbrains.php.lang.psi.elements.Method
import com.jetbrains.php.lang.psi.elements.MethodReference
import com.jetbrains.php.lang.psi.elements.PhpClass
import com.jetbrains.php.lang.psi.elements.StringLiteralExpression
import com.jetbrains.php.lang.psi.elements.Variable
import org.junit.runner.RunWith
import java.io.File
import javax.swing.JComponent
import javax.swing.JLabel
import javax.swing.JTable
import kotlin.collections.any
import kotlin.reflect.KClass

@RunWith(AssumptionAwareJUnit38Runner::class)
abstract class BaseTestCase : BasePlatformTestCase() {

    data class RelatedItemInfo(val filename: String, val containingDir: String)

    /**
     * The CakePHP major version the test targets, or null if it doesn't target one.
     */
    protected open val cakeMajorVersion: Int? = null

    /**
     * Whether the CakePHP framework source is attached to the project as a library.
     */
    protected open val attachesFramework: Boolean = true

    /**
     * The directory of the app's controllers, from the fixture root.
     */
    protected open val controllerDirectory: String
        get() = error("No controller directory for this test case")

    /**
     * The namespace of the app's controllers, or null if they have none.
     */
    protected open val controllerNamespace: String? = null

    /**
     * The class a controller extends unless a test says otherwise.
     */
    protected open val controllerParent: String = "AppController"

    /**
     * The directory of the app's templates, from the fixture root.
     */
    protected open val templatesDirectory: String
        get() = error("No templates directory for this test case")

    /**
     * The extension of a template file, without the dot.
     */
    protected open val templateExtension: String = "php"

    /**
     * The directory of the app's classes, from the fixture root.
     */
    protected open val sourceDirectory: String
        get() = error("No source directory for this test case")

    /**
     * The root namespace of the app's classes, or null if they have none.
     */
    protected open val appNamespace: String? = null

    /**
     * The class the app's helpers extend.
     */
    protected open val helperParent: String = "\\Cake\\View\\Helper"

    /**
     * The path of the app's routes file, from the fixture root.
     */
    protected open val routesPath: String
        get() = error("No routes file for this test case")

    private val realVendorDescriptor: RealCakeVendorProjectDescriptor?
        get() = cakeMajorVersion?.takeIf { attachesFramework }
            ?.let { RealCakeVendorProjectDescriptor.forVersion(it) }

    override fun getTestDataPath(): String {
        return "src/test/fixtures"
    }

    override fun getProjectDescriptor(): LightProjectDescriptor? =
        realVendorDescriptor ?: super.getProjectDescriptor()

    override fun setUp() {
        realVendorDescriptor?.let { descriptor ->
            VfsRootAccess.allowRootAccess(testRootDisposable, descriptor.vendorPath)
            // The PHP plugin hits recursion guards inferring self-referential field types in the
            // framework source. Loading the application enables these assertions, so load it first.
            TestApplicationManager.getInstance()
            RecursionManager.disableMissedCacheAssertions(testRootDisposable)
            RecursionManager.disableAssertOnRecursionPrevention(testRootDisposable)
        }
        super.setUp()
    }

    fun calculateLineMarkers(element: PsiElement, klass: KClass<out LineMarkerProvider>): List<LineMarkerInfo<*>> {
        return LineMarkerProviders.getInstance().allForLanguage(element.language)
            .flatMap { provider ->
                if (provider::class != klass) {
                    return@flatMap listOf<LineMarkerInfo<*>>()
                }
                val markers = arrayListOf<LineMarkerInfo<*>>()
                provider.collectSlowLineMarkers(listOf(element), markers)
                return@flatMap markers
            }
    }

    protected fun gotoRelatedItems(marker: LineMarkerInfo<*>): MutableCollection<out GotoRelatedItem> {
        val renderer = marker.createGutterRenderer() as LineMarkerInfo.LineMarkerGutterIconRenderer<*>
        val lineMarkerInfo = renderer.lineMarkerInfo as RelatedItemLineMarkerInfo<*>
        return lineMarkerInfo.createGotoRelatedItems()
    }

    protected fun getRelatedItemInfos(collection: Collection<GotoRelatedItem>): Set<RelatedItemInfo> {
        return collection.mapNotNull { relatedItem ->
            val file = (relatedItem.element as? PsiFile) ?: return@mapNotNull null
            RelatedItemInfo(
                filename = file.name,
                containingDir = file.containingDirectory.name
            )
        }.toSet()
    }

    protected fun assertGotoDeclarationHandlerGoesToFilename(
        handler: GotoDeclarationHandler,
        filename: String
    ) {
        val offset = myFixture.editor.caretModel.offset
        val sourceElement = myFixture.file.findElementAt(offset)
        val targets = handler.getGotoDeclarationTargets(sourceElement, offset, myFixture.editor)

        assertNotNull(targets)
        assertTrue(targets!!.size > 0)
        val target = targets.filter {
            (it as? PsiFile)?.virtualFile?.name == filename
        }
        assertNotNull(target)
        assertNotEmpty(target)
    }

    protected fun gotoDeclarationHandlerTargets(
        handler: GotoDeclarationHandler
    ): Array<PsiElement>? {
        val offset = myFixture.editor.caretModel.offset
        val sourceElement = myFixture.file.findElementAt(offset)
        val targets = handler.getGotoDeclarationTargets(sourceElement, offset, myFixture.editor)
        return targets
    }

    protected fun assertGotoDeclarationHandlerGoesToTableClass(
        handler: GotoDeclarationHandler,
        expectedClassName: String
    ) {
        val offset = myFixture.editor.caretModel.offset
        val sourceElement = myFixture.file.findElementAt(offset)
        val targets = handler.getGotoDeclarationTargets(sourceElement, offset, myFixture.editor)

        assertNotNull(targets)
        assertTrue(targets!!.isNotEmpty())

        val matchingClass = targets.any { target ->
            when (target) {
                is PhpClass -> target.name == expectedClassName
                else -> false
            }
        }
        assertTrue("Expected to find $expectedClassName", matchingClass)
    }

    /**
     * Runs basic completion at the caret and returns the lookup strings shown in the popup.
     */
    protected fun completions(): List<String> {
        myFixture.completeBasic()
        val result = myFixture.lookupElementStrings
        assertNotNull(
            "No completion popup: either nothing was offered, or the IDE inserted the only candidate",
            result
        )
        return result!!
    }

    /**
     * Runs basic completion at the caret and returns the lookup strings, or null if no popup was
     * shown.
     */
    protected fun completionsOrNull(): List<String>? {
        myFixture.completeBasic()
        return myFixture.lookupElementStrings
    }

    /**
     * Runs basic completion at the caret and asserts nothing was offered: no popup appeared and
     * the file is unchanged.
     */
    protected fun assertNoCompletions() {
        val before = myFixture.editor.document.text
        myFixture.completeBasic()
        val result = myFixture.lookupElementStrings
        assertTrue("Expected no completions, but the popup offered $result", result.isNullOrEmpty())
        assertEquals("Expected no completions, but the IDE inserted one", before, myFixture.editor.document.text)
    }

    /**
     * Runs basic completion at the caret and asserts the IDE inserted the only candidate without
     * showing a popup.
     */
    protected fun insertedCompletion() {
        val before = myFixture.editor.document.text
        myFixture.completeBasic()
        val result = myFixture.lookupElementStrings
        assertNull("Expected the only candidate to be inserted, but the popup offered $result", result)
        assertFalse("Expected the only candidate to be inserted, but nothing was offered",
            before == myFixture.editor.document.text)
    }

    /**
     * The type text of the completion [lookupString] in the current lookup, once fully rendered.
     */
    protected fun typeTextOf(lookupString: String): String? {
        val matches = myFixture.lookupElements!!.filter { it.lookupString == lookupString }
        assertEquals("Expected one completion named $lookupString", 1, matches.size)
        val element = matches.single()
        val presentation = LookupElementPresentation()
        element.renderElement(presentation)
        // The lookup runs the expensive renderer in the background, and PHP elements may only
        // have their type once it has run.
        @Suppress("UNCHECKED_CAST")
        (element.expensiveRenderer as LookupElementRenderer<LookupElement>?)?.renderElement(element, presentation)
        return presentation.typeText
    }

    /**
     * The fully qualified class types of the field reference at the caret.
     */
    protected fun fieldTypeAtCaret(): Set<String> {
        val element = myFixture.file.findElementAt(myFixture.caretOffset)
        val fieldReference = PsiTreeUtil.getParentOfType(element, FieldReference::class.java)
        assertNotNull(fieldReference)
        return fieldReference!!.type.lookupCompleteType(project, null).types
            .filter { it.startsWith("\\") }
            .toSet()
    }

    /**
     * The targets the goto declaration handler [H] offers at the caret.
     */
    protected inline fun <reified H : GotoDeclarationHandler> gotoTargets(): List<PsiElement> =
        gotoDeclarationHandlerTargets(newHandler<H>())?.toList() ?: emptyList()

    protected inline fun <reified H : GotoDeclarationHandler> assertGoesToFilename(filename: String) =
        assertGotoDeclarationHandlerGoesToFilename(newHandler<H>(), filename)

    protected inline fun <reified H : GotoDeclarationHandler> assertGoesToTableClass(className: String) =
        assertGotoDeclarationHandlerGoesToTableClass(newHandler<H>(), className)

    /**
     * Asserts the goto declaration handler [H] returns an empty, non-null array of targets at the caret.
     */
    protected inline fun <reified H : GotoDeclarationHandler> assertNoGotoTargets() {
        val targets = gotoDeclarationHandlerTargets(newHandler<H>())
        assertNotNull(targets)
        assertEmpty(targets!!)
    }

    protected inline fun <reified H : GotoDeclarationHandler> newHandler(): H =
        H::class.java.getDeclaredConstructor().newInstance()

    /**
     * Asserts [element] has exactly one marker from [provider] and returns that marker's related items.
     */
    protected fun relatedItemsForMarker(
        element: PsiElement,
        provider: KClass<out LineMarkerProvider>
    ): MutableCollection<out GotoRelatedItem> {
        val markers = calculateLineMarkers(element, provider)
        assertEquals(1, markers.size)
        return gotoRelatedItems(markers.first())
    }

    /**
     * The name identifier of the method [name] in [file].
     */
    protected fun methodName(file: PsiFile, name: String): PsiElement =
        PsiTreeUtil.findChildrenOfType(file, Method::class.java).single { it.name == name }.nameIdentifier!!

    /**
     * The trimmed text of the project file at [path], or null if there is none. It includes edits
     * that are not saved yet.
     */
    protected fun textOf(path: String): String? =
        myFixture.findFileInTempDir(path)?.let { FileDocumentManager.getInstance().getDocument(it)?.text?.trim() }

    /**
     * Loads the default settings, changed by [block].
     */
    protected fun resetSettings(block: SettingsState.() -> Unit) {
        val state = Settings.getDefaults(project).state.copy()
        state.block()
        Settings.getInstance(project).loadState(state)
    }

    /**
     * Loads the current settings, changed by [block].
     */
    protected fun updateSettings(block: SettingsState.() -> Unit) {
        val settings = Settings.getInstance(project)
        val state = settings.state.copy()
        state.block()
        settings.loadState(state)
    }

    /**
     * The keys of the template names [names] given in the controller or cell [file], the default
     * first.
     */
    protected fun templateKeysIn(file: PsiFile, names: MethodTemplateNames): List<String> {
        // A class's templates are looked up only with a templates directory to render from:
        writeFile("$templatesDirectory/.keep", "")
        val settings = Settings.getInstance(project)
        return ClassTemplateLookup.of(project, settings, file)!!.templateKeysOf(names, settings).map { it.key }
    }

    /**
     * The part of [path] after the version's fixture directory, such as `templates/Movie/index.php`.
     */
    protected fun fixturePath(path: String): String = path.substringAfter("cake$cakeMajorVersion/")

    /**
     * The fixture path of the file [element] is in, or null if it is not in a file on disk.
     */
    protected fun fixturePathOf(element: PsiElement?): String? =
        element?.containingFile?.virtualFile?.path?.let { fixturePath(it) }

    /**
     * The controller markers on [element].
     */
    protected fun controllerMarkers(element: PsiElement): List<LineMarkerInfo<*>> =
        calculateLineMarkers(element, ControllerMethodLineMarker::class)

    /**
     * The controller marker on the name of the method [action] in [file].
     */
    protected fun methodMarker(file: PsiFile, action: String = "index"): LineMarkerInfo<*> {
        val method = PsiTreeUtil.findChildrenOfType(file, Method::class.java).first { it.name == action }
        return controllerMarkers(method.nameIdentifier!!).single()
    }

    /**
     * The controller marker on the call that starts with the last `$this` in [file].
     */
    protected fun callMarker(file: PsiFile): LineMarkerInfo<*> {
        val variable = PsiTreeUtil.findChildrenOfType(file, Variable::class.java).last { it.name == "this" }
        return controllerMarkers(variable.firstChild).single()
    }

    /**
     * The fixture paths of the files [marker] goes to.
     */
    protected fun markerTargets(marker: LineMarkerInfo<*>): List<String> =
        gotoRelatedItems(marker).mapNotNull { (it.element as? PsiFile)?.let { file -> fixturePathOf(file) } }

    /**
     * The templates, under the templates directory, that the single controller marker on [element]
     * goes to.
     */
    protected fun markedTemplates(element: PsiElement): Set<String> =
        gotoRelatedItems(controllerMarkers(element).single())
            .mapNotNull { (it.element as? PsiFile)?.virtualFile?.path?.substringAfter("/$templatesDirectory/") }
            .toSet()

    /**
     * The view files of the popup [marker] opens.
     */
    protected fun viewPopup(marker: LineMarkerInfo<*>) =
        (marker.navigationHandler as NavigateToViewPopupHandler).locations

    /**
     * The fixture paths the popup of [marker] offers to create, the defaults first.
     */
    protected fun markerCreates(marker: LineMarkerInfo<*>): List<String> {
        val paths = viewPopup(marker)
        return (paths.defaults + paths.others).map { fixturePath(it.fullPath) }
    }

    /**
     * The entries the popup of [marker] offers to create, as label and fixture path, the defaults
     * first.
     */
    protected fun labelledCreates(marker: LineMarkerInfo<*>): List<Pair<String, String>> {
        val paths = viewPopup(marker)
        return (paths.defaults + paths.others).map { it.label to fixturePath(it.fullPath) }
    }

    /**
     * The fixture paths of the files the goto declaration handler [H] goes to from the caret.
     */
    protected inline fun <reified H : GotoDeclarationHandler> gotoPaths(): List<String> =
        gotoTargets<H>().mapNotNull { fixturePathOf(it) }

    /**
     * The fixture paths of the files [handler] goes to from the quoted string [literal] in [file],
     * opening [file].
     */
    protected fun gotoPathsAt(handler: GotoDeclarationHandler, file: PsiFile, literal: String): List<String> {
        configure(file)
        myFixture.editor.caretModel.moveToOffset(myFixture.file.text.indexOf("'$literal'") + 1)
        return gotoDeclarationHandlerTargets(handler).orEmpty().mapNotNull { (it as? PsiFile)?.let { f -> fixturePathOf(f) } }
    }

    /**
     * The fully qualified names of the classes the goto declaration handler [H] goes to from the caret.
     */
    protected inline fun <reified H : GotoDeclarationHandler> gotoClassNames(): List<String> =
        gotoTargets<H>().map { (it as PhpClass).fqn }

    /**
     * The text and description of each highlight of [severity] in [file] whose description starts
     * with [prefix], opening [file].
     */
    protected fun highlights(file: PsiFile, severity: HighlightSeverity, prefix: String): List<Pair<String, String?>> {
        configure(file)
        return myFixture.doHighlighting(severity)
            .filter { it.description?.startsWith(prefix) == true }
            .map { it.text to it.description }
    }

    /**
     * Opens [file] and applies its intention named [name].
     */
    protected fun applyFix(file: PsiFile, name: String) {
        configure(file)
        myFixture.launchAction(myFixture.findSingleIntention(name))
    }

    /**
     * The first string literal in [file] whose contents are [contents].
     */
    protected fun literal(file: PsiFile, contents: String): StringLiteralExpression =
        PsiTreeUtil.findChildrenOfType(file, StringLiteralExpression::class.java).first { it.contents == contents }

    /**
     * The leaf of the `$this` that the first call to [methodName] in [file] starts with, or the first
     * whose argument is the quoted [literal].
     */
    protected fun thisOf(file: PsiFile, methodName: String, literal: String? = null): PsiElement {
        var receiver: PsiElement? = PsiTreeUtil.findChildrenOfType(file, MethodReference::class.java)
            .first { it.name == methodName && (literal == null || it.parameterList?.text == "'$literal'") }
        while (receiver is MethodReference) {
            receiver = receiver.classReference
        }
        return (receiver as Variable).firstChild
    }

    /**
     * The view file of the template [file].
     */
    protected fun viewFile(file: PsiFile): ViewFile =
        viewFileOf(project, Settings.getInstance(project), file.virtualFile)!!

    /**
     * The names of the view variables the index has for the template [file].
     */
    protected fun viewVariablesOf(file: PsiFile): Set<String> =
        ViewVariableIndexService.lookupVariablesFromViewPathInSmartReadAction(
            project, Settings.getInstance(project), viewFile(file)
        ).keys

    /**
     * The fixture paths of the files the index links to the template [file].
     */
    protected fun referringPaths(file: PsiFile): Set<String> =
        directReferencesTo(project, Settings.getInstance(project), viewFile(file)).map { fixturePath(it.path) }.toSet()

    /**
     * The group and fixture path of each item [provider] relates to [element].
     */
    protected fun relatedPaths(provider: GotoRelatedProvider, element: PsiElement): List<Pair<String, String?>> =
        provider.getItems(element).map { it.group to fixturePathOf(it.element) }

    /**
     * The variables in [file] that are reported as undefined, opening [file].
     */
    protected fun undefinedVariables(file: PsiFile): List<String> {
        myFixture.enableInspections(PhpUndefinedVariableInspection::class.java)
        return highlights(file, HighlightSeverity.WARNING, "Undefined variable").map { (text, _) -> text }
    }

    /**
     * The path, from the project root, of each templates directory the plugin [plugin] can have by
     * [conventions], whether or not the directory exists.
     */
    protected fun pluginTemplateRoots(plugin: String, conventions: ViewConventions): List<String> =
        TemplateRoots(project, Settings.getInstance(project), conventions).plugin(plugin)
            .map { it.path(project.guessProjectDir()!!) }

    /**
     * The path, from the project root, of each templates directory the plugin [plugin] has by
     * [conventions].
     */
    protected fun pluginTemplatesDirs(plugin: String, conventions: ViewConventions): List<String> =
        TemplateRoots(project, Settings.getInstance(project), conventions).plugin(plugin)
            .filter { it.templatesDir() != null }
            .map { it.path(project.guessProjectDir()!!) }

    /**
     * Adds [config] to the configured plugins.
     */
    protected fun configurePlugin(config: PluginConfig) {
        updateSettings { pluginConfigs = pluginConfigs + config }
    }

    /**
     * Adds a controller class to the project.
     *
     * [body] becomes the body of a single [action] method, and [members] is written into the class
     * as is. Each of [uses] is imported above the class. The file is not opened in the editor.
     */
    protected fun controller(
        name: String = "Movie",
        body: String? = null,
        action: String = "index",
        members: String = "",
        parent: String = controllerParent,
        namespace: String? = controllerNamespace,
        directory: String = controllerDirectory,
        uses: List<String> = emptyList(),
    ): PsiFile {
        val text = buildString {
            append("<?php\n")
            namespace?.let { append("namespace $it;\n\n") }
            appendUses(uses)
            append("class ${name}Controller extends $parent\n{\n")
            if (members.isNotEmpty()) append("    $members\n")
            body?.let { append("    public function $action()\n    {\n        $it\n    }\n") }
            append("}\n")
        }
        return writeFile("$directory/${name}Controller.php", text)
    }

    /**
     * Adds a class to the project at [path] under [source], without its extension. The last part
     * of [path] is the class name, and the parts before it extend [namespace].
     *
     * [members] is written into the class indented one level, whatever its own indentation. Each
     * of [uses] is imported above the class. The file is not opened in the editor.
     */
    protected fun sourceClass(
        path: String,
        members: String = "",
        parent: String? = null,
        uses: List<String> = emptyList(),
        source: String = sourceDirectory,
        namespace: String? = appNamespace,
    ): PsiFile {
        val className = path.substringAfterLast('/')
        val subNamespace = path.substringBeforeLast('/', "").replace('/', '\\')
        val classNamespace = namespace?.let { listOf(it, subNamespace).filter(String::isNotEmpty).joinToString("\\") }
        val text = buildString {
            append("<?php\n")
            classNamespace?.let { append("namespace $it;\n\n") }
            appendUses(uses)
            append("class $className")
            parent?.let { append(" extends $it") }
            append("\n{\n")
            if (members.isNotBlank()) {
                append(members.trimIndent().lines().joinToString("\n") { if (it.isBlank()) "" else "    $it" })
                append("\n")
            }
            append("}\n")
        }
        return writeFile("$source/$path.php", text)
    }

    /**
     * Adds the cell class [name]Cell to the project, as [sourceClass] writes it.
     */
    protected fun cell(
        name: String,
        members: String = "",
        parent: String = "\\Cake\\View\\Cell",
        uses: List<String> = emptyList(),
    ): PsiFile =
        sourceClass("View/Cell/${name}Cell", members, parent, uses)

    /**
     * Adds the helper class [name]Helper to the project, as [sourceClass] writes it.
     */
    protected fun helper(
        name: String,
        members: String = "",
        parent: String = helperParent,
        uses: List<String> = emptyList(),
    ): PsiFile =
        sourceClass("View/Helper/${name}Helper", members, parent, uses)

    /**
     * Writes the app's routes file with [body] as its routes: inside the `RouteBuilder` closure on
     * CakePHP 3 and later, and at the top level on CakePHP 2. Each of [uses] is imported. The file
     * is not opened in the editor.
     */
    protected fun routes(body: String, uses: List<String> = emptyList()): PsiFile {
        val text = buildString {
            append("<?php\n")
            if (cakeMajorVersion == 2) {
                uses.forEach { append("use $it;\n") }
                append(body)
            } else {
                append("use Cake\\Routing\\RouteBuilder;\n")
                uses.forEach { append("use $it;\n") }
                append("return static function (RouteBuilder \$routes): void {\n${body.trimIndent()}\n};\n")
            }
        }
        return writeFile(routesPath, text)
    }

    /**
     * Writes the fixture at [path] to the project with [members] added to the end of its class.
     * The file is not opened in the editor.
     */
    protected fun fixtureWith(path: String, members: String): PsiFile {
        val original = File("$testDataPath/$path").readText().trimEnd()
        return writeFile(path, original.removeSuffix("}") + "\n$members\n}\n")
    }

    private fun StringBuilder.appendUses(uses: List<String>) {
        if (uses.isEmpty()) return
        uses.forEach { append("use $it;\n") }
        append("\n")
    }

    /**
     * Adds a template file containing [code] to the project, at [path] under [directory] without
     * its extension. The file is not opened in the editor.
     */
    protected fun template(
        path: String,
        code: String = "echo 1;",
        directory: String = templatesDirectory,
    ): PsiFile =
        writeFile("$directory/$path.$templateExtension", "<?php\n$code\n")

    /**
     * Writes [text] to the project file at [path], replacing the file if it exists.
     */
    protected fun writeFile(path: String, text: String): PsiFile {
        val existing = myFixture.findFileInTempDir(path) ?: return myFixture.addFileToProject(path, text)
        myFixture.saveText(existing, text)
        return PsiManager.getInstance(project).findFile(existing)!!
    }

    /**
     * The paths of the project files whose PSI is parsed while [action] runs. A file parsed before
     * then is not among them.
     */
    protected fun filesParsedBy(action: () -> Unit): Set<String> {
        val parsed = mutableSetOf<String>()
        val scope = Disposer.newDisposable()
        val manager = PsiManagerEx.getInstanceEx(project)
        try {
            manager.setAssertOnFileLoadingFilter({ parsed += fixturePath(it.path); false }, scope)
            action()
        } finally {
            Disposer.dispose(scope)
        }
        return parsed
    }

    /**
     * Opens a template containing [code] in the editor and returns the completions at its caret.
     */
    protected fun completionsInView(path: String, code: String): List<String> {
        configure(template(path, code))
        return completions()
    }

    /**
     * Writes the routes file with [body], opens it, and returns the completions at its caret, or null
     * if no popup appears.
     */
    protected fun completionsInRoutes(body: String): List<String>? {
        configure(routes(body))
        return completionsOrNull()
    }

    /**
     * Asserts the completion [result] offers nothing.
     */
    protected fun assertNoCompletions(result: List<String>?) {
        assertTrue("Expected no completions, got $result", result.isNullOrEmpty())
    }

    /**
     * Opens a controller whose action contains [body] in the editor and returns the completions
     * at its caret.
     */
    protected fun completionsInController(body: String, name: String = "Movie"): List<String> {
        configure(controller(name, body = body))
        return completions()
    }

    /**
     * Opens a controller whose action contains [body] in the editor and asserts completion at its
     * caret offers nothing.
     */
    protected fun assertNoCompletionsInController(body: String, name: String = "Movie") {
        configure(controller(name, body = body))
        assertNoCompletions()
    }

    /**
     * Opens a controller whose action contains [body] in the editor and asserts completion at its
     * caret inserts the only candidate.
     */
    protected fun insertedCompletionInController(body: String, name: String = "Movie") {
        configure(controller(name, body = body))
        insertedCompletion()
    }

    /**
     * Disposes of [dialog] when the test ends.
     */
    protected fun <D : DialogWrapper> disposing(dialog: D): D {
        Disposer.register(testRootDisposable, dialog.disposable)
        return dialog
    }

    /**
     * The number of rebuilds of all the indexes that [action] requests, starting from indexes
     * built for the current settings.
     */
    protected fun rebuildRequestsOf(action: () -> Unit): Int {
        val requester = allIndexesRebuildRequester
        var requests = 0
        allIndexesRebuildRequester = { requests++ }
        rememberIndexedState(project)
        try {
            action()
        } finally {
            allIndexesRebuildRequester = requester
            PropertiesComponent.getInstance(project).unsetValue(INDEXED_STATE_KEY)
        }
        return requests
    }

    /**
     * The labels showing in [dialog], in order.
     */
    protected fun labelsOf(dialog: DialogWrapper): List<String> =
        labelsOf(panelOf(dialog))

    /**
     * The labels showing in [panel], in order.
     */
    protected fun labelsOf(panel: JComponent): List<String> =
        showingLabels(panel).map { it.text }

    /**
     * The component that [label] labels in [dialog], or null if the label isn't showing.
     */
    protected fun labelled(dialog: DialogWrapper, label: String): JComponent? =
        labelled(panelOf(dialog), label)

    /**
     * The component that [label] labels in [panel], or null if the label isn't showing.
     */
    protected fun labelled(panel: JComponent, label: String): JComponent? =
        showingLabels(panel).firstOrNull { it.text == label }?.labelFor as JComponent?

    /**
     * The components of [type] showing in [component], in order.
     */
    protected fun <T : JComponent> componentsIn(component: JComponent, type: Class<T>): List<T> =
        UIUtil.findComponentsOfType(component, type).filter { it.isVisible }

    /**
     * The rows of each table in [component], in order, as the text of their cells.
     */
    protected fun tablesIn(component: JComponent): List<List<List<String>>> =
        componentsIn(component, JTable::class.java).map { table ->
            (0 until table.rowCount).map { row ->
                (0 until table.columnCount).map { column -> table.getValueAt(row, column).toString() }
            }
        }

    /**
     * The model of each table in [component], in order.
     */
    protected fun tableModelsIn(component: JComponent): List<ListTableModel<*>> =
        componentsIn(component, JTable::class.java).map { it.model as ListTableModel<*> }

    // A dialog has no content pane in a headless test, so its panel is reached
    // through the component it focuses.
    private fun panelOf(dialog: DialogWrapper): JComponent =
        dialog.preferredFocusedComponent!!.parent as JComponent

    private fun showingLabels(panel: JComponent): List<JLabel> =
        panel.components
            .filterIsInstance<JLabel>()
            .filter { it.isVisible }

    /**
     * Opens [file] in the editor, placing the caret at its `<caret>` marker.
     */
    protected fun configure(file: PsiFile): PsiFile {
        myFixture.configureFromExistingVirtualFile(file.virtualFile)
        return myFixture.file
    }
}
