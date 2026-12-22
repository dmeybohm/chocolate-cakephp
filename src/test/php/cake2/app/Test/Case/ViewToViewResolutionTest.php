<?php

App::uses('ControllerTestCase', 'TestSuite');

/**
 * How a template or element resolves the view files it names with render(), which view file line
 * markers and navigation depend on.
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

	public function testRenderFromTemplateFindsThemeTemplate() {
		$this->assertSame('theme:Nesting/themed_target', $this->renderedBy('/nesting/themedrender'));
	}

	public function testPrefixedRenderFromAppTemplateFindsPluginTemplate() {
		$this->assertSame('plugin:Nesting/nested_target', $this->renderedBy('/nesting/prefixedrenderplugin'));
	}

	public function testPrefixedRenderFromTemplateFallsBackToAppTemplate() {
		$this->assertSame('app:Nesting/other', $this->renderedBy('/nesting/prefixedrenderfallback'));
	}

	public function testPrefixedRenderFromTemplateOfPluginWithoutTemplatesDirectoryFallsBackToAppTemplate() {
		$this->assertSame('app:Nesting/other', $this->renderedBy('/nesting/barepluginrender'));
	}

	public function testRelativeRenderFromTemplateFollowsOverriddenTemplatePath() {
		$this->assertSame('app:Shared/other', $this->renderedBy('/nesting/pathedrender'));
	}

	public function testRenderOfMissingTemplateFromTemplateFails() {
		$this->setExpectedException('MissingViewException', 'Nesting/nowhere.ctp');
		$level = ob_get_level();
		try {
			$this->renderedBy('/nesting/rendermissing');
		} finally {
			// The exception leaves the buffer of the template that was rendering open:
			while (ob_get_level() > $level) {
				ob_end_clean();
			}
		}
	}

	public function testRenderFromTemplateUnderSubDirIsFoundInTheSubdirectory() {
		$this->assertSame('app:Widgets/json/sub_dir_other', $this->renderedBy('/widgets/subdirrender'));
	}

	public function testPrefixedRenderFromTemplateFindsThemeTemplate() {
		$this->assertSame('theme:Nesting/themed_prefixed', $this->renderedBy('/nesting/themedprefixedrender'));
	}

	public function testRenderNameWithSlashFromPluginTemplateIsUnderThePluginTemplatesRoot() {
		$this->assertSame('plugin:Sub/viewAll', $this->renderedBy('/probe/things/nestedrendersub'));
	}

	public function testPrefixedRenderNameWithSlashFromTemplateIsUnderThePluginTemplatesRoot() {
		$this->assertSame('plugin:Sub/viewAll', $this->renderedBy('/nesting/prefixedrendersub'));
	}

	public function testRenderNameWithSlashFromAppTemplateRenderedByPluginControllerIsUnderThePluginTemplatesRoot() {
		$this->assertSame('plugin:Sub/viewAll', $this->renderedBy('/probe/joint/rendersub'));
	}

	/**
	 * @runInSeparateProcess
	 * @preserveGlobalState disabled
	 */
	public function testRenderNameWithSlashFromTheSameAppTemplateRenderedByAppControllerIsUnderTheControllerDirectory() {
		$this->assertSame('app:Joint/Sub/viewAll', $this->renderedBy('/joint/rendersub'));
	}

	public function testRenderNameWithSlashFromTemplateUnderSubDir() {
		$this->assertSame('app:Widgets/json/Sub/viewAll', $this->renderedBy('/widgets/subdirrendersub'));
	}

	public function testRenderFromTemplateDeeperInSubDirIsFoundInTheSubdirectoryOfTheTemplatePath() {
		$this->assertSame('app:Widgets/json/sub_dir_other', $this->renderedBy('/widgets/subdirnestedrender'));
	}

	public function testPrefixedRenderNameWithParentDirectoryFromTemplate() {
		$this->assertSame('plugin:Gadgets/view_all', $this->renderedBy('/nesting/prefixedrenderparent'));
	}

	public function testPrefixedRenderNameWithParentDirectoryFromTemplateUnderSubDir() {
		$this->assertSame('plugin:Gadgets/view_all', $this->renderedBy('/widgets/subdirprefixedrenderparent'));
	}

	public function testRelativeRenderFromAppOverrideOfPluginTemplateResolvesInThePlugin() {
		$this->assertSame('plugin:Things/other', $this->renderedBy('/probe/things/overriderender'));
	}

	public function testRenderNameWithSlashFromPluginTemplateAfterSetTemplatePathIsUnderThatPathInThePlugin() {
		$this->assertSame('plugin:Gadgets/Sub/viewAll', $this->renderedBy('/probe/things/nestedrendersubafterpath'));
	}

	public function testVariableSetInTemplateBeforeRenderReachesTemplateAtThePluginTemplatesRoot() {
		$this->assertSame('plugin:Sub/showsVariable:set-in-caller', $this->renderedBy('/probe/things/nestedrendervariable'));
	}

	public function testRelativeRenderFromTemplateFollowsTemplatePathSetInBeforeFilter() {
		$this->assertSame('app:Shared/other', $this->renderedBy('/path_in_before_filter/relative'));
	}

	public function testRelativeRenderFromTemplateFollowsDeclaredViewPathProperty() {
		$this->assertSame('app:Shared/other', $this->renderedBy('/declared_view_path/relative'));
	}

	public function testRelativeRenderFromOneTemplateFollowsTheTemplatePathOfEachAction() {
		$this->assertSame('app:Shared/other', $this->renderedBy('/nesting/pathedrender'));
		$this->assertSame('app:Gadgets/other', $this->renderedBy('/nesting/pathedrendergadgets'));
	}

	public function testRelativeRenderFromTemplateFollowsBeforeFilterOverDeclaredViewPathProperty() {
		$this->assertSame('app:Shared/other', $this->renderedBy('/path_order/relative'));
	}

	public function testRelativeRenderFromTemplateFollowsActionOverBeforeFilter() {
		$this->assertSame('app:Gadgets/other', $this->renderedBy('/path_order/inaction'));
	}

	public function testRelativeRenderFromTemplateFollowsParentBeforeFilterOverDeclaredViewPathProperty() {
		$this->assertSame('app:Shared/other', $this->renderedBy('/inherited_path_order/relative'));
	}

	public function testRelativeRenderFromTemplateIgnoresParentBeforeFilterTheChildDoesNotCall() {
		$this->assertSame('app:SilentHook/other', $this->renderedBy('/silent_hook/relative'));
	}

	public function testRelativeRenderFromTemplateFollowsParentBeforeFilterTheChildCalls() {
		$this->assertSame('app:Shared/other', $this->renderedBy('/calling_hook/relative'));
	}

	public function testRelativeRenderFromTemplateFollowsParentBeforeFilterCalledAfterTheChildSetsThePath() {
		$this->assertSame('app:Shared/other', $this->renderedBy('/late_parent_hook/relative'));
	}
}
