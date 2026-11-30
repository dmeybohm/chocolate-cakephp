<?php
declare(strict_types=1);

namespace App\Test\TestCase;

use Cake\TestSuite\IntegrationTestTrait;
use Cake\TestSuite\TestCase;

/**
 * How a template, element or layout resolves the view files it names with render() and extend(),
 * which view file line markers and navigation depend on.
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

    public function testExtendFromTemplateResolvesInControllerDirectory(): void
    {
        $this->get('/nesting/extends');
        $this->assertResponseEquals('app:Nesting/parent[child]');
    }

    public function testExtendFromTemplateOutsideControllerDirectoryResolvesInControllerDirectory(): void
    {
        $this->get('/nesting/extendsoutside');
        $this->assertResponseEquals('app:Nesting/parent[child]');
    }

    public function testCamelCaseExtendNameFromTemplateIsUnderscored(): void
    {
        $this->get('/nesting/extendscamel');
        $this->assertResponseEquals('app:Nesting/parent_view[child]');
    }

    public function testExtendNameWithSlashFromTemplateIsNotUnderscored(): void
    {
        $this->get('/nesting/extendssub');
        $this->assertResponseEquals('app:Nesting/Sub/parentView[child]');
    }

    public function testExtendNameWithLeadingSlashIsFromTemplatesRoot(): void
    {
        $this->get('/nesting/extendsroot');
        $this->assertResponseEquals('app:Common/parent[child]');
    }

    public function testPrefixedExtendFromAppTemplateFindsPluginTemplate(): void
    {
        $this->get('/nesting/extendsplugin');
        $this->assertResponseEquals('plugin:Nesting/plugin_parent[child]');
    }

    public function testExtendFromElementResolvesInElementDirectory(): void
    {
        $this->get('/nesting/extendelement');
        $this->assertResponseEquals('app:element/element_parent[child]');
    }

    public function testCamelCaseExtendNameFromElementIsNotUnderscored(): void
    {
        $this->get('/nesting/extendelementcamel');
        $this->assertResponseEquals('app:element/camelParent[child]');
    }

    public function testExtendFromLayoutResolvesInLayoutDirectory(): void
    {
        $this->get('/nesting/extendlayout');
        $this->assertResponseEquals('app:layout/layout_parent[inner(body)]');
    }

    public function testCamelCaseExtendNameFromLayoutIsNotUnderscored(): void
    {
        $this->get('/nesting/extendlayoutcamel');
        $this->assertResponseEquals('app:layout/camelParent[inner(body)]');
    }

    public function testExtendNameWithLeadingSlashFromElementIsATemplate(): void
    {
        $this->get('/nesting/extendelementroot');
        $this->assertResponseEquals('app:Common/parent[child]');
    }

    public function testExtendNameWithLeadingSlashFromLayoutIsATemplate(): void
    {
        $this->get('/nesting/extendlayoutroot');
        $this->assertResponseEquals('app:Common/parent[inner(body)]');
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

    public function testExtendFromPluginTemplateFindsPluginTemplate(): void
    {
        $this->get('/probe/things/nestedextend');
        $this->assertResponseEquals('plugin:Things/nested_parent[child]');
    }

    public function testExtendFromPluginTemplateFallsBackToAppTemplate(): void
    {
        $this->get('/probe/things/nestedextendapp');
        $this->assertResponseEquals('app:Things/nested_app_parent[child]');
    }

    public function testExtendFromFallbackTemplateResolvesInControllerPlugin(): void
    {
        $this->get('/probe/things/nestedextendfallback');
        $this->assertResponseEquals('plugin:Things/nested_parent[child]');
    }

    public function testExtendFromPrefixedPluginTemplateResolvesInApp(): void
    {
        $this->get('/nesting/prefixedextend');
        $this->assertResponseEquals('app:Nesting/nested_parent[child]');
    }

    public function testRenderFromTemplateFindsThemeTemplate(): void
    {
        $this->get('/nesting/themedrender');
        $this->assertResponseEquals('plugin:Nesting/themed_target');
    }

    public function testExtendFromTemplateFindsThemeTemplate(): void
    {
        $this->get('/nesting/themedextend');
        $this->assertResponseEquals('plugin:Nesting/themed_parent[child]');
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

    public function testPrefixedExtendFromTemplateFallsBackToAppTemplate(): void
    {
        $this->get('/nesting/prefixedextendfallback');
        $this->assertResponseEquals('app:Nesting/parent[child]');
    }

    public function testRelativeRenderFromTemplateFollowsOverriddenTemplatePath(): void
    {
        $this->get('/nesting/pathedrender');
        $this->assertResponseEquals('app:Shared/other');
    }

    public function testRelativeExtendFromTemplateFollowsOverriddenTemplatePath(): void
    {
        $this->get('/nesting/pathedextend');
        $this->assertResponseEquals('app:Shared/parent[child]');
    }
}
