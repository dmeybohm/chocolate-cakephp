package com.daveme.chocolateCakePHP.test.cake3

import com.daveme.chocolateCakePHP.core.CakeThreeAndLaterPluginConfig
import com.daveme.chocolateCakePHP.core.Settings
import com.daveme.chocolateCakePHP.core.ThemeConfig
import com.daveme.chocolateCakePHP.view.asset.assetUsages
import com.daveme.chocolateCakePHP.view.asset.isRecognizedAsset
import com.daveme.chocolateCakePHP.view.asset.webrootOfFile

class AssetUsagesTest : Cake3BaseTestCase() {

    override fun setUpTestFiles() {
        val settings = Settings.getInstance(project)
        val state = settings.state.copy()
        state.pluginConfigs = listOf(
            CakeThreeAndLaterPluginConfig(pluginName = "TestPlugin", namespace = "\\TestPlugin", pluginPath = "plugins/TestPlugin"),
            CakeThreeAndLaterPluginConfig(namespace = "\\Acme\\Vendored", pluginPath = "plugins/Vendored"),
        )
        state.themeConfigs = listOf(ThemeConfig(pluginPath = "plugins/MyTheme"))
        settings.loadState(state)

        listOf(
            "webroot/css/shared.css",
            "webroot/img/logo.png",
            "webroot/vendor/x.css",
            "plugins/TestPlugin/webroot/css/shared.css",
            "plugins/MyTheme/webroot/css/themed.css",
            "plugins/Vendored/webroot/css/vendored.css",
        ).forEach { writeFile("cake3/$it", "") }
    }

    private fun addView(path: String, body: String) {
        writeFile("cake3/$path", "<?php\n$body\n")
    }

    private fun usagesOf(assetPath: String): List<String> {
        val file = myFixture.findFileInTempDir("cake3/$assetPath")!!
        return assetUsages(project, Settings.getInstance(project), file)
            .map { "${it.containingFile.name}:${it.contents}" }
    }

    fun `test unprefixed call names the app asset`() {
        addView("src/Template/Movie/index.ctp", "\$this->Html->css('shared');")
        assertEquals(listOf("index.ctp:shared"), usagesOf("webroot/css/shared.css"))
        assertEmpty(usagesOf("plugins/TestPlugin/webroot/css/shared.css"))
    }

    fun `test plugin prefixed call names the plugin asset`() {
        addView("src/Template/Movie/index.ctp", "\$this->Html->css('TestPlugin.shared');")
        assertEquals(listOf("index.ctp:TestPlugin.shared"), usagesOf("plugins/TestPlugin/webroot/css/shared.css"))
        assertEmpty(usagesOf("webroot/css/shared.css"))
    }

    fun `test vendor namespaced plugin asset`() {
        addView("src/Template/Movie/index.ctp", "\$this->Html->css('Acme/Vendored.vendored');")
        assertEquals(listOf("index.ctp:Acme/Vendored.vendored"), usagesOf("plugins/Vendored/webroot/css/vendored.css"))
    }

    fun `test app asset used unprefixed from a plugin view`() {
        addView("plugins/TestPlugin/src/Template/Test/plugin_view.ctp", "\$this->Html->css('shared');")
        assertEquals(listOf("plugin_view.ctp:shared"), usagesOf("webroot/css/shared.css"))
        assertEmpty(usagesOf("plugins/TestPlugin/webroot/css/shared.css"))
    }

    fun `test theme asset used from an app view`() {
        addView("src/Template/Movie/index.ctp", "\$this->Html->css('themed');")
        assertEquals(listOf("index.ctp:themed"), usagesOf("plugins/MyTheme/webroot/css/themed.css"))
    }

    fun `test leading slash and query string`() {
        addView("src/Template/Movie/index.ctp", """
            ${'$'}this->Html->css('/vendor/x');
            ${'$'}this->Html->image('logo.png?v=1');
        """.trimIndent())
        assertEquals(listOf("index.ctp:/vendor/x"), usagesOf("webroot/vendor/x.css"))
        assertEquals(listOf("index.ctp:logo.png?v=1"), usagesOf("webroot/img/logo.png"))
    }

    fun `test webroot recognition`() {
        val settings = Settings.getInstance(project)
        val css = myFixture.findFileInTempDir("cake3/webroot/css/shared.css")!!
        val webroot = webrootOfFile(settings, css)
        assertNotNull(webroot)
        assertTrue(isRecognizedAsset(css, webroot!!))
        assertNotNull(webrootOfFile(settings, myFixture.findFileInTempDir("cake3/plugins/MyTheme/webroot/css/themed.css")!!))
        val outside = writeFile("cake3/assets/x.css", "").virtualFile
        assertNull(webrootOfFile(settings, outside))
    }
}
