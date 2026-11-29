package com.daveme.chocolateCakePHP.test.cake4

import com.daveme.chocolateCakePHP.test.configureByFilePathAndText
import com.intellij.codeInsight.lookup.LookupElementPresentation

class RouteTargetKeyCompletionTest : Cake4BaseTestCase() {

    private val targetKeys = arrayOf("controller", "action", "plugin", "prefix")
    private val urlKeys = arrayOf("_name", "_ext", "_full", "_base", "?", "#", "_host", "_port", "_scheme", "_https", "_ssl", "_path", "_method")

    override fun setUpTestFiles() {
        myFixture.configureByFiles(
            "cake4/src4/Controller/AppController.php",
            "cake4/src4/Controller/MovieController.php",
            "cake4/templates/Movie/artist.php",
        )
    }

    private fun routes(body: String): String = """
        <?php
        use Cake\Routing\RouteBuilder;
        return static function (RouteBuilder ${'$'}routes): void {
        $body
        };
        """.trimIndent()

    private fun completeRoutes(body: String): List<String>? {
        myFixture.configureByFilePathAndText("cake4/config/routes.php", routes(body))
        myFixture.completeBasic()
        return myFixture.lookupElementStrings
    }

    private fun completeTemplate(body: String): List<String>? {
        myFixture.configureByFilePathAndText("cake4/templates/Movie/artist.php", "<?php\n$body")
        myFixture.completeBasic()
        return myFixture.lookupElementStrings
    }

    private fun assertNoCompletions(result: List<String>?) {
        assertTrue("Expected no completions, got $result", result.isNullOrEmpty())
    }

    fun `test postLink offers the target keys and the URL keys in the key shape`() {
        val result = completeTemplate("""echo ${'$'}this->Form->postLink('Delete', ['<caret>' => '']);""")
        assertNotNull(result)
        assertSameElements(result!!, *targetKeys, *urlKeys)
    }

    fun `test Html link offers the target keys and the URL keys in the lone value shape`() {
        val result = completeTemplate("""echo ${'$'}this->Html->link('x', ['<caret>']);""")
        assertNotNull(result)
        assertSameElements(result!!, *targetKeys, *urlKeys)
    }

    fun `test the target keys come first`() {
        val result = completeTemplate("""echo ${'$'}this->Html->link('x', ['<caret>']);""")
        assertSameElements(result!!.take(4), *targetKeys)
    }

    fun `test special keys show what they are`() {
        completeTemplate("""echo ${'$'}this->Html->link('x', ['<caret>']);""")
        val element = myFixture.lookupElements!!.first { it.lookupString == "_name" }
        val presentation = LookupElementPresentation()
        element.renderElement(presentation)
        assertEquals("named route", presentation.typeText)
    }

    fun `test keys already in the array are not offered again`() {
        val result = completeTemplate("""echo ${'$'}this->Html->link('x', ['controller' => 'Movie', '_' => '', '<caret>' => '']);""")
        assertNotNull(result)
        assertDoesntContain(result!!, "controller", "_")
        assertContainsElements(result, "action", "_name")
    }

    fun `test the key being typed is still offered`() {
        val result = completeTemplate("""echo ${'$'}this->Html->link('x', ['_<caret>' => 'Movie']);""")
        assertNotNull(result)
        assertContainsElements(result!!, "_name", "_ext")
    }

    fun `test connect offers the target keys and _method`() {
        val result = completeRoutes("""${'$'}routes->connect('/x', ['<caret>' => '']);""")
        assertSameElements(result!!, *targetKeys, "_method")
    }

    fun `test a verb method offers only the target keys`() {
        val result = completeRoutes("""${'$'}routes->get('/x', ['<caret>' => '']);""")
        assertSameElements(result!!, *targetKeys)
    }

    fun `test a route builder redirect offers the target keys and the URL keys`() {
        val result = completeRoutes("""${'$'}routes->redirect('/x', ['<caret>' => '']);""")
        assertSameElements(result!!, *targetKeys, *urlKeys)
    }

    fun `test version specific keys`() {
        val result = completeTemplate("""echo ${'$'}this->Url->build(['_<caret>']);""")
        assertNotNull(result)
        assertContainsElements(result!!, "_https", "_ssl", "_path")
    }

    fun `test _ssl is marked deprecated`() {
        completeTemplate("""echo ${'$'}this->Url->build(['_<caret>']);""")
        val element = myFixture.lookupElements!!.first { it.lookupString == "_ssl" }
        val presentation = LookupElementPresentation()
        element.renderElement(presentation)
        assertEquals("https (deprecated in 4.5)", presentation.typeText)
    }

    fun `test the lone value shape after hash elements is accepted`() {
        val result = completeTemplate("""echo ${'$'}this->Html->link('x', ['controller' => 'Movie', '<caret>']);""")
        assertNotNull(result)
        assertContainsElements(result!!, "action", "_name")
        assertDoesntContain(result, "controller")
    }

    fun `test the lone value shape after a passed argument is not accepted`() {
        assertNoCompletions(completeTemplate("""echo ${'$'}this->Html->link('x', ['action' => 'view', 5, '<caret>']);"""))
        assertNoCompletions(completeTemplate("""echo ${'$'}this->Html->link('x', ['action' => 'view', ${'$'}id, '<caret>']);"""))
    }

    fun `test inserting controller in the lone value shape writes an empty value`() {
        completeTemplate("""echo ${'$'}this->Html->link('x', ['con<caret>']);""")
        myFixture.checkResult("<?php\necho \$this->Html->link('x', ['controller' => '<caret>']);")
    }

    fun `test inserting the query key in the lone value shape writes an array`() {
        completeTemplate("""echo ${'$'}this->Html->link('x', ['action' => 'view', '?<caret>']);""")
        myFixture.checkResult("<?php\necho \$this->Html->link('x', ['action' => 'view', '?' => [<caret>]]);")
    }

    fun `test inserting in the key shape only replaces the key`() {
        completeTemplate("""echo ${'$'}this->Html->link('x', ['con<caret>' => 'Movie']);""")
        myFixture.checkResult("<?php\necho \$this->Html->link('x', ['controller<caret>' => 'Movie']);")
    }

    fun `test an unrelated method's array offers nothing`() {
        assertNoCompletions(completeTemplate("""echo ${'$'}this->Html->image('x', ['<caret>' => '']);"""))
    }

    fun `test the options of postLink offer nothing`() {
        assertNoCompletions(completeTemplate("""echo ${'$'}this->Form->postLink('x', ['action' => 'delete'], ['<caret>' => '']);"""))
    }
}
