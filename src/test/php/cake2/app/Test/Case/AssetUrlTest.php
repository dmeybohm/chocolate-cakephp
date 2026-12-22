<?php

App::uses('CakeTestCase', 'TestSuite');
App::uses('View', 'View');
App::uses('AppHelper', 'View/Helper');
App::uses('Controller', 'Controller');
App::uses('CakeRequest', 'Network');

/**
 * Which webroot file an asset name stands for, which asset navigation depends on.
 */
class AssetUrlTest extends CakeTestCase {

	protected function _viewIn($plugin, $theme = null) {
		$request = new CakeRequest('/', false);
		$request->webroot = '/';
		$view = new View(new Controller($request));
		$view->plugin = $plugin;
		$view->theme = $theme;
		return $view;
	}

	protected function _css($view, $name) {
		return $view->Html->assetUrl($name, array('pathPrefix' => Configure::read('App.cssBaseUrl'), 'ext' => '.css'));
	}

	public function testNameGetsDirectoryAndExtension() {
		$view = $this->_viewIn(null);
		$this->assertSame('/css/shared.css', $this->_css($view, 'shared'));
		$this->assertContains('href="/css/shared.css"', $view->Html->css('shared'));
		$this->assertContains('src="/js/shared.js"', $view->Html->script('shared'));
		$this->assertContains('src="/img/shared.png"', $view->Html->image('shared.png'));
	}

	public function testExtensionAlreadyPresentIsNotRepeated() {
		$this->assertSame('/css/shared.css', $this->_css($this->_viewIn(null), 'shared.css'));
	}

	public function testLeadingSlashSkipsAssetDirectory() {
		$this->assertSame('/vendor/shared.css', $this->_css($this->_viewIn(null), '/vendor/shared'));
	}

	public function testQueryStringIsKeptAndSuppressesTheExtension() {
		$view = $this->_viewIn(null);
		$image = $view->Html->assetUrl('shared.png?v=1', array('pathPrefix' => Configure::read('App.imageBaseUrl')));
		$this->assertSame('/img/shared.png?v=1', $image);
		$this->assertSame('/css/shared.css?v=1', $this->_css($view, 'shared.css?v=1'));
		$this->assertSame('/css/shared?v=1', $this->_css($view, 'shared?v=1'));
	}

	public function testUnprefixedNameInPluginViewIsAppAsset() {
		$this->assertSame('/css/shared.css', $this->_css($this->_viewIn('Probe'), 'shared'));
	}

	public function testPrefixedNameIsPluginAsset() {
		$this->assertSame('/probe/css/shared.css', $this->_css($this->_viewIn(null), 'Probe.shared'));
	}

	public function testPrefixOfUnloadedPluginIsPartOfFileName() {
		$view = $this->_viewIn(null);
		$this->assertSame('/css/Unloaded.shared.css', $this->_css($view, 'Unloaded.shared'));
		$this->assertContains('src="/js/jquery.min.js"', $view->Html->script('jquery.min'));
	}

	public function testThemeAssetShadowsAppAsset() {
		$this->assertSame('/theme/Skin/css/shared.css', $this->_css($this->_viewIn(null, 'Skin'), 'shared'));
	}

	public function testThemeFallsBackToAppAsset() {
		$this->assertSame('/css/app_only.css', $this->_css($this->_viewIn(null, 'Skin'), 'app_only'));
	}

	public function testHtmlHelperUnderAnAliasUsesTheSameUrl() {
		$view = $this->_viewIn(null);
		$view->helpers = array('MyHtml' => array('className' => 'Html'));
		$view->loadHelpers();
		$this->assertContains('href="/css/shared.css"', $view->MyHtml->css('shared'));
	}

}
