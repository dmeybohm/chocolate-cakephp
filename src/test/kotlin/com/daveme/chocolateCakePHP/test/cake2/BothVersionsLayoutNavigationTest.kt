package com.daveme.chocolateCakePHP.test.cake2

import com.daveme.chocolateCakePHP.core.CakeTwoPluginConfig
import com.daveme.chocolateCakePHP.test.BaseTestCase
import com.daveme.chocolateCakePHP.test.ViewNavigation
import com.daveme.chocolateCakePHP.view.template.index.ViewFileDataIndexer
import com.intellij.util.indexing.FileContentImpl

class BothVersionsLayoutNavigationTest : BaseTestCase() {

    override val cakeMajorVersion = 2

    private val navigation by lazy { ViewNavigation(myFixture) }

    override fun setUp() {
        super.setUp()
        resetSettings {
            cakeTwoForceEnabled = true
            cakeThreeOrLaterForceEnabled = true
            cakeTwoAppDirectory = "app"
            appDirectory = "src"
            composerJsonPath = "cake2/composer.json"
        }
        myFixture.copyFileToProject("cake2/composer.json")
        myFixture.configureByFiles("cake2/app/Controller/AppController.php")
    }

    fun `test plugin controller keeps the CakePHP 2 conventions`() {
        writeFile("cake2/app/Plugin/Blog/Controller/PostsController.php", """
            <?php
            class PostsController extends AppController {
                public function viewAll() { ${'$'}this->layout = 'admin'; }
            }
        """.trimIndent())
        val layout = writeFile("cake2/app/Plugin/Blog/View/Layouts/admin.ctp", "<?php echo 1;")
        val template = writeFile("cake2/app/Plugin/Blog/View/Posts/view_all.ctp", "<?php echo 1;")

        assertEquals(setOf("Controllers: PostsController::viewAll()"), navigation.related(layout))
        assertEquals(setOf("Controllers: PostsController::viewAll()"), navigation.related(template))
    }

    fun `test app controller keeps the CakePHP 2 conventions beside a templates directory`() {
        writeFile("cake2/templates/Posts/index.php", "<?php echo 1;")
        writeFile("cake2/app/Controller/PostsController.php", """
            <?php
            class PostsController extends AppController {
                public function viewAll() { ${'$'}this->layout = 'admin'; }
            }
        """.trimIndent())
        val layout = writeFile("cake2/app/View/Layouts/admin.ctp", "<?php echo 1;")

        assertEquals(setOf("Controllers: PostsController::viewAll()"), navigation.related(layout))
    }

    fun `test configured plugin controller beside the app stores CakePHP 2 layout keys`() {
        updateSettings {
            pluginConfigs = listOf(CakeTwoPluginConfig(pluginName = "Blog", pluginPath = "plugins/Blog"))
        }
        writeFile("cake2/templates/Posts/index.php", "<?php echo 1;")
        val controller = writeFile("cake2/plugins/Blog/Controller/PostsController.php", """
            <?php
            class PostsController extends AppController {
                public function viewAll() { ${'$'}this->layout = 'admin'; }
            }
        """.trimIndent()).virtualFile

        val keys = ViewFileDataIndexer.map(FileContentImpl.createByFile(controller, project)).keys
        assertTrue("Keys were: $keys", "Layouts/admin" in keys)
        assertFalse("Keys were: $keys", "Layout/admin" in keys)
    }

    fun `test configured plugin beside the app navigates from its template and layout`() {
        updateSettings {
            pluginConfigs = listOf(CakeTwoPluginConfig(pluginName = "Blog", pluginPath = "plugins/Blog"))
        }
        writeFile("cake2/plugins/Blog/Controller/PostsController.php", """
            <?php
            class PostsController extends AppController {
                public function viewAll() { ${'$'}this->layout = 'admin'; }
            }
        """.trimIndent())
        val layout = writeFile("cake2/plugins/Blog/View/Layouts/admin.ctp", "<?php echo 1;")
        val template = writeFile("cake2/plugins/Blog/View/Posts/view_all.ctp", "<?php echo 1;")

        assertEquals(setOf("Controllers: PostsController::viewAll()"), navigation.related(layout))
        assertEquals(setOf("Controllers: PostsController::viewAll()"), navigation.related(template))
    }

    fun `test the longer app directory setting wins when it nests the CakePHP 2 one`() {
        val keys = layoutKeysOfControllerIn("src/app", cakeTwoAppDirectory = "src/app", appDirectory = "app")
        assertTrue("Keys were: $keys", "Layouts/admin" in keys)
        assertFalse("Keys were: $keys", "Layout/admin" in keys)
    }

    fun `test the longer app directory setting wins when it nests the CakePHP 3 one`() {
        val keys = layoutKeysOfControllerIn("src/app", cakeTwoAppDirectory = "app", appDirectory = "src/app")
        assertTrue("Keys were: $keys", "Layout/admin" in keys)
        assertFalse("Keys were: $keys", "Layouts/admin" in keys)
    }

    private fun layoutKeysOfControllerIn(appPath: String, cakeTwoAppDirectory: String, appDirectory: String): Set<String> {
        updateSettings {
            this.cakeTwoAppDirectory = cakeTwoAppDirectory
            this.appDirectory = appDirectory
        }
        val controller = writeFile("cake2/$appPath/Controller/PostsController.php", """
            <?php
            class PostsController extends AppController {
                public function viewAll() { ${'$'}this->layout = 'admin'; }
            }
        """.trimIndent()).virtualFile
        return ViewFileDataIndexer.map(FileContentImpl.createByFile(controller, project)).keys
    }
}
