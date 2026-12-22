<?php

namespace App\Test\TestCase;

use Cake\TestSuite\IntegrationTestTrait;
use Cake\TestSuite\TestCase;
use Cake\View\Exception\MissingTemplateException;

/**
 * How a template or element resolves the view files it names with render(), which view file line
 * markers and navigation depend on.
 */
class ViewToViewResolutionTest extends TestCase
{
    use IntegrationTestTrait;

    public function setUp()
    {
        parent::setUp();
        $this->useHttpServer(true);
        $this->disableErrorHandlerMiddleware();
    }

    public function testRenderFromTemplateResolvesInControllerDirectory()
    {
        $this->get('/nesting/renders');
        $this->assertResponseEquals('app:Nesting/other');
    }

    public function testRenderFromTemplateOutsideControllerDirectoryResolvesInControllerDirectory()
    {
        $this->get('/nesting/outside');
        $this->assertResponseEquals('app:Nesting/other');
    }

    public function testCamelCaseRenderNameFromTemplateIsUnderscored()
    {
        $this->get('/nesting/rendercamel');
        $this->assertResponseEquals('app:Nesting/other_view');
    }

    public function testRenderNameWithSlashFromTemplateIsNotUnderscored()
    {
        $this->get('/nesting/rendersub');
        $this->assertResponseEquals('app:Nesting/Sub/otherView');
    }

    public function testRenderNameWithLeadingSlashFromTemplateIsFromTemplatesRoot()
    {
        $this->get('/nesting/renderroot');
        $this->assertResponseEquals('app:Shared/other');
    }

    public function testRenderFromElementResolvesInControllerDirectory()
    {
        $this->get('/nesting/renderelement');
        $this->assertResponseEquals('app:Nesting/other');
    }

    public function testRenderFromPluginTemplateFindsPluginTemplate()
    {
        $this->get('/probe/things/nestedrender');
        $this->assertResponseEquals('plugin:Things/nested_target');
    }

    public function testRenderFromPluginTemplateFallsBackToAppTemplate()
    {
        $this->get('/probe/things/nestedrenderapp');
        $this->assertResponseEquals('app:Things/nested_app_only');
    }

    public function testRenderFromFallbackTemplateResolvesInControllerPlugin()
    {
        $this->get('/probe/things/nestedfallback');
        $this->assertResponseEquals('plugin:Things/nested_target');
    }

    public function testRenderFromPrefixedPluginTemplateResolvesInApp()
    {
        $this->get('/nesting/prefixedrender');
        $this->assertResponseEquals('app:Nesting/nested_target');
    }

    public function testRenderFromTemplateFindsThemeTemplate()
    {
        $this->get('/nesting/themedrender');
        $this->assertResponseEquals('plugin:Nesting/themed_target');
    }

    public function testPrefixedRenderFromAppTemplateFindsPluginTemplate()
    {
        $this->get('/nesting/prefixedrenderplugin');
        $this->assertResponseEquals('plugin:Nesting/nested_target');
    }

    public function testPrefixedRenderFromTemplateFallsBackToAppTemplate()
    {
        $this->get('/nesting/prefixedrenderfallback');
        $this->assertResponseEquals('app:Nesting/other');
    }

    public function testPrefixedRenderFromTemplateOfPluginWithoutTemplatesDirectoryFallsBackToAppTemplate()
    {
        $this->get('/nesting/barepluginrender');
        $this->assertResponseEquals('app:Nesting/other');
    }

    public function testRelativeRenderFromTemplateFollowsOverriddenTemplatePath()
    {
        $this->get('/nesting/pathedrender');
        $this->assertResponseEquals('app:Shared/other');
    }

    public function testRelativeRenderFromTemplateFollowsOlderTemplatePathSetter()
    {
        $this->get('/nesting/olderpathedrender');
        $this->assertResponseEquals('app:Shared/other');
    }

    public function testRenderOfMissingTemplateFromTemplateFails()
    {
        $this->expectException(MissingTemplateException::class);
        $this->expectExceptionMessage('nowhere');
        $this->get('/nesting/rendermissing');
    }

    public function testRenderFromTemplateUnderSubDirIsFoundInTheSubdirectory()
    {
        $this->get('/widgets/subdirrender');
        $this->assertResponseEquals('app:Widgets/json/sub_dir_other');
    }

    public function testPrefixedRenderFromTemplateFindsThemeTemplate()
    {
        $this->get('/nesting/themedprefixedrender');
        $this->assertResponseEquals('theme:Nesting/themed_prefixed');
    }

    public function testRenderNameWithSlashFromPluginTemplateIsUnderThePluginTemplatesRoot()
    {
        $this->get('/probe/things/nestedrendersub');
        $this->assertResponseEquals('plugin:Sub/viewAll');
    }

    public function testPrefixedRenderNameWithSlashFromTemplateIsUnderThePluginTemplatesRoot()
    {
        $this->get('/nesting/prefixedrendersub');
        $this->assertResponseEquals('plugin:Sub/viewAll');
    }

    public function testRenderNameWithSlashFromAppTemplateRenderedByPluginControllerIsUnderThePluginTemplatesRoot()
    {
        $this->get('/probe/joint/rendersub');
        $this->assertResponseEquals('plugin:Sub/viewAll');
    }

    public function testRenderNameWithSlashFromTheSameAppTemplateRenderedByAppControllerIsUnderTheControllerDirectory()
    {
        $this->get('/joint/rendersub');
        $this->assertResponseEquals('app:Joint/Sub/viewAll');
    }

    public function testRenderNameWithSlashFromTemplateUnderSubDir()
    {
        $this->get('/widgets/subdirrendersub');
        $this->assertResponseEquals('app:Widgets/json/Sub/viewAll');
    }

    public function testRenderFromTemplateDeeperInSubDirIsFoundInTheSubdirectoryOfTheTemplatePath()
    {
        $this->get('/widgets/subdirnestedrender');
        $this->assertResponseEquals('app:Widgets/json/sub_dir_other');
    }

    public function testPrefixedRenderNameWithParentDirectoryFromTemplate()
    {
        $this->expectException(MissingTemplateException::class);
        $this->expectExceptionMessage('../Gadgets/view_all');
        $this->get('/nesting/prefixedrenderparent');
    }

    public function testPrefixedRenderNameWithParentDirectoryFromTemplateUnderSubDir()
    {
        $this->get('/widgets/subdirprefixedrenderparent');
        $this->assertResponseEquals('plugin:Gadgets/view_all');
    }

    public function testRenderNameWithTwoParentDirectoriesFromTemplateUnderSubDir()
    {
        $this->get('/widgets/subdirrenderparent');
        $this->assertResponseEquals('app:Gadgets/view_all');
    }

    public function testRelativeRenderFromAppOverrideOfPluginTemplateResolvesInThePlugin()
    {
        $this->get('/probe/things/overriderender');
        $this->assertResponseEquals('plugin:Things/other');
    }

    public function testRenderNameWithSlashFromPluginTemplateAfterSetTemplatePathIsUnderThatPathInThePlugin()
    {
        $this->get('/probe/things/nestedrendersubafterpath');
        $this->assertResponseEquals('plugin:Gadgets/Sub/viewAll');
    }

    public function testRenderNameWithSlashFromPluginTemplateUnderRoutingPrefixIsUnderThePrefixedPath()
    {
        $this->get('/probe/admin/things/nestedrendersub');
        $this->assertResponseEquals('plugin:Admin/Things/Sub/viewAll');
    }

    public function testPrefixedRenderNameWithSlashFromTemplateOutsideThePrefixedControllerDirectoryIsUnderThePrefixedPath()
    {
        $this->get('/admin/nesting/outside');
        $this->assertResponseEquals('plugin:Admin/Nesting/Sub/viewAll');
    }

    public function testVariableSetInTemplateBeforeRenderReachesTemplateAtThePluginTemplatesRoot()
    {
        $this->get('/probe/things/nestedrendervariable');
        $this->assertResponseEquals('plugin:Sub/showsVariable:set-in-caller');
    }

    public function testRelativeRenderFromTemplateFollowsTemplatePathSetInInitialize()
    {
        $this->get('/path-in-initialize/relative');
        $this->assertResponseEquals('app:Shared/other');
    }

    public function testRelativeRenderFromTemplateFollowsTemplatePathSetInBeforeFilter()
    {
        $this->get('/path-in-before-filter/relative');
        $this->assertResponseEquals('app:Shared/other');
    }

    public function testRelativeRenderFromOneTemplateFollowsTheTemplatePathOfEachAction()
    {
        $this->get('/nesting/pathedrender');
        $this->assertResponseEquals('app:Shared/other');

        $this->get('/nesting/pathedrendergadgets');
        $this->assertResponseEquals('app:Gadgets/other');
    }

    public function testRelativeRenderFromTemplateFollowsViewPathPropertyAssignedInAction()
    {
        $this->get('/nesting/propertypathedrender');
        $this->assertResponseEquals('app:Shared/other');
    }

    public function testRelativeRenderFromTemplateFollowsDeclaredViewPathProperty()
    {
        $this->deprecated(function () {
            $this->get('/declared-view-path/relative');
        });
        $this->assertResponseEquals('app:Shared/other');
    }

    public function testRelativeRenderFromTemplateFollowsBeforeFilterOverInitialize()
    {
        $this->get('/path-order/relative');
        $this->assertResponseEquals('app:Shared/other');
    }

    public function testRelativeRenderFromTemplateFollowsActionOverBeforeFilter()
    {
        $this->get('/path-order/inaction');
        $this->assertResponseEquals('app:Gadgets/other');
    }

    public function testRelativeRenderFromTemplateIgnoresParentBeforeFilterTheChildDoesNotCall()
    {
        $this->get('/silent-hook/relative');
        $this->assertResponseEquals('app:SilentHook/other');
    }

    public function testRelativeRenderFromTemplateFollowsParentBeforeFilterTheChildCalls()
    {
        $this->get('/calling-hook/relative');
        $this->assertResponseEquals('app:Shared/other');
    }

    public function testRelativeRenderFromTemplateFollowsParentBeforeFilterCalledAfterTheChildSetsThePath()
    {
        $this->get('/late-parent-hook/relative');
        $this->assertResponseEquals('app:Shared/other');
    }
}
