<?php

namespace App\Test\TestCase;

use Cake\TestSuite\IntegrationTestTrait;
use Cake\TestSuite\TestCase;
use Cake\View\Exception\MissingElementException;

/**
 * Element resolution, which element navigation and related usages depend on.
 */
class ElementResolutionTest extends TestCase
{
    use IntegrationTestTrait;

    public function setUp()
    {
        parent::setUp();
        $this->disableErrorHandlerMiddleware();
        $this->useHttpServer(true);
    }

    public function testPluginTemplatePrefersPluginElement()
    {
        $this->get('/probe/things/sharedelement');
        $this->assertResponseEquals('plugin:element/shared');
    }

    public function testPluginTemplateFallsBackToAppElement()
    {
        $this->get('/probe/things/appelement');
        $this->assertResponseEquals('app:element/app_only');
    }

    public function testAppTemplateDoesNotReachPluginElementUnprefixed()
    {
        $this->expectException(MissingElementException::class);
        $this->expectExceptionMessage('plugin_only');
        $this->get('/widgets/pluginelement');
    }

    public function testWronglyCasedElementDirectoryIsNotFound()
    {
        $this->expectException(MissingElementException::class);
        $this->expectExceptionMessage('wrong_case');
        $this->get('/widgets/wrongcaseelement');
    }

    public function testAppTemplateRendersPrefixedPluginElement()
    {
        $this->get('/widgets/prefixedelement');
        $this->assertResponseEquals('plugin:element/plugin_only');
    }

    public function testPrefixedElementFallsBackToAppElement()
    {
        $this->get('/widgets/prefixedappelement');
        $this->assertResponseEquals('app:element/app_only');
    }

    public function testPrefixedElementOfPluginWithoutTemplatesDirectoryFallsBackToAppElement()
    {
        $this->get('/widgets/barepluginelement');
        $this->assertResponseEquals('app:element/app_only');
    }

    public function testPluginTemplateRendersOtherPluginElement()
    {
        $this->get('/probe/things/crosselement');
        $this->assertResponseEquals('other:element/other_only');
    }

    public function testOtherPluginElementFallsBackToAppElement()
    {
        $this->get('/probe/things/crosselementfallback');
        $this->assertResponseEquals('app:element/app_only');
    }

    public function testOtherPluginElementDoesNotFallBackToCallingPlugin()
    {
        $this->expectException(MissingElementException::class);
        $this->expectExceptionMessage('plugin_only');
        $this->get('/probe/things/crosselementnotcaller');
    }

    public function testElementInFallbackTemplateResolvesInControllerPlugin()
    {
        $this->get('/probe/things/fallbackinner');
        $this->assertResponseEquals('plugin:element/shared');
    }

    public function testElementInPrefixedTemplateResolvesInControllerPlugin()
    {
        $this->get('/widgets/prefixedinner');
        $this->assertResponseEquals('app:element/shared');
    }

    public function testElementInOtherPluginTemplateResolvesInControllerPlugin()
    {
        $this->get('/probe/things/crossinner');
        $this->assertResponseEquals('plugin:element/shared');
    }

    public function testCamelCaseElementNameIsNotUnderscored()
    {
        $this->get('/widgets/camelelement');
        $this->assertResponseEquals('app:element/camelElement');
    }

    public function testAppOverrideWinsOverPluginElement()
    {
        $this->get('/probe/things/overriddenelement');
        $this->assertResponseEquals('override:element/overridden_element');
    }

    public function testAppOverrideWinsForPrefixedElement()
    {
        $this->get('/widgets/prefixedoverrideelement');
        $this->assertResponseEquals('override:element/overridden_element');
    }

    public function testThemeElementShadowsAppElement()
    {
        $this->get('/widgets/themedelement');
        $this->assertResponseEquals('plugin:element/shared');
    }

    public function testThemeFallsBackToAppElement()
    {
        $this->get('/widgets/themedappelement');
        $this->assertResponseEquals('app:element/app_only');
    }

    public function testPrefixOfUnloadedPluginIsPartOfElementName()
    {
        $this->get('/widgets/unloadedprefixelement');
        $this->assertResponseEquals('app:element/Unloaded.box');
    }

    public function testVendorPrefixedElementFindsThePluginElement()
    {
        $this->get('/widgets/vendorprefixedelement');
        $this->assertResponseEquals('vendored:element/vendored_only');
    }

    public function testMissingElementWithIgnoreMissingRendersNothing()
    {
        $this->get('/widgets/ignoremissingelement');
        $this->assertResponseEquals('before::after');
    }

    public function testElementInFrameworkTemplatesIsFound()
    {
        $this->get('/widgets/frameworkelement');
        $this->assertResponseEquals('before::after');
    }

    public function testElementUnderRoutingPrefixIsFound()
    {
        $this->get('/admin/widgets/prefixelement');
        $this->assertResponseEquals('app:Admin/element/admin_only');
    }

    public function testElementUnderRoutingPrefixShadowsAppElement()
    {
        $this->get('/admin/widgets/prefixshadow');
        $this->assertResponseEquals('app:Admin/element/prefix_shadowed');
    }

    public function testElementUnderOuterRoutingPrefixIsFoundFromNestedPrefix()
    {
        $this->get('/admin/reports/widgets/outerelement');
        $this->assertResponseEquals('app:Admin/element/admin_only');
    }

    public function testElementUnderNestedRoutingPrefixShadowsOuterPrefix()
    {
        $this->get('/admin/reports/widgets/nestedshadow');
        $this->assertResponseEquals('app:Admin/Reports/element/prefix_shadowed');
    }

    public function testElementPluginOptionFalseStillReadsThePluginPrefix()
    {
        $this->get('/widgets/pluginfalseprefixed');
        $this->assertResponseEquals('plugin:element/plugin_only');
    }

    public function testElementPluginOptionFalseSkipsTheControllerPlugin()
    {
        $this->get('/probe/things/pluginfalseelement');
        $this->assertResponseEquals('app:element/shared');
    }

    public function testElementIgnoresSubDir()
    {
        $this->get('/widgets/subdirappelement');
        $this->assertResponseEquals('app:element/app_only');
    }

    public function testElementInSubDirOfElementDirectoryIsNotFound()
    {
        $this->expectException(MissingElementException::class);
        $this->expectExceptionMessage('sub_dir_only');
        $this->get('/widgets/subdirelement');
    }

    public function testThemeElementWinsForPrefixedElement()
    {
        $this->get('/widgets/themedprefixedelement');
        $this->assertResponseEquals('theme:element/themed_box');
    }

    public function testThemeOverrideOfPluginWinsOverThemeElementForPrefixedElement()
    {
        $this->get('/widgets/themedoverrideelement');
        $this->assertResponseEquals('themeoverride:element/themed_override');
    }

    public function testElementNameWithParentDirectory()
    {
        $this->get('/widgets/parentelement');
        $this->assertResponseEquals('app:Gadgets/view_all');
    }

    public function testElementNameLeavingTheTemplatesDirectory()
    {
        $this->get('/widgets/outsideelement');
        $this->assertResponseEquals('outside:escaped');
    }
}
