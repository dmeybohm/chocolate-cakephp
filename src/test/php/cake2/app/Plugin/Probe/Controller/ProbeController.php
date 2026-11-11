<?php

App::uses('ProbeAppController', 'Probe.Controller');

/**
 * The Probe plugin's controller of the plugin's own name.
 */
class ProbeController extends ProbeAppController {

	public function index() {
		$this->autoRender = false;
		return 'probe:ProbeController::index';
	}

}
