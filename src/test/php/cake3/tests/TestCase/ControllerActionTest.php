<?php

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

    public function setUp()
    {
        parent::setUp();
        $this->disableErrorHandlerMiddleware();
        $this->useHttpServer(true);
    }

    public function testOverriddenHookIsNotAnAction()
    {
        $this->expectException(MissingActionException::class);
        $this->get('/actions/before-render');
    }

    public function testOverriddenTraitMethodIsNotAnAction()
    {
        $this->expectException(MissingActionException::class);
        $this->get('/actions/view-builder');
    }

    public function testProtectedMethodIsNotAnAction()
    {
        $this->expectException(MissingActionException::class);
        $this->get('/actions/guarded');
    }

    public function testPublicOverrideOfProtectedFrameworkMethodIsNotAnAction()
    {
        $this->expectException(MissingActionException::class);
        $this->get('/actions-widened');
    }

    public function testUnderscorePrefixedPublicMethodIsAnAction()
    {
        $this->get('/actions-hidden');
        $this->assertResponseEquals('app:Actions/_hidden');
    }

    public function testFrameworkControllerPublicMethodNames()
    {
        $names = [];
        foreach ((new ReflectionClass(Controller::class))->getMethods(ReflectionMethod::IS_PUBLIC) as $method) {
            $names[] = $method->getName();
        }
        sort($names);

        $this->assertSame([
            '__construct', '__get', '__set', 'afterFilter', 'beforeFilter', 'beforeRedirect',
            'beforeRender', 'components', 'createView', 'disableAutoRender', 'dispatchEvent',
            'enableAutoRender', 'eventManager', 'getEventManager', 'getModelType', 'getName',
            'getPlugin', 'getRequest', 'getResponse', 'getTableLocator', 'implementedEvents',
            'initialize', 'invokeAction', 'isAction', 'isAutoRenderEnabled', 'loadComponent',
            'loadModel', 'log', 'modelFactory', 'modelType', 'paginate', 'redirect', 'referer',
            'render', 'requestAction', 'set', 'setAction', 'setEventManager', 'setModelType',
            'setName', 'setPlugin', 'setRequest', 'setResponse', 'setTableLocator',
            'shutdownProcess', 'startupProcess', 'tableLocator', 'viewBuilder', 'viewOptions',
        ], $names);
    }

    public function testFrameworkControllerNonPublicMethodNames()
    {
        $names = [];
        foreach ((new ReflectionClass(Controller::class))->getMethods() as $method) {
            if (!$method->isPublic()) {
                $names[] = $method->getName();
            }
        }
        sort($names);

        $this->assertSame([
            '_loadComponents', '_mergeControllerVars', '_mergeProperty', '_mergePropertyData', '_mergeVars',
            '_setModelClass', '_viewPath',
        ], $names);
    }

    public function testSetTemplateInBeforeRenderReplacesActionTemplate()
    {
        $this->get('/actions/index?swap=1');
        $this->assertResponseEquals('app:Actions/swapped');
    }

    public function testSetTemplatePathInBeforeFilterMovesActionTemplate()
    {
        $this->get('/actions/index?path=1');
        $this->assertResponseEquals('app:Gadgets/index');
    }

    public function testRenderInBeforeFilterRendersInsteadOfTheAction()
    {
        $this->get('/actions/index?early=1');
        $this->assertResponseEquals('app:Actions/early');
    }
}
