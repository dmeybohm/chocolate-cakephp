<?php

App::uses('ControllerTestCase', 'TestSuite');

/**
 * Element resolution, which element navigation and related usages depend on.
 */
class ElementResolutionTest extends ControllerTestCase {

	private function renderedBy($url) {
		return $this->testAction($url, array('method' => 'get', 'return' => 'contents'));
	}

	public function testPluginTemplatePrefersPluginElement() {
		$this->assertSame('plugin:element/shared', $this->renderedBy('/probe/things/sharedelement'));
	}

	public function testPluginTemplateFallsBackToAppElement() {
		$this->assertSame('app:element/app_only', $this->renderedBy('/probe/things/appelement'));
	}

	public function testAppTemplateDoesNotReachPluginElementUnprefixed() {
		$rendered = $this->renderedBy('/widgets/pluginelement');
		$this->assertContains('Element Not Found: Elements/plugin_only.ctp', $rendered);
		$this->assertNotContains('plugin:element/plugin_only', $rendered);
	}

	public function testWronglyCasedElementDirectoryIsNotFound() {
		$rendered = $this->renderedBy('/widgets/wrongcaseelement');
		$this->assertContains('Element Not Found: Elements/wrong_case.ctp', $rendered);
		$this->assertNotContains('app:Element/wrong_case', $rendered);
	}

	public function testAppTemplateRendersPrefixedPluginElement() {
		$this->assertSame('plugin:element/plugin_only', $this->renderedBy('/widgets/prefixedelement'));
	}

	public function testPrefixedElementFallsBackToAppElement() {
		$this->assertSame('app:element/app_only', $this->renderedBy('/widgets/prefixedappelement'));
	}

	public function testPrefixedElementOfPluginWithoutTemplatesDirectoryFallsBackToAppElement() {
		$this->assertSame('app:element/app_only', $this->renderedBy('/widgets/barepluginelement'));
	}

	public function testPluginTemplateRendersOtherPluginElement() {
		$this->assertSame('other:element/other_only', $this->renderedBy('/probe/things/crosselement'));
	}

	public function testOtherPluginElementFallsBackToAppElement() {
		$this->assertSame('app:element/app_only', $this->renderedBy('/probe/things/crosselementfallback'));
	}

	public function testOtherPluginElementDoesNotFallBackToCallingPlugin() {
		$rendered = $this->renderedBy('/probe/things/crosselementnotcaller');
		$this->assertContains('Element Not Found: Other.Elements/plugin_only.ctp', $rendered);
		$this->assertNotContains('plugin:element/plugin_only', $rendered);
	}

	public function testElementInFallbackTemplateResolvesInControllerPlugin() {
		$this->assertSame('plugin:element/shared', $this->renderedBy('/probe/things/fallbackinner'));
	}

	public function testElementInPrefixedTemplateResolvesInControllerPlugin() {
		$this->assertSame('app:element/shared', $this->renderedBy('/widgets/prefixedinner'));
	}

	public function testElementInOtherPluginTemplateResolvesInControllerPlugin() {
		$this->assertSame('plugin:element/shared', $this->renderedBy('/probe/things/crossinner'));
	}

	public function testCamelCaseElementNameIsNotUnderscored() {
		$this->assertSame('app:element/camelElement', $this->renderedBy('/widgets/camelelement'));
	}

	public function testAppOverrideWinsOverPluginElement() {
		$this->assertSame('override:element/overridden_element', $this->renderedBy('/probe/things/overriddenelement'));
	}

	public function testAppOverrideWinsForPrefixedElement() {
		$this->assertSame('override:element/overridden_element', $this->renderedBy('/widgets/prefixedoverrideelement'));
	}

	public function testThemeElementShadowsAppElement() {
		$this->assertSame('theme:element/shared', $this->renderedBy('/widgets/themedelement'));
	}

	public function testThemeFallsBackToAppElement() {
		$this->assertSame('app:element/app_only', $this->renderedBy('/widgets/themedappelement'));
	}

	public function testPrefixOfUnloadedPluginIsPartOfElementName() {
		$this->assertSame('app:element/Unloaded.box', $this->renderedBy('/widgets/unloadedprefixelement'));
	}

	public function testMissingElementWithIgnoreMissingRendersNothing() {
		$this->assertSame('before::after', $this->renderedBy('/widgets/ignoremissingelement'));
	}

	public function testMissingElementIsSilentWithDebugOff() {
		$debug = Configure::read('debug');
		Configure::write('debug', 0);
		try {
			$rendered = $this->renderedBy('/widgets/pluginelement');
		} finally {
			Configure::write('debug', $debug);
		}
		$this->assertSame('', $rendered);
	}

	public function testElementInFrameworkTemplatesIsFound() {
		$this->assertSame('before::after', $this->renderedBy('/widgets/frameworkelement'));
	}

	public function testRoutingPrefixAddsNoElementDirectory() {
		$rendered = $this->renderedBy('/admin/widgets/prefixelement');
		$this->assertContains('Element Not Found', $rendered);
		$this->assertNotContains('app:Admin/element/admin_only', $rendered);
		$this->assertNotContains('app:element/Admin/admin_only', $rendered);
	}

	public function testElementPluginOptionNamesThePlugin() {
		$this->assertSame('plugin:element/plugin_only', $this->renderedBy('/widgets/pluginoptionelement'));
	}

	public function testElementIgnoresSubDir() {
		$this->assertSame('app:element/app_only', $this->renderedBy('/widgets/subdirappelement'));
	}

	public function testElementInSubDirOfElementDirectoryIsNotFound() {
		$rendered = $this->renderedBy('/widgets/subdirelement');
		$this->assertContains('Element Not Found: Elements/sub_dir_only.ctp', $rendered);
		$this->assertNotContains('app:element/json/sub_dir_only', $rendered);
	}

	public function testThemeElementWinsForPrefixedElement() {
		$this->assertSame('theme:element/themed_box', $this->renderedBy('/widgets/themedprefixedelement'));
	}

	public function testThemeOverrideOfPluginWinsOverThemeElementForPrefixedElement() {
		$this->assertSame('themeoverride:element/themed_override', $this->renderedBy('/widgets/themedoverrideelement'));
	}

	public function testElementNameWithParentDirectory() {
		$this->assertSame('app:Gadgets/view_all', $this->renderedBy('/widgets/parentelement'));
	}

	public function testElementNameLeavingTheTemplatesDirectory() {
		$this->assertSame('outside:escaped', $this->renderedBy('/widgets/outsideelement'));
	}
}
