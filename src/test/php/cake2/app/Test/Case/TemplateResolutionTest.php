<?php

App::uses('ControllerTestCase', 'TestSuite');

/**
 * Template resolution, which view navigation and view file creation depend on.
 */
class TemplateResolutionTest extends ControllerTestCase {

	private function renderedBy($url) {
		return $this->testAction($url, array('method' => 'get', 'return' => 'contents'));
	}

	public function testPluginControllerRendersImplicitTemplateFromPlugin() {
		$this->assertSame('plugin:Things/index', $this->renderedBy('/probe/things/index'));
	}

	public function testPluginControllerRendersUnprefixedTemplateFromPlugin() {
		$this->assertSame('plugin:Things/other', $this->renderedBy('/probe/things/other'));
	}

	public function testPluginControllerFallsBackToAppTemplate() {
		$this->assertSame('app:Things/appfallback', $this->renderedBy('/probe/things/appfallback'));
	}

	public function testAppOverrideWinsOverPluginTemplate() {
		$this->assertSame('override:Things/overridden', $this->renderedBy('/probe/things/overridden'));
	}

	public function testAppControllerDoesNotReachPluginTemplateUnprefixed() {
		$this->setExpectedException('MissingViewException', 'Widgets/only_in_plugin.ctp');
		$this->renderedBy('/widgets/unprefixed');
	}

	public function testThemeTemplateWinsOverAppTemplate() {
		$this->assertSame('theme:Widgets/themedtemplate', $this->renderedBy('/widgets/themedtemplate'));
	}

	public function testThemeFallsBackToAppTemplate() {
		$this->assertSame('app:Widgets/themedapptemplate', $this->renderedBy('/widgets/themedapptemplate'));
	}

	public function testThemeTemplateWinsOverPluginControllerTemplate() {
		$this->assertSame('theme:Things/themedtemplate', $this->renderedBy('/probe/things/themedtemplate'));
	}

	public function testThemeOverrideOfPluginWinsOverThemeTemplate() {
		$this->assertSame('themeoverride:Things/themedoverride', $this->renderedBy('/probe/things/themedoverride'));
	}

	public function testThemeWithoutADirectoryFallsBackToAppTemplate() {
		$this->assertSame('app:Widgets/missingtheme', $this->renderedBy('/widgets/missingtheme'));
	}

	public function testThemeOfAParentControllerAppliesToItsSubclass() {
		$this->assertSame('theme:Inheriting/only_in_theme', $this->renderedBy('/inheriting/index'));
	}

	public function testAppControllerRendersPrefixedPluginTemplate() {
		$this->assertSame('plugin:Widgets/only_in_plugin', $this->renderedBy('/widgets/prefixed'));
	}

	public function testRoutingPrefixResolvesToPrefixTemplate() {
		$this->assertSame('app:Widgets/admin_index', $this->renderedBy('/admin/widgets/index'));
	}

	public function testPrefixedRenderFallsBackToAppTemplate() {
		$this->assertSame('app:Widgets/app_only', $this->renderedBy('/widgets/prefixedfallback'));
	}

	public function testAppOverrideWinsForPrefixedRender() {
		$this->assertSame('override:Widgets/overridden_widget', $this->renderedBy('/widgets/prefixedoverride'));
	}

	public function testPluginControllerRendersOtherPluginTemplate() {
		$this->assertSame('other:Things/in_other', $this->renderedBy('/probe/things/crossplugin'));
	}

	public function testRenderOfOtherPluginFallsBackToAppTemplate() {
		$this->assertSame('app:Things/in_app', $this->renderedBy('/probe/things/crossfallback'));
	}

	public function testRenderOfOtherPluginDoesNotFallBackToCallingPlugin() {
		$this->setExpectedException('MissingViewException', 'in_probe.ctp');
		$this->renderedBy('/probe/things/crossnotcaller');
	}

	public function testAppOverrideWinsForRenderOfOtherPlugin() {
		$this->assertSame('override:Things/overridden_other', $this->renderedBy('/probe/things/crossoverride'));
	}

	public function testLayoutNamedFromTemplateWraps() {
		$this->assertSame('layout:app:Widgets/templatelayout', $this->renderedBy('/widgets/templatelayout'));
	}

	public function testCamelCaseActionRendersImplicitTemplate() {
		$this->assertSame('app:Widgets/view_all', $this->renderedBy('/widgets/viewAll'));
	}
	public function testCamelCaseRenderNameRendersUnderscoredTemplate() {
		$this->assertSame('app:Widgets/view_all', $this->renderedBy('/widgets/rendercamel'));
	}

	public function testRenderNameWithSlashIsNotUnderscored() {
		$this->assertSame('app:Widgets/Sub/viewAll', $this->renderedBy('/widgets/rendersub'));
	}

	public function testViewPropertyNameIsUnderscored() {
		$this->assertSame('app:Widgets/view_all', $this->renderedBy('/widgets/viewproperty'));
	}

	public function testRootPluginsDirectoryPluginRendersItsTemplate() {
		$this->assertSame('rooted:Gizmos/index', $this->renderedBy('/rooted/gizmos/index'));
	}

	public function testPluginLoadedWithExplicitPathRendersItsTemplate() {
		$this->assertSame('pathed:Trinkets/index', $this->renderedBy('/pathed/trinkets/index'));
	}

	public function testPrefixOfUnloadedPluginIsPartOfTemplateName() {
		$this->assertSame('app:Widgets/unloaded.view_all', $this->renderedBy('/widgets/unloadedprefix'));
	}

	public function testPluginPrefixInAnotherCaseIsPartOfTemplateName() {
		$this->assertSame('app:Widgets/probe.only_in_plugin', $this->renderedBy('/widgets/othercaseprefix'));
	}

	public function testPluginRenderNameWithSlashIsUnderThePluginTemplatesRoot() {
		$this->assertSame('plugin:Sub/viewAll', $this->renderedBy('/widgets/pluginsub'));
	}

	public function testLowerCasePluginNameIsAPrefix() {
		CakePlugin::load('lower', array('path' => ROOT . DS . 'packages' . DS . 'lower' . DS));
		try {
			$rendered = $this->renderedBy('/widgets/lowerprefix');
		} finally {
			CakePlugin::unload('lower');
		}
		$this->assertSame('lower:Widgets/only_in_lower', $rendered);
	}

	public function testViewPropertyOfMissingTemplateFails() {
		$this->setExpectedException('MissingViewException', 'Widgets/nowhere.ctp');
		$this->renderedBy('/widgets/viewpropertymissing');
	}

	public function testRenderInInheritedActionUsesSubclassDirectory() {
		$this->assertSame('app:Routed/from_base', $this->renderedBy('/routed/renderedbybase'));
	}

	public function testTemplateUnderSubDirIsFoundInTheSubdirectory() {
		$this->assertSame('app:Widgets/json/sub_dir_target', $this->renderedBy('/widgets/subdirtemplate'));
	}

	public function testViewPropertyUnderSubDirIsFoundInTheSubdirectory() {
		$this->assertSame('app:Widgets/json/sub_dir_target', $this->renderedBy('/widgets/subdirproperty'));
	}

	public function testPluginRenderNameWithSlashFallsBackToTheAppTemplatesRoot() {
		$this->assertSame('app:Sub/inApp', $this->renderedBy('/widgets/pluginsubinapp'));
	}

	public function testPluginRenderNameWithLeadingSlashIsUnderThePluginTemplatesRoot() {
		$this->assertSame('plugin:Sub/viewAll', $this->renderedBy('/widgets/pluginabsolute'));
	}

	public function testPluginRenderUnderSubDirIsFoundInTheSubdirectoryInThePlugin() {
		$this->assertSame('plugin:Widgets/json/sub_dir_target', $this->renderedBy('/widgets/pluginsubdir'));
	}

	public function testPluginRenderNameWithSlashUnderSubDir() {
		$this->assertSame('plugin:Sub/viewAll', $this->renderedBy('/widgets/pluginsubundersubdir'));
	}

	public function testPluginRenderNameWithLeadingSlashUnderSubDir() {
		$this->assertSame('plugin:Sub/viewAll', $this->renderedBy('/widgets/pluginabsoluteundersubdir'));
	}

	public function testThemeTemplateWinsForPrefixedRender() {
		$this->assertSame('theme:Widgets/themed_target', $this->renderedBy('/widgets/themedprefixed'));
	}

	public function testThemeOverrideOfPluginWinsOverThemeTemplateForPrefixedRender() {
		$this->assertSame('themeoverride:Widgets/themed_override', $this->renderedBy('/widgets/themedprefixedoverride'));
	}

	public function testPluginControllerRenderNameWithSlashIsUnderThePluginTemplatesRoot() {
		$this->assertSame('plugin:Sub/viewAll', $this->renderedBy('/probe/things/rendersub'));
	}

	public function testPluginRenderNameWithSlashUnderRoutingPrefix() {
		$this->assertSame('plugin:Sub/viewAll', $this->renderedBy('/admin/widgets/pluginsub'));
	}

	public function testViewPropertyWithPluginPrefixIsUnderTheControllerDirectoryInThePlugin() {
		$this->assertSame('plugin:Widgets/only_in_plugin', $this->renderedBy('/widgets/viewpropertyplugin'));
	}

	public function testViewPropertyWithPluginPrefixAndSlashIsUnderThePluginTemplatesRoot() {
		$this->assertSame('plugin:Sub/viewAll', $this->renderedBy('/widgets/viewpropertypluginsub'));
	}

	public function testPluginControllerRenderNameWithSlashFallsBackToTheAppTemplatesRoot() {
		$this->assertSame('app:Sub/inApp', $this->renderedBy('/probe/things/rendersubinapp'));
	}

	public function testAppOverrideWinsForPluginControllerRenderNameWithSlash() {
		$this->assertSame('override:Sub/overridden', $this->renderedBy('/probe/things/rendersuboverridden'));
	}

	public function testPluginControllerRenderNameWithSlashUnderSubDir() {
		$this->assertSame('plugin:Sub/viewAll', $this->renderedBy('/probe/things/rendersubundersubdir'));
	}

	public function testViewPropertyWithSlashInPluginControllerIsUnderThePluginTemplatesRoot() {
		$this->assertSame('plugin:Sub/viewAll', $this->renderedBy('/probe/things/viewpropertysub'));
	}

	public function testViewPathAloneRendersActionTemplateUnderIt() {
		$this->assertSame('app:Gadgets/pathonly', $this->renderedBy('/view_paths/pathonly'));
	}

	public function testViewPropertyAfterViewPathIsUnderThatPath() {
		$this->assertSame('app:Gadgets/view_all', $this->renderedBy('/view_paths/viewafterpath'));
	}

	public function testViewPathAfterViewPropertyStillApplies() {
		$this->assertSame('app:Gadgets/view_all', $this->renderedBy('/view_paths/viewbeforepath'));
	}

	public function testRenderNameAfterViewPathIsUnderThatPath() {
		$this->assertSame('app:Gadgets/view_all', $this->renderedBy('/view_paths/renderafterpath'));
	}

	public function testViewPathAfterRenderDoesNotApplyToIt() {
		$this->assertSame('app:ViewPaths/view_all', $this->renderedBy('/view_paths/renderbeforepath'));
	}

	public function testLaterViewPathReplacesAnEarlierOne() {
		$this->assertSame('app:Trinkets/view_all', $this->renderedBy('/view_paths/twice'));
	}

	public function testViewPropertyWithSlashAfterViewPathIsUnderThatPath() {
		$this->assertSame('app:Gadgets/Sub/viewAll', $this->renderedBy('/view_paths/slash'));
	}

	public function testViewPropertyWithSlashInPluginControllerAfterViewPathIsUnderThatPathInThePlugin() {
		$this->assertSame('plugin:Gadgets/Sub/viewAll', $this->renderedBy('/probe/things/viewpropertysubafterpath'));
	}

	public function testViewPathInBeforeFilterMovesActionTemplate() {
		$rendered = $this->testAction('/view_paths/index', array('method' => 'get', 'data' => array('path' => 1), 'return' => 'contents'));
		$this->assertSame('app:Gadgets/index', $rendered);
	}

	public function testDeclaredViewPathMovesActionTemplate() {
		$this->assertSame('app:Gadgets/index', $this->renderedBy('/declared_path/index'));
	}

	public function testReplacedViewPathIsNotLookedIn() {
		$this->setExpectedException('MissingViewException', 'Nowhere/view_all.ctp');
		$this->renderedBy('/view_paths/replaced');
	}

	public function testPluginPrefixedRenderNameAfterViewPathIsUnderThatPathInThePlugin() {
		$this->assertSame('plugin:Gadgets/view_all', $this->renderedBy('/view_paths/pluginprefixed'));
	}

	public function testPluginPrefixedRenderNameWithSlashAfterViewPathIsUnderThatPathInThePlugin() {
		$this->assertSame('plugin:Gadgets/Sub/viewAll', $this->renderedBy('/view_paths/pluginprefixedslash'));
	}

	public function testViewPropertyWithSlashInPluginControllerAfterViewPathOfItsOwnNameIsUnderThePluginTemplatesRoot() {
		$this->assertSame('plugin:Sub/viewAll', $this->renderedBy('/probe/things/viewpropertysubafterownpath'));
	}

	public function testViewPathAloneUnderSubDirRendersActionTemplateInTheSubdirectoryUnderIt() {
		$this->assertSame('app:Gadgets/json/pathonlyundersubdir', $this->renderedBy('/view_paths/pathonlyundersubdir'));
	}

	public function testRenderNameWithSlashAfterViewPathUnderSubDir() {
		$this->assertSame('app:Gadgets/json/Sub/viewAll', $this->renderedBy('/view_paths/rendersubundersubdir'));
	}

	public function testPluginRenderNameWithSlashAfterViewPathUnderSubDir() {
		$this->assertSame('plugin:Gadgets/json/Sub/viewAll', $this->renderedBy('/view_paths/pluginsubundersubdir'));
	}

	public function testPluginControllerRenderNameWithSlashAfterViewPathUnderSubDir() {
		$this->assertSame('plugin:Gadgets/json/Sub/viewAll', $this->renderedBy('/probe/things/rendersubafterpathundersubdir'));
	}

	public function testRenderNameWithSlashUnderSubDir() {
		$this->assertSame('app:Widgets/json/Sub/viewAll', $this->renderedBy('/widgets/rendersubundersubdir'));
	}

	public function testRenderNameWithLeadingSlashUnderSubDir() {
		$this->assertSame('app:Shared/other', $this->renderedBy('/widgets/absoluteundersubdir'));
	}

	public function testRenderNameWithParentDirectoryRendersTheSiblingDirectoryTemplate() {
		$this->assertSame('app:Gadgets/view_all', $this->renderedBy('/widgets/renderparent'));
	}

	public function testViewPropertyWithParentDirectoryRendersTheSiblingDirectoryTemplate() {
		$this->assertSame('app:Gadgets/view_all', $this->renderedBy('/widgets/viewpropertyparent'));
	}

	public function testRenderNameWithParentDirectoryAfterNestedTemplatePath() {
		$this->setExpectedException('MissingViewException', 'view_all.ctp');
		$this->renderedBy('/widgets/renderparentafternestedpath');
	}

	public function testRenderNameStartingWithADotIsUnderTheTemplatesRoot() {
		$this->assertSame('app:Gadgets/view_all', $this->renderedBy('/widgets/renderdotafternestedpath'));
	}

	public function testRenderNameLeavingTheTemplatesDirectory() {
		$this->assertSame('outside:escaped', $this->renderedBy('/widgets/renderoutsidetemplates'));
	}

	public function testRenderNameWithCurrentDirectory() {
		$this->setExpectedException('MissingViewException', 'iew_all.ctp');
		$this->renderedBy('/widgets/rendercurrentdirectory');
	}

	public function testRenderNameWithDoubleSlash() {
		$this->assertSame('app:Widgets/Sub/viewAll', $this->renderedBy('/widgets/renderdoubleslash'));
	}
}
