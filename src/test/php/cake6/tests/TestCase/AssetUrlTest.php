<?php
declare(strict_types=1);

namespace App\Test\TestCase;

use Cake\Http\ServerRequest;
use Cake\TestSuite\TestCase;
use Cake\View\View;

/**
 * Which webroot file an asset name stands for, which asset navigation depends on.
 */
class AssetUrlTest extends TestCase
{
    public function setUp(): void
    {
        parent::setUp();
        $this->loadPlugins(['Probe', 'Other', 'Acme/Vendored']);
    }

    private function viewIn(?string $plugin, ?string $theme = null): View
    {
        $view = new View(new ServerRequest(['url' => '/']));
        $view->setPlugin($plugin);
        $view->setTheme($theme);

        return $view;
    }

    public function testNameGetsDirectoryAndExtension(): void
    {
        $view = $this->viewIn(null);
        $this->assertSame('/css/shared.css', $view->Url->css('shared'));
        $this->assertSame('/js/shared.js', $view->Url->script('shared'));
        $this->assertSame('/img/shared.png', $view->Url->image('shared.png'));
    }

    public function testExtensionAlreadyPresentIsNotRepeated(): void
    {
        $this->assertSame('/css/shared.css', $this->viewIn(null)->Url->css('shared.css'));
    }

    public function testLeadingSlashSkipsAssetDirectory(): void
    {
        $this->assertSame('/vendor/shared.css', $this->viewIn(null)->Url->css('/vendor/shared'));
    }

    public function testQueryStringIsKeptAndSuppressesTheExtension(): void
    {
        $view = $this->viewIn(null);
        $this->assertSame('/img/shared.png?v=1', $view->Url->image('shared.png?v=1'));
        $this->assertSame('/css/shared.css?v=1', $view->Url->css('shared.css?v=1'));
        $this->assertSame('/css/shared?v=1', $view->Url->css('shared?v=1'));
    }

    public function testUnprefixedNameInPluginViewIsAppAsset(): void
    {
        $this->assertSame('/css/shared.css', $this->viewIn('Probe')->Url->css('shared'));
    }

    public function testPrefixedNameIsPluginAsset(): void
    {
        $this->assertSame('/probe/css/shared.css', $this->viewIn(null)->Url->css('Probe.shared'));
    }

    public function testVendorPrefixedNameIsPluginAsset(): void
    {
        $this->assertSame(
            '/acme/vendored/css/shared.css',
            $this->viewIn(null)->Url->css('Acme/Vendored.shared')
        );
    }

    public function testPrefixOfUnloadedPluginIsPartOfFileName(): void
    {
        $view = $this->viewIn(null);
        $this->assertSame('/css/Unloaded.shared.css', $view->Url->css('Unloaded.shared'));
        $this->assertSame('/js/jquery.min.js', $view->Url->script('jquery.min'));
    }

    public function testThemeAssetShadowsAppAsset(): void
    {
        $this->assertSame('/probe/css/shared.css', $this->viewIn(null, 'Probe')->Url->css('shared'));
    }

    public function testThemeFallsBackToAppAsset(): void
    {
        $this->assertSame('/css/app_only.css', $this->viewIn(null, 'Probe')->Url->css('app_only'));
    }

    public function testHtmlHelperUsesTheSameUrl(): void
    {
        $this->assertStringContainsString(
            'href="/probe/css/shared.css"',
            $this->viewIn('Other')->Html->css('Probe.shared')
        );
    }
}
