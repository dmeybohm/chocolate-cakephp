<?php
declare(strict_types=1);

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

    public function setUp(): void
    {
        parent::setUp();
        $this->disableErrorHandlerMiddleware();
    }

    public function testPluginTemplatePrefersPluginElement(): void
    {
        $this->get('/probe/things/sharedelement');
        $this->assertResponseEquals('plugin:element/shared');
    }

    public function testPluginTemplateFallsBackToAppElement(): void
    {
        $this->get('/probe/things/appelement');
        $this->assertResponseEquals('app:element/app_only');
    }

    public function testAppTemplateDoesNotReachPluginElementUnprefixed(): void
    {
        $this->expectException(MissingElementException::class);
        $this->expectExceptionMessage('plugin_only');
        $this->get('/widgets/pluginelement');
    }

    public function testWronglyCasedElementDirectoryIsNotFound(): void
    {
        $this->expectException(MissingElementException::class);
        $this->expectExceptionMessage('wrong_case');
        $this->get('/widgets/wrongcaseelement');
    }

    public function testAppTemplateRendersPrefixedPluginElement(): void
    {
        $this->get('/widgets/prefixedelement');
        $this->assertResponseEquals('plugin:element/plugin_only');
    }

    public function testPrefixedElementFallsBackToAppElement(): void
    {
        $this->get('/widgets/prefixedappelement');
        $this->assertResponseEquals('app:element/app_only');
    }

    public function testPrefixedElementOfPluginWithoutTemplatesDirectoryFallsBackToAppElement(): void
    {
        $this->get('/widgets/barepluginelement');
        $this->assertResponseEquals('app:element/app_only');
    }

    public function testPluginTemplateRendersOtherPluginElement(): void
    {
        $this->get('/probe/things/crosselement');
        $this->assertResponseEquals('other:element/other_only');
    }

    public function testOtherPluginElementFallsBackToAppElement(): void
    {
        $this->get('/probe/things/crosselementfallback');
        $this->assertResponseEquals('app:element/app_only');
    }

    public function testOtherPluginElementDoesNotFallBackToCallingPlugin(): void
    {
        $this->expectException(MissingElementException::class);
        $this->expectExceptionMessage('plugin_only');
        $this->get('/probe/things/crosselementnotcaller');
    }

    public function testElementInFallbackTemplateResolvesInControllerPlugin(): void
    {
        $this->get('/probe/things/fallbackinner');
        $this->assertResponseEquals('plugin:element/shared');
    }

    public function testElementInPrefixedTemplateResolvesInControllerPlugin(): void
    {
        $this->get('/widgets/prefixedinner');
        $this->assertResponseEquals('app:element/shared');
    }

    public function testElementInOtherPluginTemplateResolvesInControllerPlugin(): void
    {
        $this->get('/probe/things/crossinner');
        $this->assertResponseEquals('plugin:element/shared');
    }

    public function testCamelCaseElementNameIsNotUnderscored(): void
    {
        $this->get('/widgets/camelelement');
        $this->assertResponseEquals('app:element/camelElement');
    }

    public function testAppOverrideWinsOverPluginElement(): void
    {
        $this->get('/probe/things/overriddenelement');
        $this->assertResponseEquals('override:element/overridden_element');
    }

    public function testAppOverrideWinsForPrefixedElement(): void
    {
        $this->get('/widgets/prefixedoverrideelement');
        $this->assertResponseEquals('override:element/overridden_element');
    }

    public function testThemeElementShadowsAppElement(): void
    {
        $this->get('/widgets/themedelement');
        $this->assertResponseEquals('plugin:element/shared');
    }

    public function testThemeFallsBackToAppElement(): void
    {
        $this->get('/widgets/themedappelement');
        $this->assertResponseEquals('app:element/app_only');
    }

    public function testPrefixOfUnloadedPluginIsPartOfElementName(): void
    {
        $this->get('/widgets/unloadedprefixelement');
        $this->assertResponseEquals('app:element/Unloaded.box');
    }

    public function testVendorPrefixedElementFindsThePluginElement(): void
    {
        $this->get('/widgets/vendorprefixedelement');
        $this->assertResponseEquals('vendored:element/vendored_only');
    }

    public function testMissingElementWithIgnoreMissingRendersNothing(): void
    {
        $this->get('/widgets/ignoremissingelement');
        $this->assertResponseEquals('before::after');
    }

    public function testElementInFrameworkTemplatesIsFound(): void
    {
        $this->get('/widgets/frameworkelement');
        $this->assertResponseEquals('before::after');
    }

    public function testElementUnderRoutingPrefixIsFound(): void
    {
        $this->get('/admin/widgets/prefixelement');
        $this->assertResponseEquals('app:Admin/element/admin_only');
    }

    public function testElementUnderRoutingPrefixShadowsAppElement(): void
    {
        $this->get('/admin/widgets/prefixshadow');
        $this->assertResponseEquals('app:Admin/element/prefix_shadowed');
    }

    public function testElementUnderOuterRoutingPrefixIsFoundFromNestedPrefix(): void
    {
        $this->get('/admin/reports/widgets/outerelement');
        $this->assertResponseEquals('app:Admin/element/admin_only');
    }

    public function testElementUnderNestedRoutingPrefixShadowsOuterPrefix(): void
    {
        $this->get('/admin/reports/widgets/nestedshadow');
        $this->assertResponseEquals('app:Admin/Reports/element/prefix_shadowed');
    }

    public function testElementPluginOptionFalseStillReadsThePluginPrefix(): void
    {
        $this->get('/widgets/pluginfalseprefixed');
        $this->assertResponseEquals('plugin:element/plugin_only');
    }

    public function testElementPluginOptionFalseSkipsTheControllerPlugin(): void
    {
        $this->get('/probe/things/pluginfalseelement');
        $this->assertResponseEquals('app:element/shared');
    }

    public function testElementIgnoresSubDir(): void
    {
        $this->get('/widgets/subdirappelement');
        $this->assertResponseEquals('app:element/app_only');
    }

    public function testElementInSubDirOfElementDirectoryIsNotFound(): void
    {
        $this->expectException(MissingElementException::class);
        $this->expectExceptionMessage('sub_dir_only');
        $this->get('/widgets/subdirelement');
    }

    public function testThemeElementWinsForPrefixedElement(): void
    {
        $this->get('/widgets/themedprefixedelement');
        $this->assertResponseEquals('theme:element/themed_box');
    }

    public function testThemeOverrideOfPluginWinsOverThemeElementForPrefixedElement(): void
    {
        $this->get('/widgets/themedoverrideelement');
        $this->assertResponseEquals('themeoverride:element/themed_override');
    }

    public function testElementNameWithParentDirectory(): void
    {
        $this->get('/widgets/parentelement');
        $this->assertResponseEquals('app:Gadgets/view_all');
    }

    public function testElementNameLeavingTheTemplatesDirectory(): void
    {
        $this->expectException(\InvalidArgumentException::class);
        $this->expectExceptionMessage('not within any view template path');
        $this->get('/widgets/outsideelement');
    }
}
