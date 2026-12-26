package com.daveme.chocolateCakePHP.test.core

import com.daveme.chocolateCakePHP.core.CakeThreeOrLaterPluginConfig
import com.daveme.chocolateCakePHP.core.CakeTwoPluginConfig
import com.daveme.chocolateCakePHP.core.LegacyPluginConfig
import com.daveme.chocolateCakePHP.core.SettingsState
import com.intellij.openapi.util.JDOMUtil
import com.intellij.util.xmlb.XmlSerializer
import junit.framework.TestCase

class PluginConfigSerializationTest : TestCase() {

    private fun roundTrip(state: SettingsState): SettingsState =
        XmlSerializer.deserialize(XmlSerializer.serialize(state), SettingsState::class.java)

    fun `test mixed plugin list round trips`() {
        val state = SettingsState(
            cakeTwoForceEnabled = true,
            pluginConfigs = listOf(
                CakeTwoPluginConfig(pluginName = "DebugKit", pluginPath = "app/Plugin/DebugKit"),
                CakeThreeOrLaterPluginConfig(
                    pluginName = "Blog",
                    namespace = "\\Vendor\\Blog",
                    srcPath = "lib",
                    pluginPath = "plugins/Blog",
                    assetPath = "assets",
                ),
                LegacyPluginConfig(namespace = "\\Old", pluginPath = "plugins/Old"),
            ),
        )
        assertEquals(state, roundTrip(state))
    }

    fun `test cakephp 2 entry is written without namespace or src path`() {
        val xml = JDOMUtil.write(XmlSerializer.serialize(SettingsState(
            pluginConfigs = listOf(CakeTwoPluginConfig(pluginName = "DebugKit", pluginPath = "app/Plugin/DebugKit")),
        )))
        val pluginXml = xml.substringAfter("<CakeTwoPluginConfig", "").substringBefore("</CakeTwoPluginConfig>")
        assertTrue(xml, pluginXml.isNotEmpty())
        assertFalse(xml, pluginXml.contains("namespace"))
        assertFalse(xml, pluginXml.contains("srcPath"))
    }

    fun `test entries saved before plugin versions load as legacy entries`() {
        val saved = JDOMUtil.load(LEGACY_SETTINGS_XML)
        val loaded = XmlSerializer.deserialize(saved, SettingsState::class.java)
        assertEquals(
            listOf(
                LegacyPluginConfig(pluginName = "Blog", namespace = "\\Vendor\\Blog", pluginPath = "plugins/Blog"),
                LegacyPluginConfig(namespace = "\\", pluginPath = "app/Plugin/DebugKit"),
            ),
            loaded.pluginConfigs,
        )
    }

    fun `test empty plugin list round trips`() {
        val state = SettingsState(cakeTwoForceEnabled = true)
        assertEquals(state, roundTrip(state))
    }

    fun `test auto-detect is saved under its old name`() {
        val xml = JDOMUtil.write(XmlSerializer.serialize(SettingsState(autoDetect = false)))
        assertTrue(xml, xml.contains("name=\"cake3Enabled\""))

        val saved = JDOMUtil.load("""
            <ChocolateCakePHPSettings>
              <option name="cake3Enabled" value="false" />
            </ChocolateCakePHPSettings>
        """.trimIndent())
        assertFalse(XmlSerializer.deserialize(saved, SettingsState::class.java).autoDetect)
    }

    fun `test cakephp 2 force enable is saved under its old name`() {
        val xml = JDOMUtil.write(XmlSerializer.serialize(SettingsState(cakeTwoForceEnabled = true)))
        assertTrue(xml, xml.contains("name=\"cake2Enabled\""))
        assertTrue(XmlSerializer.deserialize(JDOMUtil.load(LEGACY_SETTINGS_XML), SettingsState::class.java).cakeTwoForceEnabled)
    }

    fun `test settings saved under the digit names load and keep those names`() {
        val saved = JDOMUtil.load("""
            <SettingsState>
              <option name="cake2AppDirectory" value="legacy" />
              <option name="cake2TemplateExtension" value="thtml" />
              <option name="cake2RoutingPrefixes" value="admin,manager" />
              <option name="cake2Enabled" value="true" />
              <option name="cake3Enabled" value="false" />
              <option name="cake3ForceEnabled" value="true" />
              <option name="pluginConfigs">
                <CakeThreePluginConfig>
                  <option name="pluginName" value="Blog" />
                  <option name="namespace" value="\Vendor\Blog" />
                </CakeThreePluginConfig>
              </option>
            </SettingsState>
        """.trimIndent())
        val expected = SettingsState(
            cakeTwoAppDirectory = "legacy",
            cakeTwoTemplateExtension = "thtml",
            cakeTwoRoutingPrefixes = "admin,manager",
            cakeTwoForceEnabled = true,
            autoDetect = false,
            cakeThreeOrLaterForceEnabled = true,
            pluginConfigs = listOf(CakeThreeOrLaterPluginConfig(pluginName = "Blog", namespace = "\\Vendor\\Blog")),
        )
        assertEquals(expected, XmlSerializer.deserialize(saved, SettingsState::class.java))

        val written = JDOMUtil.write(XmlSerializer.serialize(expected))
        for (name in listOf("cake2AppDirectory", "cake2TemplateExtension", "cake2RoutingPrefixes", "cake2Enabled",
            "cake3Enabled", "cake3ForceEnabled")) {
            assertTrue(written, written.contains("name=\"$name\""))
        }
        assertTrue(written, written.contains("<CakeThreePluginConfig>"))
    }

    fun `test app directories load from and are saved under their option names`() {
        val saved = JDOMUtil.load("""
            <SettingsState>
              <option name="appDirectory" value="lib" />
              <option name="cake2AppDirectory" value="legacy" />
            </SettingsState>
        """.trimIndent())
        val expected = SettingsState(appDirectory = "lib", cakeTwoAppDirectory = "legacy")
        assertEquals(expected, XmlSerializer.deserialize(saved, SettingsState::class.java))

        val written = JDOMUtil.write(XmlSerializer.serialize(expected))
        assertTrue(written, written.contains("<option name=\"appDirectory\" value=\"lib\" />"))
        assertTrue(written, written.contains("<option name=\"cake2AppDirectory\" value=\"legacy\" />"))
    }
}

/**
 * Settings as saved before plugins had a CakePHP version.
 */
private const val LEGACY_SETTINGS_XML = """
<SettingsState>
  <option name="cake2Enabled" value="true" />
  <option name="pluginConfigs">
    <PluginConfig>
      <option name="pluginName" value="Blog" />
      <option name="namespace" value="\Vendor\Blog" />
      <option name="srcPath" value="src" />
      <option name="pluginPath" value="plugins/Blog" />
      <option name="assetPath" value="webroot" />
    </PluginConfig>
    <PluginConfig>
      <option name="pluginName" value="" />
      <option name="namespace" value="\" />
      <option name="srcPath" value="src" />
      <option name="pluginPath" value="app/Plugin/DebugKit" />
      <option name="assetPath" value="webroot" />
    </PluginConfig>
  </option>
</SettingsState>
"""
