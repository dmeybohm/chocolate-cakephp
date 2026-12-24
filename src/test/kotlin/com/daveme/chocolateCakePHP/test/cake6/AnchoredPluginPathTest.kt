package com.daveme.chocolateCakePHP.test.cake6

import com.daveme.chocolateCakePHP.cake.ViewConventions
import com.daveme.chocolateCakePHP.cake.isInConfiguredPlugin
import com.daveme.chocolateCakePHP.core.CakeThreeAndLaterPluginConfig
import com.daveme.chocolateCakePHP.core.Settings
import com.daveme.chocolateCakePHP.core.effectivePluginName
import com.daveme.chocolateCakePHP.view.template.TemplateGotoDeclarationHandler
import com.daveme.chocolateCakePHP.view.template.controllerTemplateNames
import com.daveme.chocolateCakePHP.view.template.viewFileOf
import com.intellij.openapi.vfs.VirtualFile
import com.intellij.psi.PsiFile
import com.intellij.psi.util.PsiTreeUtil
import com.jetbrains.php.lang.psi.elements.MethodReference

class AnchoredPluginPathTest : Cake6BaseTestCase() {

    private val settings get() = Settings.getInstance(project)

    private val blog = CakeThreeAndLaterPluginConfig(pluginName = "Blog", namespace = "\\Acme\\Blog", pluginPath = "vendor/acme/blog")

    override fun setUpTestFiles() {
        writeFile("cake6/src6/Application.php", "<?php namespace App; class Application {}")
        configure(pluginNamespaces = listOf())
    }

    private fun configure(pluginNamespaces: List<String>) {
        updateSettings {
            pluginConfigs = listOf(blog)
            this.pluginNamespaces = pluginNamespaces
        }
    }

    private fun pluginTemplate(pluginDir: String): VirtualFile =
        template("Posts/index", directory = "$pluginDir/templates").virtualFile

    fun `test configured plugin under the root is recognised`() {
        val template = pluginTemplate("cake6/vendor/acme/blog")
        assertEquals("Blog", viewFileOf(project, settings, template)?.plugin)
        assertTrue(isInConfiguredPlugin(template, settings))
    }

    fun `test copy of the configured path outside the root is not the plugin`() {
        val template = pluginTemplate("examples/vendor/acme/blog")
        assertNull(viewFileOf(project, settings, template)?.plugin)
        assertFalse(isInConfiguredPlugin(template, settings))
    }

    fun `test copy in another plugin's vendor directory is not the plugin`() {
        writeFile("cake6/plugins/Foo/src/FooPlugin.php", "<?php namespace Foo; class FooPlugin {}")
        val template = pluginTemplate("cake6/plugins/Foo/vendor/acme/blog")
        assertFalse("Blog" == viewFileOf(project, settings, template)?.plugin)
        assertFalse(isInConfiguredPlugin(template, settings))
    }

    fun `test copy in a package's vendor directory is not the plugin`() {
        writeFile("cake6/packages/Parent/src/ParentPlugin.php", "<?php namespace Parent; class ParentPlugin {}")
        val template = pluginTemplate("cake6/packages/Parent/vendor/acme/blog")
        assertFalse("Blog" == viewFileOf(project, settings, template)?.plugin)
        assertFalse(isInConfiguredPlugin(template, settings))
    }

    fun `test path relative to the project directory is recognised without a composer json`() {
        updateSettings {
            composerJsonPath = "missing/composer.json"
            pluginConfigs = listOf(blog.copy(pluginPath = "cake6/vendor/acme/blog"))
        }
        val template = pluginTemplate("cake6/vendor/acme/blog")
        assertEquals("Blog", viewFileOf(project, settings, template)?.plugin)
        assertTrue(isInConfiguredPlugin(template, settings))
    }

    fun `test blank configured path identifies no directory`() {
        configure(pluginNamespaces = listOf("\\Legacy"))
        val appTemplate = writeFile("cake6/templates/Pages/home.php", "<?php echo 1;").virtualFile
        assertFalse(isInConfiguredPlugin(appTemplate, settings))
        assertNull(viewFileOf(project, settings, appTemplate)?.plugin)
    }

    fun `test blank configured path has no templates directory`() {
        configure(pluginNamespaces = listOf("\\Legacy"))
        pluginTemplate("cake6/vendor/acme/blog")
        writeFile("cake6/templates/Pages/home.php", "<?php echo 1;")

        val legacy = settings.pluginConfigs.single { it.pluginPath.isEmpty() }
        // The app's templates directory is not taken for the plugin's. The plugin has no root at
        // all only because the fixture has no `plugins/Legacy` either:
        assertEmpty(pluginTemplateRoots(legacy.effectivePluginName(), ViewConventions.cakeFourAndLater))
        assertEquals(
            listOf("cake6/vendor/acme/blog/templates"),
            pluginTemplatesDirs("Blog", ViewConventions.cakeFourAndLater)
        )
    }

    fun `test configured plugin with no templates directory has a root that does not exist`() {
        writeFile("cake6/vendor/acme/blog/src/BlogPlugin.php", "<?php namespace Acme\\Blog; class BlogPlugin {}")

        assertEquals(
            listOf("cake6/vendor/acme/blog/templates"),
            pluginTemplateRoots("Blog", ViewConventions.cakeFourAndLater)
        )
        assertEmpty(pluginTemplatesDirs("Blog", ViewConventions.cakeFourAndLater))
    }

    fun `test navigation from an app controller reaches a configured plugin template`() {
        val blogTemplate = pluginTemplate("cake6/vendor/acme/blog")
        writeFile("cake6/templates/Pages/home.php", "<?php echo 1;")
        myFixture.copyFileToProject("cake6/src6/Controller/AppController.php")
        val controller = writeFile("cake6/src6/Controller/PagesController.php", """
        <?php
        namespace App\Controller;

        class PagesController extends AppController {
            public function show() {
                ${'$'}this->render('Blog.Posts/in<caret>dex');
            }
        }
        """.trimIndent())
        configure(controller)
        val targets = gotoDeclarationHandlerTargets(TemplateGotoDeclarationHandler())
            ?.mapNotNull { (it as? PsiFile)?.virtualFile }
        assertEquals(listOf(blogTemplate), targets)
    }

    fun `test path for creating a configured plugin view is project relative`() {
        pluginTemplate("cake6/vendor/acme/blog")
        writeFile("cake6/templates/Pages/home.php", "<?php echo 1;")
        val controller = controller("Pages", body = "\$this->render('Blog.Posts/missing');", parent = "\\Cake\\Controller\\Controller")
        val call = PsiTreeUtil.findChildrenOfType(controller, MethodReference::class.java).single { it.name == "render" }
        val names = controllerTemplateNames(project, settings, call).single()
        assertEquals("cake6/vendor/acme/blog/templates/Posts/missing.php", names.createLocations.first().fullPath)
    }
}
