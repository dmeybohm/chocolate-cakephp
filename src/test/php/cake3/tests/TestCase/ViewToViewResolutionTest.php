<?php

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

    public function testExtendFromTemplateResolvesInControllerDirectory()
    {
        $this->get('/nesting/extends');
        $this->assertResponseEquals('app:Nesting/parent[child]');
    }

    public function testExtendFromTemplateOutsideControllerDirectoryResolvesInControllerDirectory()
    {
        $this->get('/nesting/extendsoutside');
        $this->assertResponseEquals('app:Nesting/parent[child]');
    }

    public function testCamelCaseExtendNameFromTemplateIsUnderscored()
    {
        $this->get('/nesting/extendscamel');
        $this->assertResponseEquals('app:Nesting/parent_view[child]');
    }

    public function testExtendNameWithSlashFromTemplateIsNotUnderscored()
    {
        $this->get('/nesting/extendssub');
        $this->assertResponseEquals('app:Nesting/Sub/parentView[child]');
    }

    public function testExtendNameWithLeadingSlashIsFromTemplatesRoot()
    {
        $this->get('/nesting/extendsroot');
        $this->assertResponseEquals('app:Common/parent[child]');
    }

    public function testPrefixedExtendFromAppTemplateFindsPluginTemplate()
    {
        $this->get('/nesting/extendsplugin');
        $this->assertResponseEquals('plugin:Nesting/plugin_parent[child]');
    }

    public function testExtendFromElementResolvesInElementDirectory()
    {
        $this->get('/nesting/extendelement');
        $this->assertResponseEquals('app:element/element_parent[child]');
    }

    public function testCamelCaseExtendNameFromElementIsNotUnderscored()
    {
        $this->get('/nesting/extendelementcamel');
        $this->assertResponseEquals('app:element/camelParent[child]');
    }

    public function testExtendFromLayoutResolvesInLayoutDirectory()
    {
        $this->get('/nesting/extendlayout');
        $this->assertResponseEquals('app:layout/layout_parent[inner(body)]');
    }

    public function testCamelCaseExtendNameFromLayoutIsNotUnderscored()
    {
        $this->get('/nesting/extendlayoutcamel');
        $this->assertResponseEquals('app:layout/camelParent[inner(body)]');
    }

    public function testExtendNameWithLeadingSlashFromElementIsATemplate()
    {
        $this->get('/nesting/extendelementroot');
        $this->assertResponseEquals('app:Common/parent[child]');
    }

    public function testExtendNameWithLeadingSlashFromLayoutIsATemplate()
    {
        $this->get('/nesting/extendlayoutroot');
        $this->assertResponseEquals('app:Common/parent[inner(body)]');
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

    public function testExtendFromPluginTemplateFindsPluginTemplate()
    {
        $this->get('/probe/things/nestedextend');
        $this->assertResponseEquals('plugin:Things/nested_parent[child]');
    }

    public function testExtendFromPluginTemplateFallsBackToAppTemplate()
    {
        $this->get('/probe/things/nestedextendapp');
        $this->assertResponseEquals('app:Things/nested_app_parent[child]');
    }

    public function testExtendFromFallbackTemplateResolvesInControllerPlugin()
    {
        $this->get('/probe/things/nestedextendfallback');
        $this->assertResponseEquals('plugin:Things/nested_parent[child]');
    }

    public function testExtendFromPrefixedPluginTemplateResolvesInApp()
    {
        $this->get('/nesting/prefixedextend');
        $this->assertResponseEquals('app:Nesting/nested_parent[child]');
    }

    public function testRenderFromTemplateFindsThemeTemplate()
    {
        $this->get('/nesting/themedrender');
        $this->assertResponseEquals('plugin:Nesting/themed_target');
    }

    public function testExtendFromTemplateFindsThemeTemplate()
    {
        $this->get('/nesting/themedextend');
        $this->assertResponseEquals('plugin:Nesting/themed_parent[child]');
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

    public function testPrefixedExtendFromTemplateFallsBackToAppTemplate()
    {
        $this->get('/nesting/prefixedextendfallback');
        $this->assertResponseEquals('app:Nesting/parent[child]');
    }

    public function testRelativeRenderFromTemplateFollowsOverriddenTemplatePath()
    {
        $this->get('/nesting/pathedrender');
        $this->assertResponseEquals('app:Shared/other');
    }

    public function testRelativeExtendFromTemplateFollowsOverriddenTemplatePath()
    {
        $this->get('/nesting/pathedextend');
        $this->assertResponseEquals('app:Shared/parent[child]');
    }
}
