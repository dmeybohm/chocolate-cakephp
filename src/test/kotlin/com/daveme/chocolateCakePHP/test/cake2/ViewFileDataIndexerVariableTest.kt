package com.daveme.chocolateCakePHP.test.cake2

import com.daveme.chocolateCakePHP.view.template.index.ViewFileDataIndexer
import com.daveme.chocolateCakePHP.view.template.index.ViewReferenceData
import com.intellij.psi.PsiFile
import com.intellij.util.indexing.FileContentImpl

/**
 * The view file index of template names given through local variables.
 */
class ViewFileDataIndexerVariableTest : Cake2BaseTestCase() {

    override fun setUpTestFiles() {
    }

    private fun indexOf(file: PsiFile): Map<String, List<ViewReferenceData>> =
        ViewFileDataIndexer.map(FileContentImpl.createByFile(file.virtualFile, project))

    // The keys of an action, which include its default view Movie/index:
    private fun keysOfAction(body: String, parameters: String = ""): Set<String> =
        indexOf(controller(members = "public function index($parameters) {\n$body\n}")).keys

    fun `test variable assigned a literal resolves in render`() {
        val keys = keysOfAction("""
            ${'$'}template = 'artist';
            ${'$'}this->render(${'$'}template);
        """)
        assertEquals(setOf("Movie/index", "Movie/artist"), keys)
    }

    fun `test variable assigned a literal resolves in view property`() {
        val keys = keysOfAction("""
            ${'$'}template = 'artist';
            ${'$'}this->view = ${'$'}template;
        """)
        assertEquals(setOf("Movie/index", "Movie/artist"), keys)
    }

    fun `test variable assigned a literal resolves in view path property`() {
        val keys = keysOfAction("""
            ${'$'}path = 'Shared';
            ${'$'}this->viewPath = ${'$'}path;
            ${'$'}this->view = 'artist';
        """)
        assertEquals(setOf("Movie/index", "Shared/index", "Movie/artist", "Shared/artist"), keys)
    }

    fun `test assignments in both branches of an if else are collected`() {
        val keys = keysOfAction("""
            if (${'$'}this->request->is('ajax')) {
                ${'$'}template = 'one';
            } else {
                ${'$'}template = 'two';
            }
            ${'$'}this->view = ${'$'}template;
        """)
        assertEquals(setOf("Movie/index", "Movie/one", "Movie/two"), keys)
    }

    fun `test ternary of two variables resolves both`() {
        val keys = keysOfAction("""
            ${'$'}one = 'one';
            ${'$'}two = 'two';
            ${'$'}this->view = ${'$'}this->request->is('ajax') ? ${'$'}one : ${'$'}two;
        """)
        assertEquals(setOf("Movie/index", "Movie/one", "Movie/two"), keys)
    }

    fun `test variable assigned a ternary resolves both branches`() {
        val keys = keysOfAction("""
            ${'$'}template = ${'$'}this->request->is('ajax') ? 'one' : 'two';
            ${'$'}this->render(${'$'}template);
        """)
        assertEquals(setOf("Movie/index", "Movie/one", "Movie/two"), keys)
    }

    fun `test variable assigned another variable resolves through the chain`() {
        val keys = keysOfAction("""
            ${'$'}first = 'artist';
            ${'$'}second = ${'$'}first;
            ${'$'}this->view = ${'$'}second;
        """)
        assertEquals(setOf("Movie/index", "Movie/artist"), keys)
    }

    fun `test assignment after the use is ignored`() {
        val keys = keysOfAction("""
            ${'$'}template = 'one';
            ${'$'}this->render(${'$'}template);
            ${'$'}template = 'two';
        """)
        assertEquals(setOf("Movie/index", "Movie/one"), keys)
    }

    fun `test assignment inside a closure is ignored`() {
        val keys = keysOfAction("""
            ${'$'}template = 'outer';
            ${'$'}callback = function () use (&${'$'}template) {
                ${'$'}template = 'inner';
            };
            ${'$'}this->view = ${'$'}template;
        """)
        assertEquals(setOf("Movie/index", "Movie/outer"), keys)
    }

    fun `test method parameter yields no template`() {
        val keys = keysOfAction("""
            ${'$'}this->render(${'$'}template);
        """, parameters = "\$template")
        assertEquals(setOf("Movie/index"), keys)
    }

    fun `test self referencing assignment terminates`() {
        val keys = keysOfAction("""
            ${'$'}template = ${'$'}template ?: 'fallback';
            ${'$'}this->view = ${'$'}template;
        """)
        assertEquals(setOf("Movie/index", "Movie/fallback"), keys)
    }

    fun `test mutually referencing assignments terminate`() {
        val keys = keysOfAction("""
            ${'$'}a = 'artist';
            ${'$'}b = ${'$'}a;
            ${'$'}a = ${'$'}b;
            ${'$'}this->view = ${'$'}a;
        """)
        assertEquals(setOf("Movie/index", "Movie/artist"), keys)
    }

    fun `test compound assignment is ignored`() {
        val keys = keysOfAction("""
            ${'$'}template = 'one';
            ${'$'}template .= '_more';
            ${'$'}this->view = ${'$'}template;
        """)
        assertEquals(setOf("Movie/index", "Movie/one"), keys)
    }

    fun `test this is never resolved as a variable`() {
        val keys = keysOfAction("""
            ${'$'}this->render(${'$'}this);
        """)
        assertEquals(setOf("Movie/index"), keys)
    }

    fun `test variable resolves in element call at view file scope`() {
        // The element directory must exist for the element path prefix to resolve
        template("Elements/breadcrumb")
        val view = template("Movie/index", "\$name = 'sidebar';\necho \$this->element(\$name);")
        assertEquals(setOf("Elements/sidebar"), indexOf(view).keys)
    }

    fun `test the same name from several assignments is indexed once per use`() {
        val index = indexOf(controller(body = """
            ${'$'}template = 'artist';
            if (${'$'}this->request->is('ajax')) {
                ${'$'}template = 'artist';
            }
            ${'$'}this->render(${'$'}template);
        """.trimIndent()))
        assertEquals(1, index["Movie/artist"]!!.size)
    }

    fun `test the same name from both branches of a ternary is indexed once`() {
        val index = indexOf(controller(body = "\$this->view = \$this->request->is('ajax') ? 'artist' : 'artist';"))
        assertEquals(1, index["Movie/artist"]!!.size)
    }
}
