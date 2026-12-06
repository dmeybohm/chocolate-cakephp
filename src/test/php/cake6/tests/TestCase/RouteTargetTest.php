<?php
declare(strict_types=1);

namespace App\Test\TestCase;

use Acme\Vendored\Controller\RoutedController as VendoredRoutedController;
use App\Controller\Admin\CasedController as AdminCasedController;
use App\Controller\Admin\Reports\RoutedController as AdminReportsRoutedController;
use App\Controller\Admin\RoutedController as AdminRoutedController;
use App\Controller\RoutedController;
use BadMethodCallException;
use Cake\Core\Exception\CakeException;
use Cake\Controller\Exception\MissingActionException;
use Cake\Core\Configure;
use Cake\Http\Exception\MissingControllerException;
use Cake\Routing\Exception\MissingRouteException;
use Cake\Routing\RouteBuilder;
use Cake\Routing\RouteCollection;
use Cake\TestSuite\IntegrationTestTrait;
use Cake\TestSuite\TestCase;
use Probe\Controller\RoutedController as ProbeRoutedController;
use TypeError;

/**
 * How a route target array names a controller class and an action, in the route builder and
 * in URL building, which route target completion and navigation depend on.
 */
class RouteTargetTest extends TestCase
{
    use IntegrationTestTrait;

    public function setUp(): void
    {
        parent::setUp();
        $this->disableErrorHandlerMiddleware();
    }

    public function testControllerKeyIsTheClassShortName(): void
    {
        $this->get('/rt/plain');
        $this->assertResponseEquals(RoutedController::class . '::index');
    }

    public function testDashedRouteCamelizesTheControllerKey(): void
    {
        $this->get('/rt/lower-controller');
        $this->assertResponseEquals(RoutedController::class . '::index');
    }

    public function testLowercaseControllerKeyDoesNotDispatchOnAPlainRoute(): void
    {
        $this->expectException(MissingControllerException::class);
        $this->get('/rt/plain-route/lower-controller');
    }

    public function testActionKeyIsTheMethodName(): void
    {
        $this->get('/rt/camel');
        $this->assertResponseEquals(RoutedController::class . '::viewAll');
    }

    public function testDashedRouteCamelizesTheActionKey(): void
    {
        $this->get('/rt/underscored-action');
        $this->assertResponseEquals(RoutedController::class . '::viewAll');
    }

    public function testUnderscoredActionKeyDoesNotDispatchOnAPlainRoute(): void
    {
        $this->expectException(MissingActionException::class);
        $this->get('/rt/plain-route/underscored-action');
    }

    public function testActionKeyIsCaseSensitive(): void
    {
        $this->expectException(MissingActionException::class);
        $this->get('/rt/lower-action');
    }

    public function testPrefixKeySelectsTheSubNamespace(): void
    {
        $this->get('/rt/keyed-prefix');
        $this->assertResponseEquals(AdminRoutedController::class . '::index');
    }

    public function testNestedPrefixKeyJoinsNamespacesWithASlash(): void
    {
        $this->get('/rt/keyed-nested-prefix');
        $this->assertResponseEquals(AdminReportsRoutedController::class . '::index');
    }

    public function testLowercasePrefixKeyDoesNotDispatch(): void
    {
        $this->expectException(MissingControllerException::class);
        $this->get('/rt/lower-prefix');
    }

    public function testPluginKeySelectsThePluginNamespace(): void
    {
        $this->get('/rt/keyed-plugin');
        $this->assertResponseEquals(ProbeRoutedController::class . '::index');
    }

    public function testPrefixScopeAppliesToItsRoutes(): void
    {
        $this->get('/rt/admin/scoped');
        $this->assertResponseEquals(AdminRoutedController::class . '::index');
    }

    public function testPrefixScopeNameIsKeptAsWritten(): void
    {
        $this->get('/rt/admin/params');
        $this->assertSame(json_encode([
            'plugin' => null,
            'prefix' => 'Admin',
            'controller' => 'Routed',
            'action' => 'params',
        ]), (string)$this->response->getBody());
    }

    public function testNestedPrefixScopesJoinWithASlash(): void
    {
        $this->get('/rt/admin/reports/params');
        $this->assertSame(json_encode([
            'plugin' => null,
            'prefix' => 'Admin/Reports',
            'controller' => 'Routed',
            'action' => 'params',
        ]), (string)$this->response->getBody());
        $this->get('/rt/admin/reports/scoped');
        $this->assertResponseEquals(AdminReportsRoutedController::class . '::index');
    }

    public function testNullPrefixKeyEscapesThePrefixScope(): void
    {
        $this->get('/rt/admin/unprefixed');
        $this->assertResponseEquals(RoutedController::class . '::index');
    }

    public function testFalsePrefixKeyIsRejected(): void
    {
        $builder = new RouteBuilder(new RouteCollection(), '/', ['prefix' => 'Admin']);
        $this->expectException(CakeException::class);
        $builder->connect('/x', ['prefix' => false, 'controller' => 'Routed', 'action' => 'index']);
    }

    public function testScopeParamsSetThePrefix(): void
    {
        $this->get('/rt/scope-prefix/scoped');
        $this->assertResponseEquals(AdminRoutedController::class . '::index');
    }

    public function testScopeParamsBeforeTheCallbackAreRejected(): void
    {
        $builder = new RouteBuilder(new RouteCollection(), '/');
        $this->expectException(TypeError::class);
        $builder->scope('/x', ['prefix' => 'Admin'], static function (RouteBuilder $builder): void {
        });
    }

    public function testPluginScopeAppliesToItsRoutes(): void
    {
        $this->get('/rt/probe/scoped');
        $this->assertResponseEquals(ProbeRoutedController::class . '::index');
    }

    public function testScopeParamsSetThePlugin(): void
    {
        $this->get('/rt/scope-plugin/scoped');
        $this->assertResponseEquals(ProbeRoutedController::class . '::index');
    }

    public function testNullPluginKeyInPluginScopeTargetsTheApp(): void
    {
        $this->get('/rt/probe/app');
        $this->assertResponseEquals(RoutedController::class . '::index');
    }

    public function testOtherPluginKeyInPluginScopeIsRejected(): void
    {
        $builder = new RouteBuilder(new RouteCollection(), '/', ['plugin' => 'Probe']);
        $this->expectException(BadMethodCallException::class);
        $builder->connect('/x', ['plugin' => 'Other', 'controller' => 'Routed', 'action' => 'index']);
    }

    public function testFalsePluginKeyInPluginScopeIsRejected(): void
    {
        $builder = new RouteBuilder(new RouteCollection(), '/', ['plugin' => 'Probe']);
        $this->expectException(BadMethodCallException::class);
        $builder->connect('/x', ['plugin' => false, 'controller' => 'Routed', 'action' => 'index']);
    }

    public function testStringTargetNamesControllerAndAction(): void
    {
        $this->get('/rt/string');
        $this->assertResponseEquals(RoutedController::class . '::index');
    }

    public function testStringTargetTakesAPrefix(): void
    {
        $this->get('/rt/string-prefixed');
        $this->assertResponseEquals(AdminRoutedController::class . '::index');
    }

    public function testStringTargetTakesAPlugin(): void
    {
        $this->get('/rt/string-plugin');
        $this->assertResponseEquals(ProbeRoutedController::class . '::index');
    }

    public function testResourcesNameIsTheController(): void
    {
        $this->get('/rt/routed');
        $this->assertResponseEquals(RoutedController::class . '::index');
    }

    public function testResourcesInPrefixScopeTakesThePrefix(): void
    {
        $this->get('/rt/admin/routed');
        $this->assertResponseEquals(AdminRoutedController::class . '::index');
    }

    public function testUrlControllerAndActionKeysBuildTheUrl(): void
    {
        $this->get('/rt/url?controller=Routed&action=viewAll');
        $this->assertResponseEquals('/rt/camel');
    }

    public function testUrlActionOnlyKeepsTheRequestController(): void
    {
        $this->get('/rt/url?action=viewAll');
        $this->assertResponseEquals('/rt/camel');
    }

    public function testUrlKeepsTheRequestPrefix(): void
    {
        $this->get('/rt/admin/url?controller=Routed&action=index');
        $this->assertResponseEquals('/rt/keyed-prefix');
    }

    public function testUrlFalsePrefixLeavesTheRequestPrefix(): void
    {
        $this->get('/rt/admin/url?prefix=false&controller=Routed&action=index');
        $this->assertResponseEquals('/rt/plain');
    }

    public function testUrlKeepsTheRequestPlugin(): void
    {
        $this->get('/rt/probe/url?controller=Routed&action=index');
        $this->assertResponseEquals('/rt/keyed-plugin');
    }

    public function testUrlFalsePluginLeavesTheRequestPlugin(): void
    {
        $this->get('/rt/probe/url?plugin=false&controller=Routed&action=index');
        $this->assertResponseEquals('/rt/plain');
    }

    public function testUrlPluginKeySelectsThePlugin(): void
    {
        $this->get('/rt/url?plugin=Probe&controller=Routed&action=index');
        $this->assertResponseEquals('/rt/keyed-plugin');
    }

    public function testUrlPrefixKeyMustMatchTheRouteSpelling(): void
    {
        $this->expectException(MissingRouteException::class);
        $this->get('/rt/url?prefix=admin&controller=Routed&action=index');
    }

    public function testUrlDashedRouteInflectsControllerAndPlugin(): void
    {
        $this->get('/rt/url?plugin=probe&controller=routed&action=index');
        $this->assertResponseEquals('/rt/keyed-plugin');
    }

    public function testInheritedActionDispatches(): void
    {
        $this->get('/rt/inherited');
        $this->assertResponseEquals(RoutedController::class . '::inherited');
    }

    public function testBaseControllerMethodIsNotAnAction(): void
    {
        $this->expectException(MissingActionException::class);
        $this->get('/rt/base-method');
    }

    public function testVendorPluginKeySelectsTheNestedNamespace(): void
    {
        $this->get('/rt/keyed-vendor-plugin');
        $this->assertResponseEquals(VendoredRoutedController::class . '::index');
    }

    public function testVendorPluginScopeAppliesToItsRoutes(): void
    {
        $this->get('/rt/acme/vendored/scoped');
        $this->assertResponseEquals(VendoredRoutedController::class . '::index');
    }

    public function testStringTargetTakesAVendorPlugin(): void
    {
        $this->get('/rt/string-vendor-plugin');
        $this->assertResponseEquals(VendoredRoutedController::class . '::index');
    }

    public function testUrlNoActionKeyCopiesTheRequestActionForTheSameController(): void
    {
        $this->get('/rt/url?controller=Routed');
        $this->assertResponseEquals('/rt/url');
    }

    public function testUrlNoActionKeyCopiesTheRequestActionAcrossPlugins(): void
    {
        $this->get('/rt/url?plugin=Probe&controller=Routed');
        $this->assertResponseEquals('/rt/probe/url');
    }

    public function testUrlNoActionKeyDefaultsToIndexForAnotherController(): void
    {
        $this->get('/rt/url?controller=Other');
        $this->assertResponseEquals('/rt/other');
    }

    public function testHelpersBuildUrlsLikeRouterUrl(): void
    {
        $this->get('/rt/links');
        $this->assertResponseContains('link:<a href="/rt/camel">x</a>');
        $this->assertResponseRegExp('#postLink:<form[^>]* action="/rt/camel"#');
        $this->assertResponseContains('build:/rt/camel');
        $this->assertResponseRegExp('#create:<form[^>]* action="/rt/camel"#');
    }

    public function testControllerRedirectBuildsUrlsLikeRouterUrl(): void
    {
        $this->get('/rt/redirecting');
        $this->assertHeader('Location', 'http://localhost/rt/camel');
    }

    public function testUrlNoActionKeyCopiesTheRequestActionAcrossPrefixes(): void
    {
        $this->get('/rt/admin/url?controller=Routed');
        $this->assertResponseEquals('/rt/admin/url');
    }

    public function testHelpersInPluginTemplateKeepTheRequestPlugin(): void
    {
        $this->get('/rt/probe/links');
        $this->assertResponseContains('link:<a href="/rt/probe/camel">x</a>');
        $this->assertResponseContains('build:/rt/probe/camel');
    }

    public function testHelpersInPrefixedTemplateKeepTheRequestPrefix(): void
    {
        $this->get('/rt/admin/links');
        $this->assertResponseContains('link:<a href="/rt/admin/camel">x</a>');
        $this->assertResponseContains('build:/rt/admin/camel');
    }

    public function testUrlInCellTemplateTakesTheCallingRequest(): void
    {
        $this->get('/rt/probe/cellurl');
        $this->assertResponseContains('cell:/rt/probe/camel');
    }

    // The special keys of a URL-building target array

    private function keyedUrl(array $target): string
    {
        $this->get('/rt/keyed-url?' . http_build_query(['target' => json_encode($target)]));

        return (string)$this->response->getBody();
    }

    public function testUrlNameKeyBuildsTheNamedRoute(): void
    {
        $this->assertSame('/rt/named', $this->keyedUrl(['_name' => 'rt-named']));
    }

    public function testUrlExtKeyAddsTheExtension(): void
    {
        $target = ['controller' => 'Other', 'action' => 'exted', '_ext' => 'json'];
        $this->assertSame('/rt/exted.json', $this->keyedUrl($target));
    }

    public function testUrlFullKeyBuildsAFullUrl(): void
    {
        $target = ['controller' => 'Routed', 'action' => 'viewAll', '_full' => true];
        $this->assertSame('http://localhost/rt/camel', $this->keyedUrl($target));
    }

    public function testUrlQueryKeyAddsTheQueryString(): void
    {
        $target = ['controller' => 'Routed', 'action' => 'viewAll', '?' => ['page' => '2']];
        $this->assertSame('/rt/camel?page=2', $this->keyedUrl($target));
    }

    public function testUrlFragmentKeyAddsTheFragment(): void
    {
        $target = ['controller' => 'Routed', 'action' => 'viewAll', '#' => 'top'];
        $this->assertSame('/rt/camel#top', $this->keyedUrl($target));
    }

    public function testUrlHostKeyBuildsAFullUrlOnTheHost(): void
    {
        $target = ['controller' => 'Routed', 'action' => 'viewAll', '_host' => 'example.com'];
        $this->assertSame('http://example.com/rt/camel', $this->keyedUrl($target));
    }

    public function testUrlSchemeKeyBuildsAFullUrlWithTheScheme(): void
    {
        $target = ['controller' => 'Routed', 'action' => 'viewAll', '_scheme' => 'https'];
        $this->assertSame('https://localhost/rt/camel', $this->keyedUrl($target));
    }

    public function testUrlPortKeyBuildsAFullUrlOnThePort(): void
    {
        $target = ['controller' => 'Routed', 'action' => 'viewAll', '_port' => 8080];
        $this->assertSame('http://localhost:8080/rt/camel', $this->keyedUrl($target));
    }

    public function testUrlMethodKeySelectsTheRouteConnectedForTheMethod(): void
    {
        $this->assertSame('/rt/get-only', $this->keyedUrl(['controller' => 'Other', 'action' => 'methoded']));
        $target = ['controller' => 'Other', 'action' => 'methoded', '_method' => 'POST'];
        $this->assertSame('/rt/post-only', $this->keyedUrl($target));
    }

    public function testMethodKeyInConnectLimitsTheRouteToTheMethod(): void
    {
        $this->post('/rt/methoded');
        $this->assertResponseEquals(RoutedController::class . '::index');
        $this->get('/rt/methoded');
        $this->assertResponseEquals(RoutedController::class . '::viewAll');
    }

    public function testUrlHttpsKeyBuildsAnHttpsUrl(): void
    {
        $target = ['controller' => 'Routed', 'action' => 'viewAll', '_https' => true];
        $this->assertSame('https://localhost/rt/camel', $this->keyedUrl($target));
    }

    public function testUrlPathKeyNamesTheControllerAndAction(): void
    {
        $this->assertSame('/rt/camel', $this->keyedUrl(['_path' => 'Routed::viewAll']));
    }

    public function testUrlFalseBaseKeyLeavesOutTheBase(): void
    {
        Configure::write('App.base', '/sub');
        $target = ['controller' => 'Routed', 'action' => 'viewAll'];
        $this->assertSame('/sub/rt/camel', $this->keyedUrl($target));
        $this->assertSame('/rt/camel', $this->keyedUrl($target + ['_base' => false]));
    }

    public function testRedirectTargetTakesTheUrlKeys(): void
    {
        $this->get('/rt/redirect-keyed');
        $this->assertHeader('Location', 'http://localhost/rt/camel?page=2#top');
    }
}
