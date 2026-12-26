package com.daveme.chocolateCakePHP.test.cake2

import com.daveme.chocolateCakePHP.configuredmember.ControllerComponentsGotoDeclarationHandler
import com.jetbrains.php.lang.psi.elements.PhpClass

class ConfiguredNameCompletionTest : Cake2BaseTestCase() {

    override fun setUpTestFiles() {
        listOf(
            "cake2/app/Controller/AppController.php",
            "cake2/app/Controller/Component/AppComponent.php",
            "cake2/app/Controller/Component/MovieMetadataComponent.php",
            "cake2/app/View/Helper/AppHelper.php",
            "cake2/app/View/Helper/MovieFormatterHelper.php",
            "cake2/app/Model/AppModel.php",
            "cake2/app/Model/Movie.php",
            "cake2/app/Model/Director.php",
        ).forEach { myFixture.copyFileToProject(it) }
        writeFile("cake2/app/Plugin/Probe/Controller/Component/GadgetComponent.php",
            "<?php\nclass GadgetComponent extends AppComponent {}\n")
        writeFile("cake2/app/Plugin/Probe/View/Helper/WidgetHelper.php",
            "<?php\nclass WidgetHelper extends AppHelper {}\n")
        writeFile("cake2/app/Plugin/Probe/Model/Gizmo.php",
            "<?php\nclass Gizmo extends AppModel {}\n")
    }

    private fun model(name: String, members: String) = sourceClass("Model/$name", members, "AppModel")

    fun `test the components property offers components with plugin ones named with their plugin`() {
        configure(controller(members = "public \$components = array('<caret>');"))
        val result = completions()
        assertContainsElements(result, "MovieMetadata", "Probe.Gadget")
        assertDoesntContain(result, "Gadget", "MovieFormatter", "Movie")
    }

    fun `test the components property offers the framework's components`() {
        configure(controller(members = "public \$components = array('<caret>');"))
        val result = completions()
        assertContainsElements(result, "Session", "Paginator")
        assertDoesntContain(result, "App")
    }

    fun `test a component's type text is its class`() {
        configure(controller(members = "public \$components = array('<caret>');"))
        completions()
        assertEquals("MovieMetadataComponent", typeTextOf("MovieMetadata"))
        assertEquals("GadgetComponent", typeTextOf("Probe.Gadget"))
    }

    fun `test the helpers property offers the app's, the framework's and the plugin's helpers`() {
        configure(controller(members = "public \$helpers = array('Html', '<caret>');"))
        val result = completions()
        assertContainsElements(result, "MovieFormatter", "Form", "Probe.Widget")
        assertDoesntContain(result, "Html", "Widget", "MovieMetadata")
    }

    fun `test the helpers property of a helper offers helpers`() {
        configure(helper("Probe", "public \$helpers = array('<caret>');"))
        assertContainsElements(completions(), "MovieFormatter", "Probe.Widget")
    }

    fun `test the uses property offers models`() {
        configure(controller(members = "public \$uses = array('Movie', '<caret>');"))
        val result = completions()
        assertContainsElements(result, "Director", "Probe.Gizmo")
        assertDoesntContain(result, "Movie", "Gizmo", "MovieMetadata")
    }

    fun `test loadModel offers models and leaves out those the controller uses`() {
        configure(controller(
            members = "public \$uses = array('Movie');",
            body = "\$this->loadModel('<caret>');",
        ))
        val result = completions()
        assertContainsElements(result, "Director", "Probe.Gizmo")
        assertDoesntContain(result, "Movie")
    }

    fun `test loadModel offers nothing in its second argument`() {
        assertNoCompletionsInController("\$this->loadModel('Movie', '<caret>');")
    }

    fun `test the uses property of a model offers nothing`() {
        configure(model("Probe", "public \$uses = array('<caret>');"))
        assertNoCompletions()
    }

    fun `test an association property offers models`() {
        for (property in listOf("belongsTo", "hasOne", "hasMany", "hasAndBelongsToMany")) {
            configure(model("Probe", "public \$$property = array('<caret>');"))
            val result = completions()
            assertContainsElements(result, "Movie", "Director", "Probe.Gizmo")
            assertDoesntContain(result, "MovieMetadata")
        }
    }

    fun `test the className of an association property entry`() {
        configure(model("Probe", "public \$hasMany = array('Film' => array('className' => '<caret>'));"))
        assertContainsElements(completions(), "Movie", "Probe.Gizmo")
    }

    fun `test an association property of a controller offers nothing`() {
        configure(controller(members = "public \$belongsTo = array('<caret>');"))
        assertNoCompletions()
    }

    fun `test bindModel offers models`() {
        configure(model("Probe", """
            public function probe()
            {
                ${'$'}this->bindModel(array('hasMany' => array('Movie', '<caret>')));
            }
        """))
        val result = completions()
        assertContainsElements(result, "Director", "Probe.Gizmo")
        assertDoesntContain(result, "Movie")
    }

    fun `test go to declaration on an association property`() {
        configure(model("Probe", "public \$belongsTo = array('Probe.Gi<caret>zmo');"))
        val targets = gotoTargets<ControllerComponentsGotoDeclarationHandler>()
        assertEquals(listOf("\\Gizmo"), targets.map { (it as PhpClass).fqn })
    }

    fun `test go to declaration on bindModel`() {
        configure(model("Probe", """
            public function probe()
            {
                ${'$'}this->bindModel(array('belongsTo' => array('Dir<caret>ector')));
            }
        """))
        val targets = gotoTargets<ControllerComponentsGotoDeclarationHandler>()
        assertEquals(listOf("\\Director"), targets.map { (it as PhpClass).fqn })
    }
}
