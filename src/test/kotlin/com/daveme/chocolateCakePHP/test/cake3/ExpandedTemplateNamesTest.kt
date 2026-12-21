package com.daveme.chocolateCakePHP.test.cake3

import com.daveme.chocolateCakePHP.CakeThreePluginConfig
import com.daveme.chocolateCakePHP.Settings
import com.daveme.chocolateCakePHP.cake.actionNamesFromControllerMethod
import com.daveme.chocolateCakePHP.view.ClassTemplateLookup
import com.daveme.chocolateCakePHP.view.templateKeysOf
import com.daveme.chocolateCakePHP.cake.templateNamesFromExpression
import com.daveme.chocolateCakePHP.controller.ControllerMethodLineMarker
import com.daveme.chocolateCakePHP.controller.NavigateToViewPopupHandler
import com.daveme.chocolateCakePHP.view.CellGotoDeclarationHandler
import com.daveme.chocolateCakePHP.view.ElementGotoDeclarationHandler
import com.daveme.chocolateCakePHP.view.MissingCell
import com.daveme.chocolateCakePHP.view.MissingViewFileInspection
import com.daveme.chocolateCakePHP.view.TemplateGotoDeclarationHandler
import com.daveme.chocolateCakePHP.view.ViewFileLineMarker
import com.daveme.chocolateCakePHP.view.viewfileindex.ElementType
import com.daveme.chocolateCakePHP.view.viewfileindex.ViewFileDataIndexer
import com.daveme.chocolateCakePHP.view.viewfileindex.ViewFileIndexService
import com.daveme.chocolateCakePHP.view.viewvariableindex.ViewVariableASTDataIndexer
import com.daveme.chocolateCakePHP.view.viewvariableindex.elementDataKey
import com.intellij.codeInsight.daemon.LineMarkerInfo
import com.intellij.lang.annotation.HighlightSeverity
import com.intellij.openapi.application.ReadAction
import com.intellij.psi.PsiElement
import com.intellij.psi.PsiFile
import com.intellij.psi.util.PsiTreeUtil
import com.intellij.util.indexing.FileContentImpl
import com.jetbrains.php.lang.psi.elements.Method
import com.jetbrains.php.lang.psi.elements.MethodReference
import com.jetbrains.php.lang.psi.elements.Variable

class ExpandedTemplateNamesTest : Cake3BaseTestCase() {

    override fun setUpTestFiles() {
        // The index names a cell class's template directory by what it finds when it runs:
        template("Movie/index")
        myFixture.configureByFiles(
            "cake3/src/Controller/AppController.php",
            "cake3/src/View/AppView.php",
            "cake3/src/View/Cell/InventoryCell.php",
        )
        // A controller's templates are looked for only in a templates directory that exists:
        writeFile("$templatesDirectory/.keep", "")
        myFixture.enableInspections(MissingViewFileInspection())
    }

    private fun callOf(file: PsiFile, methodName: String): MethodReference =
        PsiTreeUtil.findChildrenOfType(file, MethodReference::class.java).first { it.name == methodName }

    private var templateCount = 0

    // The names of the element() call in [code], which the markers and the index must agree on:
    private fun elementNames(code: String): Set<String> {
        val file = template("Movie/index${templateCount++}", code)
        val names = templateNamesFromExpression(callOf(file, "element").parameters.first()).toSet()
        val indexed = ViewFileDataIndexer.map(FileContentImpl.createByFile(file.virtualFile, project)).keys
            .filter { it.startsWith("Element/") }
            .map { it.removePrefix("Element/") }
            .toSet()
        assertEquals("the index reads the same names", names, indexed)
        return names
    }

    private fun thisOf(file: PsiFile, methodName: String): PsiElement {
        var receiver: PsiElement? = callOf(file, methodName)
        while (receiver is MethodReference) {
            receiver = receiver.classReference
        }
        return (receiver as Variable).firstChild
    }

    private fun viewMarker(file: PsiFile, methodName: String): LineMarkerInfo<*> =
        calculateLineMarkers(thisOf(file, methodName), ViewFileLineMarker::class).single()

    private fun controllerMarker(file: PsiFile, methodName: String): LineMarkerInfo<*> =
        calculateLineMarkers(thisOf(file, methodName), ControllerMethodLineMarker::class).single()

    private fun targets(marker: LineMarkerInfo<*>): Set<String> =
        gotoRelatedItems(marker)
            .mapNotNull { (it.element as? PsiFile)?.virtualFile?.path?.substringAfter("/src/cake3/") }
            .toSet()

    private fun creates(marker: LineMarkerInfo<*>): Set<String> {
        val paths = (marker.navigationHandler as NavigateToViewPopupHandler).allViewPaths
        return (paths.defaultViewPaths + paths.otherViewPaths).map { it.fullPath.substringAfter("cake3/") }.toSet()
    }

    // The highlighted text and the message of each missing view file warning:
    private fun warnings(file: PsiFile): List<Pair<String, String?>> {
        configure(file)
        return myFixture.doHighlighting(HighlightSeverity.WEAK_WARNING)
            .filter { it.description?.startsWith("View file") == true }
            .map { it.text to it.description }
    }

    private fun gotoPaths(): Set<String> =
        gotoTargets<ElementGotoDeclarationHandler>()
            .map { it.containingFile.virtualFile.path.substringAfter("/src/cake3/") }
            .toSet()

    private fun elementReferences(key: String): List<String> = ReadAction.compute<List<String>, Nothing> {
        ViewFileIndexService.referencingElementsInSmartReadAction(project, key)
            .filter { it.elementType == ElementType.METHOD_REFERENCE }
            .mapNotNull { (it.psiElement as? MethodReference)?.text }
    }

    private val wideOrNarrow = "\$type = \$wide ? 'wide' : 'narrow';\n"

    // The index

    fun `test the index records a reference to each expanded name`() {
        val keys = ViewFileDataIndexer.map(
            FileContentImpl.createByFile(template("Movie/index", wideOrNarrow + "echo \$this->element(\"cards/\$type\");").virtualFile, project)
        ).keys
        assertContainsElements(keys, "Element/cards/wide", "Element/cards/narrow")
    }

    fun `test an expanded element is found as referenced from the call`() {
        configure(template("Movie/index", wideOrNarrow + "echo \$this->element(\"cards/\$type\");"))
        assertEquals(listOf("\$this->element(\"cards/\$type\")"), elementReferences("Element/cards/wide"))
    }

    fun `test an element's data keys are attached to each expanded name`() {
        val file = template("Movie/index", wideOrNarrow + "echo \$this->element(\"cards/\$type\", ['x' => 1]);")
        val keys = ViewVariableASTDataIndexer.map(FileContentImpl.createByFile(file.virtualFile, project)).keys
        assertContainsElements(keys, elementDataKey("Element/cards/wide"), elementDataKey("Element/cards/narrow"))
    }

    // The markers

    fun `test an element marker targets the existing name and offers the missing one`() {
        template("Element/cards/wide")
        val marker = viewMarker(template("Movie/index", wideOrNarrow + "echo \$this->element(\"cards/\$type\");"), "element")
        assertEquals(setOf("src/Template/Element/cards/wide.ctp"), targets(marker))
        assertContainsElements(creates(marker), "src/Template/Element/cards/narrow.ctp")
    }

    fun `test a render in a controller is expanded`() {
        template("Movie/report_summary")
        val file = controller("Movie", body = "\$type = 'summary';\n\$this->render(\"report_\$type\");")
        assertEquals(setOf("src/Template/Movie/report_summary.ctp"), targets(controllerMarker(file, "render")))
    }

    fun `test a setTemplate in a controller is expanded`() {
        template("Movie/report_summary")
        val file = controller("Movie", body = "\$type = 'summary';\n\$this->viewBuilder()->setTemplate(\"report_\$type\");")
        assertEquals(setOf("src/Template/Movie/report_summary.ctp"), targets(controllerMarker(file, "setTemplate")))
    }

    // The forms of a hole

    fun `test a braced hole is expanded`() {
        assertEquals(setOf("cards/wide"), elementNames("\$type = 'wide';\necho \$this->element(\"cards/{\$type}\");"))
        assertEquals(setOf("cards/wide"), elementNames("\$type = 'wide';\necho \$this->element(\"cards/\${type}\");"))
    }

    fun `test a heredoc is expanded`() {
        assertEquals(setOf("cards/wide"), elementNames("\$type = 'wide';\necho \$this->element(<<<EOT\ncards/\$type\nEOT\n);"))
    }

    fun `test a hole at the start is expanded`() {
        assertEquals(setOf("wide/card"), elementNames("\$dir = 'wide';\necho \$this->element(\"\$dir/card\");"))
    }

    fun `test two holes give every combination`() {
        assertEquals(
            setOf("a/wide", "a/narrow", "b/wide", "b/narrow"),
            elementNames("\$dir = \$x ? 'a' : 'b';\n$wideOrNarrow" + "echo \$this->element(\"\$dir/\$type\");")
        )
    }

    // Nesting

    fun `test a hole whose variable is a match is expanded`() {
        assertEquals(
            setOf("cards/wide", "cards/narrow"),
            elementNames("\$type = match (\$x) { 1 => 'wide', default => 'narrow' };\necho \$this->element(\"cards/\$type\");")
        )
    }

    fun `test a hole whose variable is another variable is expanded`() {
        assertEquals(
            setOf("cards/wide"),
            elementNames("\$size = 'wide';\n\$type = \$size;\necho \$this->element(\"cards/\$type\");")
        )
    }

    fun `test a hole whose variable is another interpolated string is expanded`() {
        assertEquals(
            setOf("cards/x_wide"),
            elementNames("\$size = 'wide';\n\$type = \"x_\$size\";\necho \$this->element(\"cards/\$type\");")
        )
    }

    // Unknown holes

    fun `test a hole that is not a plain variable gives nothing`() {
        assertEmpty(elementNames("echo \$this->element(\"cards/\$card->type\");"))
        assertEmpty(elementNames("echo \$this->element(\"cards/{\$this->type()}\");"))
        assertEmpty(elementNames("echo \$this->element(\"cards/\$card[0]\");"))
    }

    fun `test a hole with one unknown assignment gives the known name and no warning`() {
        val file = template("Movie/index", "\$type = 'wide';\nif (\$x) { \$type = \$other; }\necho \$this->element(\"cards/\$type\");")
        assertEquals(setOf("src/Template/Element/cards/wide.ctp"), creates(viewMarker(file, "element")))
        assertEmpty(warnings(file))
    }

    fun `test a variable in it twice gives nothing`() {
        val type = "\$type = \$x ? 'wide' : 'narrow';\n"
        assertEmpty(elementNames(type + "echo \$this->element(\"cards/\$type/\$type\");"))
        assertEmpty(elementNames(type + "echo \$this->element(\$type . '/' . \$type);"))
        assertEmpty(elementNames(type + "echo \$this->element(\"cards/\$type\" . \"/\$type\");"))
    }

    fun `test holes with more combinations than the limit give nothing`() {
        val three = "match (\$x) { 1 => 'a', 2 => 'b', default => 'c' }"
        assertEmpty(elementNames("\$a = $three;\n\$b = $three;\necho \$this->element(\"\$a/\$b\");"))
    }

    fun `test holes with as many combinations as the limit are expanded`() {
        val four = "match (\$x) { 1 => 'a', 2 => 'b', 3 => 'c', default => 'd' }"
        assertEquals(8, elementNames("\$a = \$y ? 'p' : 'q';\n\$b = $four;\necho \$this->element(\"\$a/\$b\");").size)
    }

    fun `test an empty value leaves out a name ending in a slash`() {
        assertEquals(setOf("cards/wide"), elementNames("\$type = \$x ? '' : 'wide';\necho \$this->element(\"cards/\$type\");"))
    }

    fun `test an empty value is kept inside a name`() {
        assertEquals(
            setOf("cards/row", "cards/widerow"),
            elementNames("\$type = \$x ? '' : 'wide';\necho \$this->element(\"cards/{\$type}row\");")
        )
    }

    fun `test an empty value gives no warning for the name ending in a slash`() {
        assertEquals(
            listOf("\"cards/\$type\"" to "View file 'Element/cards/wide.ctp' not found"),
            warnings(template("Movie/index", "\$type = \$x ? '' : 'wide';\necho \$this->element(\"cards/\$type\");"))
        )
    }

    fun `test a number is not a value`() {
        assertEmpty(elementNames("\$columns = 3;\necho \$this->element(\"grid_\$columns\");"))
    }

    fun `test a hole of its own variable ends`() {
        assertEmpty(elementNames("\$type = \"x_\$type\";\necho \$this->element(\$type);"))
        assertEquals(setOf("a", "x_a"), elementNames("\$type = 'a';\n\$type = \"x_\$type\";\necho \$this->element(\$type);"))
    }

    fun `test a hole takes the longest variable name`() {
        assertEmpty(elementNames("\$type = 'wide';\necho \$this->element(\"cards/\$type_card\");"))
    }

    fun `test a plain heredoc is read by the index as by the marker`() {
        assertEquals(setOf("sidebar"), elementNames("echo \$this->element(<<<EOT\nsidebar\nEOT\n);"))
    }

    fun `test a plugin hole names the plugin's element`() {
        configurePlugin(CakeThreePluginConfig(pluginName = "Blog", namespace = "\\Blog", pluginPath = "plugins/Blog"))
        template("Element/card", directory = "cake3/plugins/Blog/src/Template")
        val file = template("Movie/index", "\$plugin = 'Blog';\necho \$this->element(\"\$plugin.card\");")
        assertEquals(setOf("plugins/Blog/src/Template/Element/card.ctp"), targets(viewMarker(file, "element")))
    }

    // The inspection

    fun `test each missing expanded file is reported on the literal`() {
        assertEquals(
            setOf(
                "\"cards/\$type\"" to "View file 'Element/cards/wide.ctp' not found",
                "\"cards/\$type\"" to "View file 'Element/cards/narrow.ctp' not found",
            ),
            warnings(template("Movie/index", wideOrNarrow + "echo \$this->element(\"cards/\$type\");")).toSet()
        )
    }

    fun `test the fix creates the expanded file`() {
        configure(template("Movie/index", wideOrNarrow + "echo \$this->element(\"car<caret>ds/\$type\");"))
        myFixture.launchAction(myFixture.findSingleIntention("Create view file 'Element/cards/narrow.ctp'"))
        assertEquals("<?php", textOf("cake3/src/Template/Element/cards/narrow.ctp"))
    }

    fun `test a replaced value is not reported`() {
        assertEquals(
            listOf("\"cards/\$type\"" to "View file 'Element/cards/wide.ctp' not found"),
            warnings(template("Movie/index", "\$type = 'old';\n\$type = 'wide';\necho \$this->element(\"cards/\$type\");"))
        )
    }

    fun `test a missing expanded file through a variable is reported on the literal`() {
        assertEquals(
            listOf("\"cards/\$type\"" to "View file 'Element/cards/wide.ctp' not found"),
            warnings(template("Movie/index", "\$type = 'wide';\n\$name = \"cards/\$type\";\necho \$this->element(\$name);"))
        )
    }

    fun `test a replaced value through a variable is not reported`() {
        assertEquals(
            listOf("\"cards/\$type\"" to "View file 'Element/cards/wide.ctp' not found"),
            warnings(template("Movie/index", "\$type = 'old';\n\$type = 'wide';\n\$name = \"cards/\$type\";\necho \$this->element(\$name);"))
        )
    }

    fun `test a known interpolated setTemplatePath does not silence the method`() {
        val file = controller("Movie", body = """
            ${'$'}y = 'a';
            ${'$'}this->viewBuilder()->setTemplatePath("x_${'$'}y");
            ${'$'}this->render('missing');
        """.trimIndent())
        assertEquals(listOf("'missing'" to "View file 'x_a/missing.ctp' not found"), warnings(file))
    }

    // Template paths

    fun `test a known interpolated setTemplatePath adds its paths`() {
        val file = controller("Movie", members = """
            public function viewAll() {
                ${'$'}y = 'a';
                ${'$'}this->viewBuilder()->setTemplatePath("x_${'$'}y");
            }
        """.trimIndent())
        val method = PsiTreeUtil.findChildrenOfType(file, Method::class.java).first { it.name == "viewAll" }
        val settings = Settings.getInstance(project)
        val keys = ClassTemplateLookup.of(project, settings, file)!!
            .templateKeysOf(actionNamesFromControllerMethod(method, isAction = true)!!, settings).map { it.key }
        assertContainsElements(keys, "x_a/view_all")
    }

    // Goto

    fun `test goto on the literal gives the files of every expanded name`() {
        template("Element/cards/wide")
        template("Element/cards/narrow")
        configure(template("Movie/index", wideOrNarrow + "echo \$this->element(\"car<caret>ds/\$type\");"))
        assertEquals(setOf("src/Template/Element/cards/wide.ctp", "src/Template/Element/cards/narrow.ctp"), gotoPaths())
    }

    fun `test goto on the variable inside the literal is left to the variable`() {
        template("Element/cards/wide")
        configure(template("Movie/index", "\$type = 'wide';\necho \$this->element(\"cards/\$ty<caret>pe\");"))
        assertNoGotoTargets<ElementGotoDeclarationHandler>()
    }

    fun `test goto on an expanded render in a controller`() {
        template("Movie/report_summary")
        configure(controller("Movie", body = "\$type = 'summary';\n\$this->render(\"rep<caret>ort_\$type\");"))
        assertGoesToFilename<TemplateGotoDeclarationHandler>("report_summary.ctp")
    }

    // Cells

    fun `test an expanded cell name gets a marker`() {
        template("Cell/Inventory/display")
        val file = template("Movie/index", "\$x = 'tory';\necho \$this->cell(\"Inven\$x\");")
        assertEquals(setOf("src/Template/Cell/Inventory/display.ctp"), targets(viewMarker(file, "cell")))
    }

    fun `test an expanded cell name is not missing`() {
        val file = template("Movie/index", "\$x = 'Box';\necho \$this->cell(\"Gadget\$x\");")
        assertNull(MissingCell.of(callOf(file, "cell")))
    }

    fun `test goto on an expanded cell name gives no targets`() {
        configure(template("Movie/index", "\$x = 'tory';\necho \$this->cell(\"Inv<caret>en\$x\");"))
        assertNoGotoTargets<CellGotoDeclarationHandler>()
    }

    fun `test an expanded render on a cell targets its template`() {
        template("Cell/Inventory/display")
        template("Cell/Inventory/compact")
        val file = template("Movie/index", "\$x = 'pact';\necho \$this->cell('Inventory')->render(\"com\$x\");")
        assertEquals(setOf("src/Template/Cell/Inventory/compact.ctp"), targets(viewMarker(file, "cell")))
    }

    fun `test an expanded render on a cell is indexed under its template`() {
        configure(template("Movie/index", "\$x = 'pact';\necho \$this->cell('Inventory')->render(\"com\$x\");"))
        val references = ReadAction.compute<List<String>, Nothing> {
            ViewFileIndexService.referencingElementsInSmartReadAction(project, "Cell/Inventory/compact")
                .filter { it.elementType == ElementType.CELL_RENDER }
                .mapNotNull { it.psiElement?.text }
        }
        assertNotEmpty(references)
    }

    // Concatenation

    fun `test a concatenation is expanded`() {
        assertEquals(setOf("cards/wide"), elementNames("\$type = 'wide';\necho \$this->element('cards/' . \$type);"))
        assertEquals(setOf("cards/wide/row"), elementNames("\$type = 'wide';\necho \$this->element('cards/' . \$type . '/row');"))
        assertEquals(
            setOf("cards/wide", "cards/narrow"),
            elementNames("echo \$this->element('cards/' . (\$wide ? 'wide' : 'narrow'));")
        )
    }

    fun `test a concatenation before a ternary is its condition`() {
        assertEquals(setOf("a", "b"), elementNames("echo \$this->element('cards/' . \$wide ? 'a' : 'b');"))
    }

    fun `test a missing file of a concatenation is reported on the concatenation`() {
        assertEquals(
            listOf("'cards/' . \$type" to "View file 'Element/cards/wide.ctp' not found"),
            warnings(template("Movie/index", "\$type = 'wide';\necho \$this->element('cards/' . \$type);"))
        )
    }

    fun `test a replaced value of a concatenation is not reported`() {
        assertEquals(
            listOf("'cards/' . \$type" to "View file 'Element/cards/wide.ctp' not found"),
            warnings(template("Movie/index", "\$type = 'old';\n\$type = 'wide';\necho \$this->element('cards/' . \$type);"))
        )
    }

    fun `test the fix creates the file of a concatenation`() {
        configure(template("Movie/index", "\$type = 'wide';\necho \$this->element('car<caret>ds/' . \$type);"))
        myFixture.launchAction(myFixture.findSingleIntention("Create view file 'Element/cards/wide.ctp'"))
        assertEquals("<?php", textOf("cake3/src/Template/Element/cards/wide.ctp"))
    }

    fun `test goto on a string operand of a concatenation`() {
        template("Element/cards/wide")
        template("Element/cards/narrow")
        configure(template("Movie/index", "echo \$this->element('car<caret>ds/' . (\$wide ? 'wide' : 'narrow'));"))
        assertEquals(setOf("src/Template/Element/cards/wide.ctp", "src/Template/Element/cards/narrow.ctp"), gotoPaths())
    }

    fun `test goto on a branch inside a concatenation goes to its name`() {
        template("Element/cards/wide")
        template("Element/cards/narrow")
        configure(template("Movie/index", "echo \$this->element('cards/' . (\$wide ? 'wi<caret>de' : 'narrow'));"))
        assertEquals(setOf("src/Template/Element/cards/wide.ctp"), gotoPaths())
    }

    fun `test goto on a cell name in a concatenation gives no targets`() {
        configure(template("Movie/index", "\$x = 'tory';\necho \$this->cell('Inv<caret>en' . \$x);"))
        assertNoGotoTargets<CellGotoDeclarationHandler>()
    }
}
