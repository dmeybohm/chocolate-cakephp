package com.daveme.chocolateCakePHP.test.cake5

import com.daveme.chocolateCakePHP.core.CakeThreeAndLaterPluginConfig
import com.daveme.chocolateCakePHP.view.asset.AssetGotoDeclarationHandler
import com.daveme.chocolateCakePHP.view.element.ElementGotoDeclarationHandler
import com.daveme.chocolateCakePHP.view.template.TemplateGotoDeclarationHandler

class PluginSupportTest : Cake5BaseTestCase() {

    override fun setUpTestFiles() {
        myFixture.configureByFiles(
            "cake5/src5/Controller/AppController.php",
            "cake5/src5/Controller/MovieController.php",
            "cake5/src5/View/AppView.php",
            "cake5/templates/Movie/artist.php",
            "cake5/webroot/css/movie.css",
            "cake5/webroot/js/movie.js",
            "cake5/plugins/TestPlugin/webroot/css/plugin_style.css",
            "cake5/plugins/TestPlugin/webroot/js/plugin_script.js",
            "cake5/plugins/TestPlugin/templates/element/sidebar.php",
            "cake5/plugins/TestPlugin/templates/TestController/index.php",
            "cake5/plugins/TestPluginExtra/templates/element/extra_sidebar.php",
            "cake5/plugins/TestPluginExtra/templates/TestController/index.php",
        )
        // Images open in no text editor, so they are copied rather than configured
        listOf(
            "cake5/webroot/img/pluginIcon.svg",
            "cake5/plugins/TestPlugin/webroot/img/plugin_logo.png",
        ).forEach { myFixture.copyFileToProject(it) }
    }

    override fun setUp() {
        super.setUp()

        // Configure the TestPlugin
        updateSettings {
            pluginConfigs = listOf(
                CakeThreeAndLaterPluginConfig(
                    pluginName = "TestPlugin",
                    namespace = "\\TestPlugin",
                    pluginPath = "plugins/TestPlugin",
                    srcPath = "src",
                    assetPath = "webroot"
                ),
                CakeThreeAndLaterPluginConfig(
                    pluginName = "TestPluginExtra",
                    namespace = "\\TestPluginExtra",
                    pluginPath = "plugins/TestPluginExtra",
                    srcPath = "src",
                    assetPath = "webroot"
                )
            )
        }
    }

    fun `test element of a plugin with no template directory goes nowhere`() {
        updateSettings {
            pluginConfigs = listOf(
                CakeThreeAndLaterPluginConfig(pluginName = "NoTemplates", pluginPath = "plugins/NoTemplates")
            )
        }

        configure(template("Movie/artist", """
        ${'$'}this->element('<caret>NoTemplates.sidebar');
        """.trimIndent()))
        val targets = gotoDeclarationHandlerTargets(ElementGotoDeclarationHandler())
        assertNotNull(targets)
        assertEmpty(targets!!)
    }

    fun `test render of a plugin with no template directory goes nowhere`() {
        updateSettings {
            pluginConfigs = listOf(
                CakeThreeAndLaterPluginConfig(pluginName = "NoTemplates", pluginPath = "plugins/NoTemplates")
            )
        }

        configure(writeFile("cake5/src5/Controller/MovieController.php", """
        <?php
        namespace App\Controller;

        class MovieController extends AppController
        {
            public function artist() {
                ${'$'}this->render('<caret>NoTemplates.TestController/index');
            }
        }
        """.trimIndent()))
        val targets = gotoDeclarationHandlerTargets(TemplateGotoDeclarationHandler())
        assertNotNull(targets)
        assertEmpty(targets!!)
    }

    // ========== Asset Navigation Tests ==========

    fun `test can go to plugin css assets`() {
        configure(template("Movie/artist", """
        ${'$'}this->Html->css('<caret>TestPlugin.plugin_style');
        """.trimIndent()))
        val handler = AssetGotoDeclarationHandler()
        assertGotoDeclarationHandlerGoesToFilename(handler, "plugin_style.css")
    }

    fun `test can go to plugin js assets`() {
        configure(template("Movie/artist", """
        ${'$'}this->Html->script('<caret>TestPlugin.plugin_script');
        """.trimIndent()))
        val handler = AssetGotoDeclarationHandler()
        assertGotoDeclarationHandlerGoesToFilename(handler, "plugin_script.js")
    }

    fun `test can go to plugin image assets`() {
        configure(template("Movie/artist", """
        ${'$'}this->Html->image('<caret>TestPlugin.plugin_logo.png');
        """.trimIndent()))
        val handler = AssetGotoDeclarationHandler()
        assertGotoDeclarationHandlerGoesToFilename(handler, "plugin_logo.png")
    }

    fun `test can go to plugin css assets in array`() {
        configure(template("Movie/artist", """
        ${'$'}this->Html->css(['<caret>TestPlugin.plugin_style']);
        """.trimIndent()))
        val handler = AssetGotoDeclarationHandler()
        assertGotoDeclarationHandlerGoesToFilename(handler, "plugin_style.css")
    }

    fun `test plugin prefix does not affect non-prefixed assets`() {
        configure(template("Movie/artist", """
        ${'$'}this->Html->css('<caret>movie');
        """.trimIndent()))
        val handler = AssetGotoDeclarationHandler()
        assertGotoDeclarationHandlerGoesToFilename(handler, "movie.css")
    }

    fun `test unknown plugin returns no results`() {
        configure(template("Movie/artist", """
        ${'$'}this->Html->css('<caret>UnknownPlugin.some_style');
        """.trimIndent()))
        val handler = AssetGotoDeclarationHandler()
        val targets = gotoDeclarationHandlerTargets(handler)
        assertNotNull(targets)
        assertEmpty(targets!!)
    }

    // ========== Element Navigation Tests ==========

    fun `test can go to plugin element`() {
        configure(template("Movie/artist", """
        echo ${'$'}this->element('<caret>TestPlugin.sidebar');
        """.trimIndent()))
        val handler = ElementGotoDeclarationHandler()
        assertGotoDeclarationHandlerGoesToFilename(handler, "sidebar.php")
    }

    fun `test plugin element with unknown plugin returns no results`() {
        configure(template("Movie/artist", """
        echo ${'$'}this->element('<caret>UnknownPlugin.sidebar');
        """.trimIndent()))
        val handler = ElementGotoDeclarationHandler()
        val targets = gotoDeclarationHandlerTargets(handler)
        assertNotNull(targets)
        assertEmpty(targets!!)
    }

    // ========== Template Navigation Tests ==========

    fun `test can go to plugin template from render`() {
        configure(writeFile("cake5/src5/Controller/MovieController.php", """
        <?php
        namespace App\Controller;

        class MovieController extends AppController {
            public function index() {
                ${'$'}this->render('<caret>TestPlugin.TestController/index');
            }
        }
        """.trimIndent()))
        val handler = TemplateGotoDeclarationHandler()
        assertGotoDeclarationHandlerGoesToFilename(handler, "index.php")
    }

    fun `test can go to plugin template from setTemplate`() {
        configure(writeFile("cake5/src5/Controller/MovieController.php", """
        <?php
        namespace App\Controller;

        class MovieController extends AppController {
            public function index() {
                ${'$'}this->viewBuilder()->setTemplate('<caret>TestPlugin.TestController/index');
            }
        }
        """.trimIndent()))
        val handler = TemplateGotoDeclarationHandler()
        assertGotoDeclarationHandlerGoesToFilename(handler, "index.php")
    }

    fun `test plugin template with unknown plugin returns no results`() {
        configure(writeFile("cake5/src5/Controller/MovieController.php", """
        <?php
        namespace App\Controller;

        class MovieController extends AppController {
            public function index() {
                ${'$'}this->render('<caret>UnknownPlugin.TestController/index');
            }
        }
        """.trimIndent()))
        val handler = TemplateGotoDeclarationHandler()
        val targets = gotoDeclarationHandlerTargets(handler)
        assertNotNull(targets)
        assertEmpty(targets!!)
    }

    // ========== Plugin Prefix Collision Tests ==========

    fun `test plugin template does not match prefix-colliding plugin`() {
        configure(writeFile("cake5/src5/Controller/MovieController.php", """
        <?php
        namespace App\Controller;

        class MovieController extends AppController {
            public function index() {
                ${'$'}this->render('<caret>TestPlugin.TestController/index');
            }
        }
        """.trimIndent()))
        val handler = TemplateGotoDeclarationHandler()
        val targets = gotoDeclarationHandlerTargets(handler)
        assertNotNull(targets)
        assertTrue("Should find exactly one target, not targets from TestPluginExtra", targets!!.size == 1)
        assertEquals("index.php", targets[0].containingFile.name)
        assertTrue("Should resolve to TestPlugin, not TestPluginExtra",
            targets[0].containingFile.virtualFile.path.contains("/TestPlugin/"))
        assertFalse("Should not resolve to TestPluginExtra",
            targets[0].containingFile.virtualFile.path.contains("/TestPluginExtra/"))
    }

    fun `test plugin element does not match prefix-colliding plugin`() {
        configure(template("Movie/artist", """
        echo ${'$'}this->element('<caret>TestPlugin.sidebar');
        """.trimIndent()))
        val handler = ElementGotoDeclarationHandler()
        val targets = gotoDeclarationHandlerTargets(handler)
        assertNotNull(targets)
        assertTrue("Should find exactly one target, not targets from TestPluginExtra", targets!!.size == 1)
        assertEquals("sidebar.php", targets[0].containingFile.name)
        assertTrue("Should resolve to TestPlugin, not TestPluginExtra",
            targets[0].containingFile.virtualFile.path.contains("/TestPlugin/"))
        assertFalse("Should not resolve to TestPluginExtra",
            targets[0].containingFile.virtualFile.path.contains("/TestPluginExtra/"))
    }

}
