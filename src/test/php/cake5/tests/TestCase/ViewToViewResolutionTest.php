<?php
declare(strict_types=1);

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

    public function setUp(): void
    {
        parent::setUp();
        $this->disableErrorHandlerMiddleware();
    }

    public function testRenderFromTemplateResolvesInControllerDirectory(): void
    {
        $this->get('/nesting/renders');
        $this->assertResponseEquals('app:Nesting/other');
    }

    public function testRenderFromTemplateOutsideControllerDirectoryResolvesInControllerDirectory(): void
    {
        $this->get('/nesting/outside');
        $this->assertResponseEquals('app:Nesting/other');
    }

    public function testCamelCaseRenderNameFromTemplateIsUnderscored(): void
    {
        $this->get('/nesting/rendercamel');
        $this->assertResponseEquals('app:Nesting/other_view');
    }

    public function testRenderNameWithSlashFromTemplateIsNotUnderscored(): void
    {
        $this->get('/nesting/rendersub');
        $this->assertResponseEquals('app:Nesting/Sub/otherView');
    }

    public function testRenderNameWithLeadingSlashFromTemplateIsFromTemplatesRoot(): void
    {
        $this->get('/nesting/renderroot');
        $this->assertResponseEquals('app:Shared/other');
    }

    public function testRenderFromElementResolvesInControllerDirectory(): void
    {
        $this->get('/nesting/renderelement');
        $this->assertResponseEquals('app:Nesting/other');
    }

    public function testRenderFromPluginTemplateFindsPluginTemplate(): void
    {
        $this->get('/probe/things/nestedrender');
        $this->assertResponseEquals('plugin:Things/nested_target');
    }

    public function testRenderFromPluginTemplateFallsBackToAppTemplate(): void
    {
        $this->get('/probe/things/nestedrenderapp');
        $this->assertResponseEquals('app:Things/nested_app_only');
    }

    public function testRenderFromFallbackTemplateResolvesInControllerPlugin(): void
    {
        $this->get('/probe/things/nestedfallback');
        $this->assertResponseEquals('plugin:Things/nested_target');
    }

    public function testRenderFromPrefixedPluginTemplateResolvesInApp(): void
    {
        $this->get('/nesting/prefixedrender');
        $this->assertResponseEquals('app:Nesting/nested_target');
    }

    public function testRenderFromTemplateFindsThemeTemplate(): void
    {
        $this->get('/nesting/themedrender');
        $this->assertResponseEquals('plugin:Nesting/themed_target');
    }

    public function testPrefixedRenderFromAppTemplateFindsPluginTemplate(): void
    {
        $this->get('/nesting/prefixedrenderplugin');
        $this->assertResponseEquals('plugin:Nesting/nested_target');
    }

    public function testPrefixedRenderFromTemplateFallsBackToAppTemplate(): void
    {
        $this->get('/nesting/prefixedrenderfallback');
        $this->assertResponseEquals('app:Nesting/other');
    }

    public function testPrefixedRenderFromTemplateOfPluginWithoutTemplatesDirectoryFallsBackToAppTemplate(): void
    {
        $this->get('/nesting/barepluginrender');
        $this->assertResponseEquals('app:Nesting/other');
    }

    public function testRelativeRenderFromTemplateFollowsOverriddenTemplatePath(): void
    {
        $this->get('/nesting/pathedrender');
        $this->assertResponseEquals('app:Shared/other');
    }

    public function testRenderOfMissingTemplateFromTemplateFails(): void
    {
        $this->expectException(MissingTemplateException::class);
        $this->expectExceptionMessage('nowhere');
        $this->get('/nesting/rendermissing');
    }

    public function testRenderFromTemplateUnderSubDirIsFoundInTheSubdirectory(): void
    {
        $this->get('/widgets/subdirrender');
        $this->assertResponseEquals('app:Widgets/json/sub_dir_other');
    }

    public function testPrefixedRenderFromTemplateFindsThemeTemplate(): void
    {
        $this->get('/nesting/themedprefixedrender');
        $this->assertResponseEquals('theme:Nesting/themed_prefixed');
    }

    public function testRenderNameWithSlashFromPluginTemplateIsUnderThePluginTemplatesRoot(): void
    {
        $this->get('/probe/things/nestedrendersub');
        $this->assertResponseEquals('plugin:Sub/viewAll');
    }

    public function testPrefixedRenderNameWithSlashFromTemplateIsUnderThePluginTemplatesRoot(): void
    {
        $this->get('/nesting/prefixedrendersub');
        $this->assertResponseEquals('plugin:Sub/viewAll');
    }

    public function testRenderNameWithSlashFromAppTemplateRenderedByPluginControllerIsUnderThePluginTemplatesRoot(): void
    {
        $this->get('/probe/joint/rendersub');
        $this->assertResponseEquals('plugin:Sub/viewAll');
    }

    public function testRenderNameWithSlashFromTheSameAppTemplateRenderedByAppControllerIsUnderTheControllerDirectory(): void
    {
        $this->get('/joint/rendersub');
        $this->assertResponseEquals('app:Joint/Sub/viewAll');
    }

    public function testRenderNameWithSlashFromTemplateUnderSubDir(): void
    {
        $this->get('/widgets/subdirrendersub');
        $this->assertResponseEquals('app:Widgets/json/Sub/viewAll');
    }

    public function testRenderFromTemplateDeeperInSubDirIsFoundInTheSubdirectoryOfTheTemplatePath(): void
    {
        $this->get('/widgets/subdirnestedrender');
        $this->assertResponseEquals('app:Widgets/json/sub_dir_other');
    }

    public function testPrefixedRenderNameWithParentDirectoryFromTemplate(): void
    {
        $this->expectException(MissingTemplateException::class);
        $this->expectExceptionMessage('../Gadgets/view_all');
        $this->get('/nesting/prefixedrenderparent');
    }

    public function testPrefixedRenderNameWithParentDirectoryFromTemplateUnderSubDir(): void
    {
        $this->get('/widgets/subdirprefixedrenderparent');
        $this->assertResponseEquals('plugin:Gadgets/view_all');
    }

    public function testRenderNameWithTwoParentDirectoriesFromTemplateUnderSubDir(): void
    {
        $this->get('/widgets/subdirrenderparent');
        $this->assertResponseEquals('app:Gadgets/view_all');
    }
}
