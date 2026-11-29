package com.daveme.chocolateCakePHP.test.cake5

import com.daveme.chocolateCakePHP.CakeThreePluginConfig
import com.daveme.chocolateCakePHP.Settings
import com.daveme.chocolateCakePHP.ThemeConfig
import com.daveme.chocolateCakePHP.view.assetUsages

class AssetUsagesTest : Cake5BaseTestCase() {

    override fun setUpTestFiles() {
        val settings = Settings.getInstance(project)
        val state = settings.state.copy()
        state.pluginConfigs = listOf(
            CakeThreePluginConfig(pluginName = "TestPlugin", namespace = "\\TestPlugin", pluginPath = "plugins/TestPlugin"),
            CakeThreePluginConfig(namespace = "\\Acme\\Vendored", pluginPath = "plugins/Vendored"),
        )
        state.themeConfigs = listOf(ThemeConfig(pluginPath = "plugins/MyTheme"))
        settings.loadState(state)

        listOf(
            "webroot/css/shared.css",
            "webroot/css/unused.css",
            "webroot/css/admin/forms.css",
            "webroot/js/jquery.min.js",
            "webroot/img/logo.png",
            "webroot/vendor/x.css",
            "plugins/TestPlugin/webroot/css/shared.css",
            "plugins/TestPlugin/webroot/css/plugin_style.css",
            "plugins/MyTheme/webroot/css/themed.css",
            "plugins/Vendored/webroot/css/vendored.css",
        ).forEach { myFixture.addFileToProject("cake5/$it", "") }
    }

    private fun addView(path: String, body: String) {
        myFixture.addFileToProject("cake5/$path", "<?php\n$body\n")
    }

    private fun usagesOf(assetPath: String): List<String> {
        val file = myFixture.findFileInTempDir("cake5/$assetPath")
        assertNotNull("missing $assetPath", file)
        return assetUsages(project, Settings.getInstance(project), file!!)
            .map { "${it.containingFile.name}:${it.contents}" }
    }

    fun `test one user`() {
        addView("templates/Movie/index.php", "\$this->Html->css('shared');")
        assertEquals(listOf("index.php:shared"), usagesOf("webroot/css/shared.css"))
    }

    fun `test several users in one file and across files`() {
        addView("templates/layout/default.php", """
            ${'$'}this->Html->css('shared');
            ${'$'}this->Html->css('shared');
            ${'$'}this->Html->css('shared');
        """.trimIndent())
        addView("templates/Movie/index.php", "\$this->Html->css('shared');")
        val usages = usagesOf("webroot/css/shared.css")
        assertEquals(4, usages.size)
        assertEquals(3, usages.count { it == "default.php:shared" })
    }

    fun `test no users`() {
        addView("templates/Movie/index.php", "\$this->Html->css('shared');")
        assertEmpty(usagesOf("webroot/css/unused.css"))
    }

    fun `test array argument`() {
        addView("templates/Movie/index.php", "\$this->Html->css(['unused', 'shared']);")
        assertEquals(listOf("index.php:shared"), usagesOf("webroot/css/shared.css"))
    }

    fun `test name written with its extension`() {
        addView("templates/Movie/index.php", "\$this->Html->css('shared.css');")
        assertEquals(listOf("index.php:shared.css"), usagesOf("webroot/css/shared.css"))
    }

    fun `test subdirectory`() {
        addView("templates/Movie/index.php", "\$this->Html->css('admin/forms');")
        assertEquals(listOf("index.php:admin/forms"), usagesOf("webroot/css/admin/forms.css"))
    }

    fun `test plugin asset from a plugin prefixed call`() {
        addView("templates/Movie/index.php", "\$this->Html->css('TestPlugin.plugin_style');")
        assertEquals(listOf("index.php:TestPlugin.plugin_style"), usagesOf("plugins/TestPlugin/webroot/css/plugin_style.css"))
    }

    fun `test vendor namespaced plugin asset`() {
        addView("templates/Movie/index.php", "\$this->Html->css('Acme/Vendored.vendored');")
        assertEquals(listOf("index.php:Acme/Vendored.vendored"), usagesOf("plugins/Vendored/webroot/css/vendored.css"))
    }

    fun `test app asset used unprefixed from a plugin view`() {
        addView("plugins/TestPlugin/templates/Test/index.php", "\$this->Html->css('shared');")
        assertEquals(listOf("index.php:shared"), usagesOf("webroot/css/shared.css"))
        assertEmpty(usagesOf("plugins/TestPlugin/webroot/css/shared.css"))
    }

    fun `test same named file in a plugin is not listed for an unprefixed call`() {
        addView("templates/Movie/index.php", "\$this->Html->css('shared');")
        assertEmpty(usagesOf("plugins/TestPlugin/webroot/css/shared.css"))
    }

    fun `test plugin prefixed call is not listed for the app file`() {
        addView("templates/Movie/index.php", "\$this->Html->css('TestPlugin.shared');")
        assertEmpty(usagesOf("webroot/css/shared.css"))
        assertEquals(listOf("index.php:TestPlugin.shared"), usagesOf("plugins/TestPlugin/webroot/css/shared.css"))
    }

    fun `test theme asset used from an app view`() {
        addView("templates/Movie/index.php", "\$this->Html->css('themed');")
        assertEquals(listOf("index.php:themed"), usagesOf("plugins/MyTheme/webroot/css/themed.css"))
    }

    fun `test dotted file name that is not a plugin`() {
        addView("templates/Movie/index.php", "\$this->Html->script('jquery.min');")
        assertEquals(listOf("index.php:jquery.min"), usagesOf("webroot/js/jquery.min.js"))
    }

    fun `test leading slash name reaches outside the kind directory`() {
        addView("templates/Movie/index.php", "\$this->Html->css('/vendor/x');")
        assertEquals(listOf("index.php:/vendor/x"), usagesOf("webroot/vendor/x.css"))
    }

    fun `test call on a helper other than Html is listed`() {
        addView("templates/Movie/index.php", "\$this->MyHtml->css('shared');")
        assertEquals(listOf("index.php:shared"), usagesOf("webroot/css/shared.css"))
    }

    fun `test call on another helper naming a different file is not listed`() {
        addView("templates/Movie/index.php", "\$this->Other->css('unused');")
        assertEmpty(usagesOf("webroot/css/shared.css"))
    }

    fun `test stylesheet named by css and by image with a leading slash`() {
        addView("templates/Movie/index.php", """
            ${'$'}this->Html->css('shared');
            ${'$'}this->Html->image('/css/shared.css');
        """.trimIndent())
        assertEquals(
            listOf("index.php:shared", "index.php:/css/shared.css"),
            usagesOf("webroot/css/shared.css")
        )
    }

    fun `test query strings`() {
        addView("templates/Movie/index.php", """
            ${'$'}this->Html->image('logo.png?v=1');
            ${'$'}this->Html->css('shared.css?v=1');
        """.trimIndent())
        assertEquals(listOf("index.php:logo.png?v=1"), usagesOf("webroot/img/logo.png"))
        assertEquals(listOf("index.php:shared.css?v=1"), usagesOf("webroot/css/shared.css"))
    }

    fun `test interpolated and non literal names are not listed`() {
        addView("templates/Movie/index.php", """
            ${'$'}name = 'shared';
            ${'$'}this->Html->css(${'$'}name);
            ${'$'}this->Html->css("${'$'}name");
        """.trimIndent())
        assertEmpty(usagesOf("webroot/css/shared.css"))
    }

    fun `test file outside any webroot has no users`() {
        myFixture.addFileToProject("cake5/assets/shared.css", "")
        addView("templates/Movie/index.php", "\$this->Html->css('shared');")
        assertEmpty(usagesOf("assets/shared.css"))
    }
}
