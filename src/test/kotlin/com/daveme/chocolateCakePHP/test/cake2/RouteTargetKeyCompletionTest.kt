package com.daveme.chocolateCakePHP.test.cake2

import com.daveme.chocolateCakePHP.test.configureByFilePathAndText

class RouteTargetKeyCompletionTest : Cake2BaseTestCase() {

    private val urlKeys = arrayOf("controller", "action", "plugin", "admin", "?", "#", "ext", "full_base", "base")

    override fun setUpTestFiles() {
        myFixture.configureByFiles(
            "cake2/app/Config/core.php",
            "cake2/app/Controller/AppController.php",
            "cake2/app/Controller/ArticlesController.php",
            "cake2/app/View/Articles/index.ctp",
        )
    }

    private fun completeIn(path: String, body: String): List<String>? {
        myFixture.configureByFilePathAndText(path, "<?php\n$body")
        myFixture.completeBasic()
        return myFixture.lookupElementStrings
    }

    private fun completeRoutes(body: String): List<String>? {
        configure(routes(body))
        return completionsOrNull()
    }

    private fun completeView(body: String): List<String>? = completeIn("cake2/app/View/Articles/index.ctp", body)

    private fun assertNoCompletions(result: List<String>?) {
        assertTrue("Expected no completions, got $result", result.isNullOrEmpty())
    }

    fun `test Router connect offers the prefix key and the prefix flags`() {
        val result = completeRoutes("""Router::connect('/x', array('<caret>' => ''));""")
        assertSameElements(result!!, "controller", "action", "plugin", "prefix", "admin")
    }

    fun `test Html link offers the prefix flags and the URL keys but not prefix`() {
        val result = completeView("""echo ${'$'}this->Html->link('x', array('<caret>'));""")
        assertSameElements(result!!, *urlKeys)
    }

    fun `test Router redirect offers the URL keys`() {
        val result = completeRoutes("""Router::redirect('/old', array('<caret>' => ''));""")
        assertSameElements(result!!, *urlKeys)
    }

    fun `test the lone value shape after a passed argument is not accepted`() {
        assertNoCompletions(completeView("""echo ${'$'}this->Html->link('x', array('action' => 'view', 5, '<caret>'));"""))
    }

    fun `test inserting a prefix flag in the lone value shape writes true`() {
        completeView("""echo ${'$'}this->Html->link('x', array('action' => 'index', 'adm<caret>'));""")
        myFixture.checkResult("<?php\necho \$this->Html->link('x', array('action' => 'index', 'admin' => true<caret>));")
    }

    fun `test inserting controller in the lone value shape writes an empty value`() {
        completeView("""echo ${'$'}this->Html->link('x', array('con<caret>'));""")
        myFixture.checkResult("<?php\necho \$this->Html->link('x', array('controller' => '<caret>'));")
    }

    fun `test an unrelated method's array offers nothing`() {
        assertNoCompletions(completeView("""echo ${'$'}this->Html->image('x', array('<caret>' => ''));"""))
    }
}
