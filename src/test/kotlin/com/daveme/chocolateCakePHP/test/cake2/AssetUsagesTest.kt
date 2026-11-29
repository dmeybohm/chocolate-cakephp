package com.daveme.chocolateCakePHP.test.cake2

import com.daveme.chocolateCakePHP.CakeTwoPluginConfig
import com.daveme.chocolateCakePHP.Settings
import com.daveme.chocolateCakePHP.ThemeConfig
import com.daveme.chocolateCakePHP.cake.isRecognizedAsset
import com.daveme.chocolateCakePHP.cake.webrootOfFile
import com.daveme.chocolateCakePHP.view.assetUsages

class AssetUsagesTest : Cake2BaseTestCase() {

    override fun setUpTestFiles() {
        val settings = Settings.getInstance(project)
        val state = settings.state.copy()
        state.pluginConfigs = listOf(
            CakeTwoPluginConfig(pluginName = "TestPlugin", pluginPath = "app/Plugin/TestPlugin"),
        )
        state.themeConfigs = listOf(ThemeConfig(pluginPath = "app/View/Themed/Configured"))
        settings.loadState(state)

        listOf(
            "app/webroot/css/shared.css",
            "app/webroot/img/logo.png",
            "app/webroot/vendor/x.css",
            "app/Plugin/TestPlugin/webroot/css/shared.css",
            "app/View/Themed/MyTheme/webroot/css/themed.css",
            "app/View/Themed/Configured/webroot/css/configured.css",
        ).forEach { myFixture.addFileToProject("cake2/$it", "") }
    }

    private fun addView(path: String, body: String) {
        myFixture.addFileToProject("cake2/$path", "<?php\n$body\n")
    }

    private fun usagesOf(assetPath: String): List<String> {
        val file = myFixture.findFileInTempDir("cake2/$assetPath")!!
        return assetUsages(project, Settings.getInstance(project), file)
            .map { "${it.containingFile.name}:${it.contents}" }
    }

    fun `test unprefixed call names the app asset`() {
        addView("app/View/Movie/index.ctp", "\$this->Html->css('shared');")
        assertEquals(listOf("index.ctp:shared"), usagesOf("app/webroot/css/shared.css"))
        assertEmpty(usagesOf("app/Plugin/TestPlugin/webroot/css/shared.css"))
    }

    fun `test plugin prefixed call names the plugin asset`() {
        addView("app/View/Movie/index.ctp", "\$this->Html->css('TestPlugin.shared');")
        assertEquals(listOf("index.ctp:TestPlugin.shared"), usagesOf("app/Plugin/TestPlugin/webroot/css/shared.css"))
        assertEmpty(usagesOf("app/webroot/css/shared.css"))
    }

    fun `test app asset used unprefixed from a plugin view`() {
        addView("app/Plugin/TestPlugin/View/Test/plugin_view.ctp", "\$this->Html->css('shared');")
        assertEquals(listOf("plugin_view.ctp:shared"), usagesOf("app/webroot/css/shared.css"))
        assertEmpty(usagesOf("app/Plugin/TestPlugin/webroot/css/shared.css"))
    }

    fun `test theme asset found from the directory layout`() {
        addView("app/View/Movie/index.ctp", "\$this->Html->css('themed');")
        assertEquals(listOf("index.ctp:themed"), usagesOf("app/View/Themed/MyTheme/webroot/css/themed.css"))
    }

    fun `test theme asset found from settings`() {
        addView("app/View/Movie/index.ctp", "\$this->Html->css('configured');")
        assertEquals(listOf("index.ctp:configured"), usagesOf("app/View/Themed/Configured/webroot/css/configured.css"))
    }

    fun `test app asset used from a themed view`() {
        addView("app/View/Themed/MyTheme/Movie/themed.ctp", "\$this->Html->css('shared');")
        assertEquals(listOf("themed.ctp:shared"), usagesOf("app/webroot/css/shared.css"))
    }

    fun `test leading slash and query string`() {
        addView("app/View/Movie/index.ctp", """
            ${'$'}this->Html->css('/vendor/x');
            ${'$'}this->Html->image('logo.png?v=1');
        """.trimIndent())
        assertEquals(listOf("index.ctp:/vendor/x"), usagesOf("app/webroot/vendor/x.css"))
        assertEquals(listOf("index.ctp:logo.png?v=1"), usagesOf("app/webroot/img/logo.png"))
    }

    fun `test webroot recognition`() {
        val settings = Settings.getInstance(project)
        val css = myFixture.findFileInTempDir("cake2/app/webroot/css/shared.css")!!
        val webroot = webrootOfFile(settings, css)
        assertNotNull(webroot)
        assertTrue(isRecognizedAsset(css, webroot!!))
        assertNotNull(webrootOfFile(settings, myFixture.findFileInTempDir("cake2/app/View/Themed/MyTheme/webroot/css/themed.css")!!))
        assertNotNull(webrootOfFile(settings, myFixture.findFileInTempDir("cake2/app/Plugin/TestPlugin/webroot/css/shared.css")!!))
        val outside = myFixture.addFileToProject("cake2/assets/x.css", "").virtualFile
        assertNull(webrootOfFile(settings, outside))
    }
}
