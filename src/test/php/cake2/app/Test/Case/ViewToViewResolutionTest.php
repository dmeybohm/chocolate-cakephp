<?php

App::uses('ControllerTestCase', 'TestSuite');

/**
 * How a template, element or layout resolves the view files it names with render() and extend(),
 * which view file line markers and navigation depend on.
 */
class ViewToViewResolutionTest extends ControllerTestCase {

	private function renderedBy($url) {
		return $this->testAction($url, array('method' => 'get', 'return' => 'contents'));
	}

	public function testRenderFromTemplateResolvesInControllerDirectory() {
		$this->assertSame('app:Nesting/other', $this->renderedBy('/nesting/renders'));
	}

	public function testRenderFromTemplateOutsideControllerDirectoryResolvesInControllerDirectory() {
		$this->assertSame('app:Nesting/other', $this->renderedBy('/nesting/outside'));
	}

	public function testCamelCaseRenderNameFromTemplateIsUnderscored() {
		$this->assertSame('app:Nesting/other_view', $this->renderedBy('/nesting/rendercamel'));
	}

	public function testRenderNameWithSlashFromTemplateIsNotUnderscored() {
		$this->assertSame('app:Nesting/Sub/otherView', $this->renderedBy('/nesting/rendersub'));
	}

	public function testRenderNameWithLeadingSlashFromTemplateIsFromTemplatesRoot() {
		$this->assertSame('app:Shared/other', $this->renderedBy('/nesting/renderroot'));
	}

	public function testRenderFromElementResolvesInControllerDirectory() {
		$this->assertSame('app:Nesting/other', $this->renderedBy('/nesting/renderelement'));
	}

	public function testExtendFromTemplateResolvesInControllerDirectory() {
		$this->assertSame('app:Nesting/parent[child]', $this->renderedBy('/nesting/extends'));
	}

	public function testExtendFromTemplateOutsideControllerDirectoryResolvesInControllerDirectory() {
		$this->assertSame('app:Nesting/parent[child]', $this->renderedBy('/nesting/extendsoutside'));
	}

	public function testCamelCaseExtendNameFromTemplateIsUnderscored() {
		$this->assertSame('app:Nesting/parent_view[child]', $this->renderedBy('/nesting/extendscamel'));
	}

	public function testExtendNameWithSlashFromTemplateIsNotUnderscored() {
		$this->assertSame('app:Nesting/Sub/parentView[child]', $this->renderedBy('/nesting/extendssub'));
	}

	public function testExtendNameWithLeadingSlashIsFromTemplatesRoot() {
		$this->assertSame('app:Common/parent[child]', $this->renderedBy('/nesting/extendsroot'));
	}

	public function testPrefixedExtendFromAppTemplateFindsPluginTemplate() {
		$this->assertSame('plugin:Nesting/plugin_parent[child]', $this->renderedBy('/nesting/extendsplugin'));
	}

	public function testExtendFromElementResolvesInElementDirectory() {
		$this->assertSame('app:element/element_parent[child]', $this->renderedBy('/nesting/extendelement'));
	}

	public function testCamelCaseExtendNameFromElementIsNotUnderscored() {
		$this->assertSame('app:element/camelParent[child]', $this->renderedBy('/nesting/extendelementcamel'));
	}

	public function testExtendFromLayoutResolvesInLayoutDirectory() {
		$this->assertSame('app:layout/layout_parent[inner(body)]', $this->renderedBy('/nesting/extendlayout'));
	}

	public function testCamelCaseExtendNameFromLayoutIsNotUnderscored() {
		$this->assertSame('app:layout/camelParent[inner(body)]', $this->renderedBy('/nesting/extendlayoutcamel'));
	}

	public function testExtendNameWithLeadingSlashFromElementIsATemplate() {
		$this->assertSame('app:Common/parent[child]', $this->renderedBy('/nesting/extendelementroot'));
	}

	public function testExtendNameWithLeadingSlashFromLayoutIsATemplate() {
		$this->assertSame('app:Common/parent[inner(body)]', $this->renderedBy('/nesting/extendlayoutroot'));
	}

	public function testRenderFromPluginTemplateFindsPluginTemplate() {
		$this->assertSame('plugin:Things/nested_target', $this->renderedBy('/probe/things/nestedrender'));
	}

	public function testRenderFromPluginTemplateFallsBackToAppTemplate() {
		$this->assertSame('app:Things/nested_app_only', $this->renderedBy('/probe/things/nestedrenderapp'));
	}

	public function testRenderFromFallbackTemplateResolvesInControllerPlugin() {
		$this->assertSame('plugin:Things/nested_target', $this->renderedBy('/probe/things/nestedfallback'));
	}

	public function testRenderFromPrefixedPluginTemplateResolvesInApp() {
		$this->assertSame('app:Nesting/nested_target', $this->renderedBy('/nesting/prefixedrender'));
	}

	public function testExtendFromPluginTemplateFindsPluginTemplate() {
		$this->assertSame('plugin:Things/nested_parent[child]', $this->renderedBy('/probe/things/nestedextend'));
	}

	public function testExtendFromPluginTemplateFallsBackToAppTemplate() {
		$this->assertSame('app:Things/nested_app_parent[child]', $this->renderedBy('/probe/things/nestedextendapp'));
	}

	public function testExtendFromFallbackTemplateResolvesInControllerPlugin() {
		$this->assertSame('plugin:Things/nested_parent[child]', $this->renderedBy('/probe/things/nestedextendfallback'));
	}

	public function testExtendFromPrefixedPluginTemplateResolvesInApp() {
		$this->assertSame('app:Nesting/nested_parent[child]', $this->renderedBy('/nesting/prefixedextend'));
	}

	public function testRenderFromTemplateFindsThemeTemplate() {
		$this->assertSame('theme:Nesting/themed_target', $this->renderedBy('/nesting/themedrender'));
	}

	public function testExtendFromTemplateFindsThemeTemplate() {
		$this->assertSame('theme:Nesting/themed_parent[child]', $this->renderedBy('/nesting/themedextend'));
	}

	public function testPrefixedRenderFromAppTemplateFindsPluginTemplate() {
		$this->assertSame('plugin:Nesting/nested_target', $this->renderedBy('/nesting/prefixedrenderplugin'));
	}

	public function testPrefixedRenderFromTemplateFallsBackToAppTemplate() {
		$this->assertSame('app:Nesting/other', $this->renderedBy('/nesting/prefixedrenderfallback'));
	}

	public function testPrefixedExtendFromTemplateFallsBackToAppTemplate() {
		$this->assertSame('app:Nesting/parent[child]', $this->renderedBy('/nesting/prefixedextendfallback'));
	}

	public function testRelativeRenderFromTemplateFollowsOverriddenTemplatePath() {
		$this->assertSame('app:Shared/other', $this->renderedBy('/nesting/pathedrender'));
	}

	public function testRelativeExtendFromTemplateFollowsOverriddenTemplatePath() {
		$this->assertSame('app:Shared/parent[child]', $this->renderedBy('/nesting/pathedextend'));
	}
}
