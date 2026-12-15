<?php

App::uses('CakeRequest', 'Network');
App::uses('CakeResponse', 'Network');
App::uses('ClassRegistry', 'Utility');
App::uses('Controller', 'Controller');
App::uses('View', 'View');

/**
 * How the name in a string that configures a component, a helper, a model or an association
 * is read, which completion of those strings depends on.
 */
class ConfiguredNameTest extends CakeTestCase {

	public function setUp() {
		parent::setUp();
		ClassRegistry::flush();
	}

	private function controller(array $properties = array()) {
		$controller = new Controller(new CakeRequest(null, false), new CakeResponse());
		foreach ($properties as $name => $value) {
			$controller->{$name} = $value;
		}
		$controller->constructClasses();
		return $controller;
	}

	private function view(array $helpers) {
		$view = new View($this->controller(array('uses' => false, 'helpers' => $helpers)));
		$view->loadHelpers();
		return $view;
	}

	public function testPluginNotationInPropertyArrays() {
		$controller = $this->controller(array(
			'uses' => array('Probe.Trinket'),
			'components' => array('Probe.Gizmo'),
		));
		$this->assertSame('Trinket', get_class($controller->Trinket));
		$this->assertSame('GizmoComponent', get_class($controller->Gizmo));
		$this->assertSame('GizmoHelper', get_class($this->view(array('Probe.Gizmo'))->Gizmo));
	}

	public function testBareNamesLoadAppClasses() {
		$controller = $this->controller(array('uses' => array('Gadget'), 'components' => array('Badge')));
		$this->assertSame('Gadget', get_class($controller->Gadget));
		$this->assertSame('BadgeComponent', get_class($controller->Badge));
		$this->assertSame('BadgeHelper', get_class($this->view(array('Badge'))->Badge));
	}

	public function testBareNamesLoadCoreClasses() {
		$controller = $this->controller(array('uses' => false, 'components' => array('Session')));
		$this->assertSame('SessionComponent', get_class($controller->Session));
		$this->assertSame('HtmlHelper', get_class($this->view(array('Html'))->Html));
	}

	public function testBareComponentNameDoesNotReachPlugin() {
		$this->setExpectedException('MissingComponentException');
		$this->controller(array('uses' => false, 'components' => array('Loner')));
	}

	public function testBareHelperNameDoesNotReachPlugin() {
		$this->setExpectedException('MissingHelperException');
		$this->view(array('Loner'));
	}

	public function testBareModelNameDoesNotReachPluginModel() {
		$controller = $this->controller(array('uses' => array('Loner')));
		$this->assertSame('AppModel', get_class($controller->Loner));
	}

	public function testBareNamesReachPluginClassesAlreadyLoaded() {
		$this->controller(array('uses' => array('Probe.Trinket'), 'components' => array('Probe.Gizmo')));
		$this->view(array('Probe.Gizmo'));
		ClassRegistry::flush();

		$controller = $this->controller(array('uses' => array('Trinket'), 'components' => array('Gizmo')));
		$this->assertSame('Trinket', get_class($controller->Trinket));
		$this->assertSame('GizmoComponent', get_class($controller->Gizmo));
		$this->assertSame('GizmoHelper', get_class($this->view(array('Gizmo'))->Gizmo));
	}

	public function testClassNameOptionAcceptsPluginNotation() {
		$controller = $this->controller(array(
			'uses' => false,
			'components' => array('Mark' => array('className' => 'Probe.Gizmo')),
		));
		$this->assertSame('GizmoComponent', get_class($controller->Mark));
		$view = $this->view(array('Mark' => array('className' => 'Probe.Gizmo')));
		$this->assertSame('GizmoHelper', get_class($view->Mark));
	}

	public function testLoadModelAcceptsPluginNotation() {
		$controller = $this->controller(array('uses' => false));
		$controller->loadModel('Probe.Trinket');
		$this->assertSame('Trinket', get_class($controller->Trinket));
	}

	public function testPluginAssociationTargetsPluginModel() {
		$holder = ClassRegistry::init('Holder');
		$this->assertSame('Trinket', get_class($holder->Trinket));
		$this->assertSame('Trinket', $holder->Trinket->alias);
	}

	public function testAssociationClassNameAcceptsPluginNotation() {
		$holder = ClassRegistry::init('Holder');
		$this->assertSame('Trinket', get_class($holder->Owner));
		$this->assertSame('Owner', $holder->Owner->alias);
	}

	public function testBindModelReadsNamesAndClassNames() {
		$gadget = ClassRegistry::init('Gadget');
		$gadget->bindModel(array(
			'belongsTo' => array('Probe.Trinket'),
			'hasMany' => array('Owner' => array('className' => 'Probe.Trinket')),
		));
		$this->assertSame('Trinket', get_class($gadget->Trinket));
		$this->assertSame('Trinket', get_class($gadget->Owner));
		$this->assertSame('Owner', $gadget->Owner->alias);
	}

	public function testBareAssociationDoesNotReachPluginModel() {
		$gadget = ClassRegistry::init('Gadget');
		$gadget->bindModel(array('belongsTo' => array('Loner')));
		$this->assertSame('AppModel', get_class($gadget->Loner));
	}

}
