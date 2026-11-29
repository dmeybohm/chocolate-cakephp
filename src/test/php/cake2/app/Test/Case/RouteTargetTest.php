<?php

App::uses('CakeTestCase', 'TestSuite');
App::uses('CakeRequest', 'Network');
App::uses('CakeResponse', 'Network');
App::uses('Dispatcher', 'Routing');
App::uses('Router', 'Routing');

/**
 * How a route target array names a controller class and an action, in `Router::connect()` and
 * in URL building, which route target completion and navigation depend on.
 */
class RouteTargetTest extends CakeTestCase {

	private $response;

	public function setUp() {
		parent::setUp();
		Configure::write('App.base', '');
		Router::reload();
	}

	public function tearDown() {
		while (Router::getRequest()) {
			Router::popRequest();
		}
		Configure::write('Routing', array('prefixes' => array('admin')));
		Router::reload();
		parent::tearDown();
	}

	private function dispatch($url) {
		$_SERVER['REQUEST_METHOD'] = 'GET';
		$this->response = $this->getMock('CakeResponse', array('send'));
		$dispatcher = new Dispatcher();
		$dispatcher->dispatch(new CakeRequest($url), $this->response);
		return $this->response->body();
	}

	private function urlBuiltIn($requestUrl, $target) {
		Configure::write('RouteTarget.url', $target);
		return $this->dispatch($requestUrl);
	}

	private function linksBuiltIn($requestUrl, $target) {
		Configure::write('RouteTarget.url', $target);
		return json_decode($this->dispatch($requestUrl), true);
	}

	private function assertLinksAllBuild($expected, $links) {
		$this->assertSame($expected, $links['url']);
		$this->assertContains('href="' . $expected . '"', $links['link']);
		$this->assertContains('action="' . $expected . '"', $links['postLink']);
		$this->assertContains('action="' . $expected . '"', $links['postButton']);
		$this->assertContains('action="' . $expected . '"', $links['create']);
	}

	// Naming and dispatch

	public function testUnderscoredControllerKeyDispatchesToTheCamelizedClass() {
		$this->assertSame('app:RoutedController::view', $this->dispatch('/rt/lower'));
		$this->assertSame('app:RoutedThingsController::index', $this->dispatch('/rt/two-lower'));
	}

	public function testCamelCaseControllerKeyDispatchesToo() {
		$this->assertSame('app:RoutedController::view', $this->dispatch('/rt/camel'));
		$this->assertSame('app:RoutedThingsController::index', $this->dispatch('/rt/two-camel'));
	}

	public function testUnderscoredPluginKeySelectsThePlugin() {
		$this->assertSame('probe:ProbedController::index', $this->dispatch('/rt/plugin-lower'));
	}

	public function testCamelCasePluginKeySelectsThePluginToo() {
		$this->assertSame('probe:ProbedController::index', $this->dispatch('/rt/plugin-camel'));
	}

	public function testNullPluginKeyTargetsTheApp() {
		$this->assertSame('app:RoutedController::view', $this->dispatch('/rt/plugin-null'));
	}

	public function testFalsePluginKeyTargetsTheApp() {
		$this->assertSame('app:RoutedController::view', $this->dispatch('/rt/plugin-false'));
	}

	public function testPluginKeyWithoutControllerKeyNamesThePluginsOwnController() {
		$this->assertSame('probe:ProbeController::index', $this->dispatch('/rt/plugin-only'));
	}

/**
 * @runInSeparateProcess
 * @preserveGlobalState disabled
 */
	public function testPluginKeyDoesNotReachAnAppController() {
		$this->setExpectedException('MissingControllerException');
		$this->dispatch('/rt/plugin-app-controller');
	}

/**
 * @runInSeparateProcess
 * @preserveGlobalState disabled
 */
	public function testNoPluginKeyDoesNotReachAPluginController() {
		$this->setExpectedException('MissingControllerException');
		$this->dispatch('/rt/app-plugin-controller');
	}

/**
 * @runInSeparateProcess
 * @preserveGlobalState disabled
 */
	public function testNoPluginKeyPicksTheAppControllerOfASharedClassName() {
		$this->assertSame('app:TwinsController::index', $this->dispatch('/rt/twin-app'));
	}

/**
 * @runInSeparateProcess
 * @preserveGlobalState disabled
 */
	public function testPluginKeyPicksThePluginControllerOfASharedClassName() {
		$this->assertSame('probe:TwinsController::index', $this->dispatch('/rt/twin-plugin'));
	}

	// Actions

	public function testActionKeyIsTheMethodName() {
		$this->assertSame('app:RoutedController::viewAll', $this->dispatch('/rt/action'));
	}

	public function testActionKeyIsCaseInsensitive() {
		$this->assertSame('app:RoutedController::viewAll', $this->dispatch('/rt/action-case'));
	}

	public function testUnderscoredMethodIsAnAction() {
		$this->assertSame('app:RoutedController::view_all', $this->dispatch('/rt/action-underscored'));
	}

	public function testInheritedActionDispatches() {
		$this->assertSame('app:RoutedController::inherited', $this->dispatch('/rt/action-inherited'));
	}

	public function testBaseControllerMethodIsNotAnAction() {
		$this->setExpectedException('PrivateActionException');
		$this->dispatch('/rt/action-controller-method');
	}

	public function testCakeObjectMethodIsNotAnAction() {
		$this->setExpectedException('PrivateActionException');
		$this->dispatch('/rt/action-object-method');
	}

	public function testProtectedMethodIsNotAnAction() {
		$this->setExpectedException('PrivateActionException');
		$this->dispatch('/rt/action-protected');
	}

	public function testUnderscorePrefixedMethodIsNotAnAction() {
		$this->setExpectedException('PrivateActionException');
		$this->dispatch('/rt/action-hidden');
	}

	public function testPrefixedMethodIsNotAnActionWithoutThePrefix() {
		$this->setExpectedException('PrivateActionException');
		$this->dispatch('/rt/action-prefixed-method');
	}

	public function testPrefixedRouteDoesNotReachAnUnprefixedMethod() {
		$this->setExpectedException('MissingActionException');
		$this->dispatch('/rt/admin-missing');
	}

	// Prefixes

	public function testPrefixFlagRunsThePrefixedMethod() {
		$this->assertSame('app:RoutedController::admin_index', $this->dispatch('/rt/admin-flag'));
	}

	public function testPrefixKeyRunsThePrefixedMethod() {
		$this->assertSame('app:RoutedController::admin_index', $this->dispatch('/rt/admin-prefix'));
	}

	public function testPrefixKeyRegistersAnUnconfiguredPrefix() {
		$this->assertSame(array('admin'), Router::prefixes());
		Router::connect('/rt/manager-prefix', array('controller' => 'routed', 'action' => 'index', 'prefix' => 'manager'));
		$this->assertSame(array('admin', 'manager'), Router::prefixes());
		$this->assertSame('app:RoutedController::manager_index', $this->dispatch('/rt/manager-prefix'));
	}

	public function testFlagOfAnUnconfiguredPrefixIsNotAPrefix() {
		Router::connect('/rt/manager-flag', array('controller' => 'routed', 'action' => 'index', 'manager' => true));
		$this->assertSame(array('admin'), Router::prefixes());
		$this->assertSame('app:RoutedController::index', $this->dispatch('/rt/manager-flag'));
	}

	private function connectManagerFlag() {
		Router::connect('/rt/manager-flag', array('controller' => 'routed', 'action' => 'index', 'manager' => true));
		return $this->dispatch('/rt/manager-flag');
	}

	public function testPrefixesAreReadWhenTheRouterLoads() {
		Configure::write('Routing.prefixes', array('admin', 'manager'));
		Router::reload();
		$this->assertSame(array('admin', 'manager'), Router::prefixes());
		$this->assertSame('app:RoutedController::manager_index', $this->connectManagerFlag());
	}

	public function testPrefixesWrittenAfterTheRouterLoadedAreNotRead() {
		Configure::write('Routing.prefixes', array('admin', 'manager'));
		$this->assertSame(array('admin'), Router::prefixes());
		$this->assertSame('app:RoutedController::index', $this->connectManagerFlag());
	}

	public function testRouterIsNotLoadedWhenCoreAndBootstrapRun() {
		$this->assertFalse(Configure::read('RouteTarget.routerLoadedInCore'));
		$this->assertFalse(Configure::read('RouteTarget.routerLoadedInBootstrap'));
	}

	public function testRouterIsLoadedWhenRoutesRun() {
		Router::reload();
		$this->dispatch('/rt/lower');
		$this->assertSame(array('admin'), Configure::read('RouteTarget.prefixesInRoutes'));
	}

	public function testALaterWriteReplacesThePrefixes() {
		Configure::write('Routing.prefixes', array('admin'));
		Configure::write('Routing.prefixes', array('manager'));
		Router::reload();
		$this->assertSame(array('manager'), Router::prefixes());
		Configure::write('Routing', array('other' => true));
		Router::reload();
		$this->assertSame(array(), Router::prefixes());
	}

	public function testPrefixesMayBeWrittenUnderTheRoutingKey() {
		Configure::write('Routing', array('prefixes' => array('admin', 'manager')));
		Router::reload();
		$this->assertSame('app:RoutedController::manager_index', $this->connectManagerFlag());
	}

	public function testPrefixesMayBeWrittenInAnArrayOfKeys() {
		Configure::write(array('Routing.prefixes' => array('admin', 'manager')));
		Router::reload();
		$this->assertSame('app:RoutedController::manager_index', $this->connectManagerFlag());
		Configure::write(array('Routing' => array('prefixes' => array('admin'))));
		Router::reload();
		$this->assertSame('app:RoutedController::index', $this->connectManagerFlag());
	}

	public function testASinglePrefixMayBeWrittenAsAString() {
		Configure::write('Routing.prefixes', 'manager');
		Router::reload();
		$this->assertSame(array('manager'), Router::prefixes());
		$this->assertSame('app:RoutedController::manager_index', $this->connectManagerFlag());
	}

	public function testPrefixFlagRequestHasThePrefixedActionAndBothPrefixParams() {
		$expected = array('plugin' => null, 'controller' => 'routed', 'action' => 'admin_params', 'prefix' => 'admin', 'admin' => true);
		$this->assertSame($expected, json_decode($this->dispatch('/rt/admin-flag-params'), true));
	}

	public function testPrefixKeyRequestHasNoPrefixFlagParam() {
		$expected = array('plugin' => null, 'controller' => 'routed', 'action' => 'admin_params', 'prefix' => 'admin', 'admin' => 'unset');
		$this->assertSame($expected, json_decode($this->dispatch('/rt/admin-prefix-params'), true));
	}

	// URL building

	public function testUrlControllerAndActionKeysBuildTheUrl() {
		$this->assertSame('/widgets/other', $this->urlBuiltIn('/routed/url', array('controller' => 'widgets', 'action' => 'other')));
	}

	public function testUrlActionOnlyKeepsTheRequestController() {
		$this->assertSame('/routed/other', $this->urlBuiltIn('/routed/url', array('action' => 'other')));
	}

	public function testUrlNoActionKeyCopiesTheRequestActionForTheSameController() {
		$this->assertSame('/routed/url', $this->urlBuiltIn('/routed/url', array('controller' => 'routed')));
	}

	public function testUrlNoActionKeyDefaultsToIndexForAnotherController() {
		$this->assertSame('/widgets', $this->urlBuiltIn('/routed/url', array('controller' => 'widgets')));
	}

	public function testUrlNoActionKeyComparesTheControllerKeyAsWritten() {
		$this->assertSame('/Routed', $this->urlBuiltIn('/routed/url', array('controller' => 'Routed')));
	}

	public function testUrlNoActionKeyCopiesTheRequestActionAcrossPlugins() {
		$this->assertSame('/probe/routed/url', $this->urlBuiltIn('/routed/url', array('plugin' => 'probe', 'controller' => 'routed')));
	}

	public function testUrlControllerKeyIsWrittenIntoTheUrlAsGiven() {
		$this->assertSame('/Routed/other', $this->urlBuiltIn('/routed/url', array('controller' => 'Routed', 'action' => 'other')));
	}

	public function testUrlPrefixFlagSelectsThePrefix() {
		$target = array('controller' => 'routed', 'action' => 'edit', 'admin' => true);
		$this->assertSame('/admin/routed/edit', $this->urlBuiltIn('/routed/url', $target));
	}

	public function testUrlPrefixKeyDoesNotSelectThePrefix() {
		$target = array('controller' => 'routed', 'action' => 'edit', 'prefix' => 'admin');
		$this->assertSame('/routed/edit/prefix:admin', $this->urlBuiltIn('/routed/url', $target));
	}

	public function testUrlKeepsTheRequestPrefix() {
		$this->assertSame('/admin/routed/edit', $this->urlBuiltIn('/admin/routed/url', array('action' => 'edit')));
	}

	public function testUrlFalsePrefixFlagDropsTheRequestPrefix() {
		$this->assertSame('/routed/edit', $this->urlBuiltIn('/admin/routed/url', array('action' => 'edit', 'admin' => false)));
	}

	public function testUrlNullPrefixFlagDropsTheRequestPrefix() {
		$this->assertSame('/routed/edit', $this->urlBuiltIn('/admin/routed/url', array('action' => 'edit', 'admin' => null)));
	}

	public function testUrlDoesNotKeepThePrefixOfARequestRoutedByPrefixKeyAlone() {
		$this->assertSame('/routed/edit', $this->urlBuiltIn('/rt/admin-prefix-build', array('action' => 'edit')));
	}

	public function testUrlPrefixedActionKeyIsStrippedWhenThePrefixIsSet() {
		$target = array('controller' => 'routed', 'action' => 'admin_edit', 'admin' => true);
		$this->assertSame('/admin/routed/edit', $this->urlBuiltIn('/routed/url', $target));
	}

	public function testUrlPrefixedActionKeyIsStrippedWhenThePrefixIsInherited() {
		$this->assertSame('/admin/routed/edit', $this->urlBuiltIn('/admin/routed/url', array('action' => 'admin_edit')));
	}

	public function testUrlNoActionKeyCopiesTheRequestActionWithoutItsPrefix() {
		$this->assertSame('/admin/routed/url', $this->urlBuiltIn('/admin/routed/url', array('controller' => 'routed')));
	}

	public function testUrlNoActionKeyWithFalsePrefixFlagCopiesThePrefixedAction() {
		$target = array('controller' => 'routed', 'admin' => false);
		$this->assertSame('/routed/admin_url', $this->urlBuiltIn('/admin/routed/url', $target));
	}

	public function testUrlKeepsTheRequestPlugin() {
		$this->assertSame('/probe/probed/other', $this->urlBuiltIn('/probe/probed/url', array('action' => 'other')));
	}

	public function testUrlNullPluginKeyDropsTheRequestPlugin() {
		$target = array('plugin' => null, 'controller' => 'routed', 'action' => 'other');
		$this->assertSame('/routed/other', $this->urlBuiltIn('/probe/probed/url', $target));
	}

	public function testUrlFalsePluginKeyDropsTheRequestPlugin() {
		$target = array('plugin' => false, 'controller' => 'routed', 'action' => 'other');
		$this->assertSame('/routed/other', $this->urlBuiltIn('/probe/probed/url', $target));
	}

	public function testUrlPluginKeySelectsThePlugin() {
		$target = array('plugin' => 'probe', 'controller' => 'probed', 'action' => 'other');
		$this->assertSame('/probe/probed/other', $this->urlBuiltIn('/routed/url', $target));
	}

	public function testUrlCamelCasePluginKeyIsWrittenIntoTheUrlAsGiven() {
		$target = array('plugin' => 'Probe', 'controller' => 'probed', 'action' => 'other');
		$this->assertSame('/Probe/probed/other', $this->urlBuiltIn('/routed/url', $target));
	}

	public function testUrlWithACamelCasePluginDoesNotParseBackToThePlugin() {
		$lower = Router::parse('/probe/probed/other');
		$this->assertSame('probe', $lower['plugin']);
		$camel = Router::parse('/Probe/probed/other');
		$this->assertNull($camel['plugin']);
		$this->assertSame('Probe', $camel['controller']);
	}

	// Callers

	public function testHelpersBuildUrlsLikeRouterUrl() {
		$this->assertLinksAllBuild('/routed/other', $this->linksBuiltIn('/routed/links', array('action' => 'other')));
	}

	public function testHelpersInPrefixedTemplateKeepTheRequestPrefix() {
		$this->assertLinksAllBuild('/admin/routed/other', $this->linksBuiltIn('/admin/routed/links', array('action' => 'other')));
	}

	public function testHelpersInPluginTemplateKeepTheRequestPlugin() {
		$this->assertLinksAllBuild('/probe/probed/other', $this->linksBuiltIn('/probe/probed/links', array('action' => 'other')));
	}

	public function testFormCreateWithAModelTakesTheControllerFromTheModelName() {
		$links = $this->linksBuiltIn('/routed/links', array('action' => 'other'));
		$this->assertContains('action="/gadgets/other"', $links['createModel']);
	}

	public function testFormCreateWithAModelKeepsAnExplicitControllerKey() {
		$links = $this->linksBuiltIn('/routed/links', array('controller' => 'widgets', 'action' => 'other'));
		$this->assertContains('action="/widgets/other"', $links['createModel']);
	}

	public function testFormCreateWithAPluginModelTakesTheControllerFromTheModelNameAlone() {
		$links = $this->linksBuiltIn('/routed/links', array('action' => 'other'));
		$this->assertContains('action="/trinkets/other"', $links['createPluginModel']);
	}

	public function testFormCreateWithNoModelTakesTheRequestControllerWhenTheControllerUsesNoModel() {
		$links = $this->linksBuiltIn('/routed/links', array('action' => 'other'));
		$this->assertContains('action="/routed/other"', $links['createNull']);
		$this->assertContains('action="/routed/other"', $links['createOptionsOnly']);
	}

	public function testFormCreateWithNoModelTakesTheControllerFromTheFirstModelTheControllerUses() {
		$links = $this->linksBuiltIn('/forms/links', array('action' => 'other'));
		$this->assertContains('action="/gadgets/other"', $links['createNull']);
		$this->assertContains('action="/gadgets/other"', $links['createOptionsOnly']);
	}

	public function testFormCreateWithNoModelTakesTheControllerFromTheDefaultModel() {
		$links = $this->linksBuiltIn('/sprocket/links', array('action' => 'other'));
		$this->assertContains('action="/sprockets/other"', $links['createNull']);
		$this->assertContains('action="/sprocket/other"', $links['create']);
	}

	public function testControllerRedirectBuildsUrlsLikeRouterUrl() {
		$this->urlBuiltIn('/routed/redirecting', array('action' => 'other'));
		$headers = $this->response->header();
		$this->assertStringEndsWith('/routed/other', $headers['Location']);
	}

	public function testRouterRedirectTargetHasNoRequestDefaults() {
		Router::redirect('/rt/redirect', array('controller' => 'widgets'));
		$routes = Router::$routes;
		$route = end($routes);
		$this->assertInstanceOf('RedirectRoute', $route);
		$this->assertSame('/widgets', Router::url($route->redirect));
	}

	private function mappedControllers() {
		$mapped = array();
		foreach (Router::$routes as $route) {
			$mapped[] = $route->defaults['plugin'] . ':' . $route->defaults['controller'];
		}
		return array_values(array_unique($mapped));
	}

	public function testMapResourcesNameIsTheUnderscoredController() {
		Router::mapResources('routed_things');
		$this->assertSame(array(':routed_things'), $this->mappedControllers());
	}

	public function testMapResourcesUnderscoresACamelCaseName() {
		Router::mapResources('RoutedThings');
		$this->assertSame(array(':routed_things'), $this->mappedControllers());
	}

	public function testMapResourcesTakesAPluginPrefixedName() {
		Router::mapResources('Probe.Probed');
		$this->assertSame(array('probe:probed'), $this->mappedControllers());
	}

	public function testMapResourcesTakesAnArrayOfNames() {
		Router::mapResources(array('routed', 'Probe.probed'));
		$this->assertSame(array(':routed', 'probe:probed'), $this->mappedControllers());
	}

	// The special keys of a URL-building target array

	public function testUrlQueryKeyAddsTheQueryString() {
		$target = array('action' => 'other', '?' => array('page' => '2'));
		$this->assertSame('/routed/other?page=2', $this->urlBuiltIn('/routed/url', $target));
	}

	public function testUrlFragmentKeyAddsTheFragment() {
		$target = array('action' => 'other', '#' => 'top');
		$this->assertSame('/routed/other#top', $this->urlBuiltIn('/routed/url', $target));
	}

	public function testUrlExtKeyAddsTheExtension() {
		$target = array('action' => 'other', 'ext' => 'json');
		$this->assertSame('/routed/other.json', $this->urlBuiltIn('/routed/url', $target));
	}

	public function testUrlFullBaseKeyBuildsAFullUrl() {
		$target = array('action' => 'other', 'full_base' => true);
		$this->assertSame(Router::fullBaseUrl() . '/routed/other', $this->urlBuiltIn('/routed/url', $target));
	}

	public function testUrlFalseBaseKeyLeavesOutTheBase() {
		Configure::write('App.base', '/sub');
		$this->assertSame('/sub/routed/other', $this->urlBuiltIn('/routed/url', array('action' => 'other')));
		$target = array('action' => 'other', 'base' => false);
		$this->assertSame('/routed/other', $this->urlBuiltIn('/routed/url', $target));
	}

	public function testRouterRedirectTargetTakesTheUrlKeys() {
		Router::redirect('/rt/redirect-keyed', array('controller' => 'widgets', '?' => array('page' => '2'), '#' => 'top', 'ext' => 'json'));
		$routes = Router::$routes;
		$route = end($routes);
		$route->stop = false;
		$route->response = $this->getMock('CakeResponse', array('send'));
		$route->parse('/rt/redirect-keyed');
		$headers = $route->response->header();
		$this->assertStringEndsWith('/widgets.json?page=2#top', $headers['Location']);
	}

}
