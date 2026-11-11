<?php

App::uses('ProbeAppController', 'Probe.Controller');

/**
 * A Probe plugin controller whose actions report what a route target dispatched to and the
 * URL the array in `RouteTarget.url` builds in the current request.
 */
class ProbedController extends ProbeAppController {

	public $helpers = array('Html', 'Form');

	public $uses = false;

	public function index() {
		$this->autoRender = false;
		return 'probe:ProbedController::index';
	}

	public function url() {
		$this->autoRender = false;
		return Router::url(Configure::read('RouteTarget.url'));
	}

	public function links() {
	}

}
