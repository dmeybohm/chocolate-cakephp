<?php

App::uses('ControllerTestCase', 'TestSuite');
App::uses('Controller', 'Controller');

/**
 * Which methods of a controller are actions, which the default view of a controller method
 * depends on.
 */
class ControllerActionTest extends ControllerTestCase {

	private function renderedBy($url) {
		return $this->testAction($url, array('method' => 'get', 'return' => 'contents'));
	}

	public function testOverriddenHookIsNotAnAction() {
		$this->setExpectedException('PrivateActionException');
		$this->renderedBy('/actions/beforeRender');
	}

	public function testFrameworkControllerPublicMethodNames() {
		$names = array();
		$class = new ReflectionClass('Controller');
		foreach ($class->getMethods(ReflectionMethod::IS_PUBLIC) as $method) {
			$names[] = $method->getName();
		}
		sort($names);

		$this->assertSame(array(
			'__construct', '__get', '__isset', '__set', 'afterFilter', 'afterScaffoldSave',
			'afterScaffoldSaveError', 'beforeFilter', 'beforeRedirect', 'beforeRender',
			'beforeScaffold', 'constructClasses', 'disableCache', 'dispatchMethod', 'flash',
			'getEventManager', 'header', 'httpCodes', 'implementedEvents', 'invokeAction',
			'loadModel', 'log', 'paginate', 'postConditions', 'redirect', 'referer', 'render',
			'requestAction', 'scaffoldError', 'set', 'setAction', 'setRequest', 'shutdownProcess',
			'startupProcess', 'toString', 'validate', 'validateErrors',
		), $names);
	}

	public function testFrameworkControllerNonPublicMethodNamesStartWithAnUnderscore() {
		$class = new ReflectionClass('Controller');
		$nonPublic = 0;
		foreach ($class->getMethods() as $method) {
			if (!$method->isPublic()) {
				$nonPublic++;
				$this->assertStringStartsWith('_', $method->getName());
			}
		}
		$this->assertGreaterThan(0, $nonPublic);
	}

	public function testViewAssignmentInBeforeRenderReplacesActionView() {
		$this->assertSame('app:Actions/swapped', $this->renderedBy('/actions/index?swap=1'));
	}

	public function testRenderInBeforeFilterRendersInsteadOfTheActionView() {
		$this->assertSame('app:Actions/early', $this->renderedBy('/actions/index?early=1'));
	}

}
