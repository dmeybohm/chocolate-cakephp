<?php
declare(strict_types=1);

namespace App\Test\TestCase;

use Cake\Controller\Controller;
use Cake\Controller\Exception\MissingActionException;
use Cake\TestSuite\IntegrationTestTrait;
use Cake\TestSuite\TestCase;
use ReflectionClass;
use ReflectionMethod;

/**
 * Which methods of a controller are actions, which the default template of a controller method
 * depends on.
 */
class ControllerActionTest extends TestCase
{
    use IntegrationTestTrait;

    public function setUp(): void
    {
        parent::setUp();
        $this->disableErrorHandlerMiddleware();
    }

    public function testOverriddenHookIsNotAnAction(): void
    {
        $this->expectException(MissingActionException::class);
        $this->get('/actions/before-render');
    }

    public function testOverriddenTraitMethodIsNotAnAction(): void
    {
        $this->expectException(MissingActionException::class);
        $this->get('/actions/view-builder');
    }

    public function testProtectedMethodIsNotAnAction(): void
    {
        $this->expectException(MissingActionException::class);
        $this->get('/actions/guarded');
    }

    public function testPublicOverrideOfProtectedFrameworkMethodIsNotAnAction(): void
    {
        $this->expectException(MissingActionException::class);
        $this->get('/actions-widened');
    }

    public function testUnderscorePrefixedPublicMethodIsAnAction(): void
    {
        $this->get('/actions-hidden');
        $this->assertResponseEquals('app:Actions/_hidden');
    }

    public function testFrameworkControllerPublicMethodNames(): void
    {
        $names = [];
        foreach ((new ReflectionClass(Controller::class))->getMethods(ReflectionMethod::IS_PUBLIC) as $method) {
            $names[] = $method->getName();
        }
        sort($names);

        $this->assertSame([
            '__construct', '__get', '__set', 'addViewClasses', 'afterFilter', 'beforeFilter',
            'beforeRedirect', 'beforeRender', 'components', 'createView', 'disableAutoRender',
            'dispatchEvent', 'enableAutoRender', 'fetchModel', 'fetchTable', 'getAction',
            'getEventManager', 'getMiddleware', 'getModelType', 'getName', 'getPlugin',
            'getRequest', 'getResponse', 'getTableLocator', 'implementedEvents', 'initialize',
            'invokeAction', 'isAction', 'isAutoRenderEnabled', 'loadComponent', 'loadModel', 'log',
            'middleware', 'modelFactory', 'paginate', 'redirect', 'referer', 'render', 'set',
            'setAction', 'setEventManager', 'setModelType', 'setName', 'setPlugin', 'setRequest',
            'setResponse', 'setTableLocator', 'shutdownProcess', 'startupProcess', 'viewBuilder',
            'viewClasses',
        ], $names);
    }

    public function testFrameworkControllerNonPublicMethodNames(): void
    {
        $names = [];
        foreach ((new ReflectionClass(Controller::class))->getMethods() as $method) {
            if (!$method->isPublic()) {
                $names[] = $method->getName();
            }
        }
        sort($names);

        $this->assertSame([
            '_setModelClass', '_templatePath', 'chooseViewClass',
        ], $names);
    }

    public function testSetTemplateInBeforeRenderReplacesActionTemplate(): void
    {
        $this->get('/actions/index?swap=1');
        $this->assertResponseEquals('app:Actions/swapped');
    }

    public function testSetTemplatePathInBeforeFilterMovesActionTemplate(): void
    {
        $this->get('/actions/index?path=1');
        $this->assertResponseEquals('app:Gadgets/index');
    }

    public function testRenderInBeforeFilterRendersInsteadOfTheAction(): void
    {
        $this->get('/actions/index?early=1');
        $this->assertResponseEquals('app:Actions/early');
    }
}
