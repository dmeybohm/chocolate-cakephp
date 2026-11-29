<?php

App::uses('ProbeAppController', 'Probe.Controller');

/**
 * A Probe plugin controller with the same class name as one in the app.
 */
class TwinsController extends ProbeAppController {

	public function index() {
		$this->autoRender = false;
		return 'probe:TwinsController::index';
	}

}
