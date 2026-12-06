package com.daveme.chocolateCakePHP.test.cake4


class ControllerSideHelperTest : Cake4BaseTestCase() {

    override val controllerParent = "\\Cake\\Controller\\Controller"

    private val movieHelper = "\\App\\View\\Helper\\MovieFormatterHelper"
    private val artistHelper = "\\App\\View\\Helper\\ArtistFormatterHelper"
    private val conventionHelper = "\\App\\View\\Helper\\FmtHelper"

    override fun setUpTestFiles() {
        writeFile("cake4/src4/View/Helper/MovieFormatterHelper.php", """
            <?php
            namespace App\View\Helper;
            class MovieFormatterHelper extends \Cake\View\Helper {}
            class ArtistFormatterHelper extends \Cake\View\Helper {}
        """.trimIndent())
    }

    private fun fmtTypesIn(path: String): Set<String> {
        configure(writeFile(path, "<?php\n\$this->F<caret>mt;\n"))
        return fieldTypeAtCaret()
    }

    fun `test a helper added through the view builder resolves in the template and a layout`() {
        controller(members = "public function index() { \$this->viewBuilder()->addHelper('Fmt', ['className' => 'MovieFormatter']); }")
        assertTrue(fmtTypesIn("cake4/templates/Movie/index.php").contains(movieHelper))
        assertTrue(fmtTypesIn("cake4/templates/layout/default.php").contains(movieHelper))
    }

    private fun fmtInInitialize(helperClass: String) =
        "public function initialize(): void { \$this->viewBuilder()->addHelper('Fmt', ['className' => '$helperClass']); }"

    fun `test a helper AppController adds in initialize settles the type in a subclass's template`() {
        controller(members = fmtInInitialize("MovieFormatter"), name = "App")
        controller(members = "public function index() {}", parent = "AppController")
        assertEquals(setOf(movieHelper), fmtTypesIn("cake4/templates/Movie/index.php"))
    }

    fun `test a layout unions the aliases without the convention type when every project controller settles it`() {
        controller(members = fmtInInitialize("MovieFormatter") + "\npublic function index() {}")
        controller(members = fmtInInitialize("ArtistFormatter") + "\npublic function index() {}", name = "Artist")
        assertEquals(setOf(movieHelper, artistHelper), fmtTypesIn("cake4/templates/layout/default.php"))
    }

    fun `test a helpers property on the view class is ignored`() {
        writeFile("cake4/src4/View/AppView.php", """
            <?php
            namespace App\View;
            class AppView extends \Cake\View\View {
                protected ${'$'}helpers = ['Fmt' => ['className' => 'MovieFormatter']];
            }
        """.trimIndent())
        controller(members = "public function index() {}")
        assertFalse(fmtTypesIn("cake4/templates/Movie/index.php").contains(movieHelper))
    }

    fun `test a helpers property on a controller is ignored`() {
        controller(members = """
            public ${'$'}helpers = ['Fmt' => ['className' => 'MovieFormatter']];
            public function index() {}
        """)
        assertFalse(fmtTypesIn("cake4/templates/Movie/index.php").contains(movieHelper))
    }
}
