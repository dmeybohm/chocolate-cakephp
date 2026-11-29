<?php

App::uses('AppController', 'Controller');

/**
 * An application controller with the same class name as one in the Probe plugin.
 */
class TwinsController extends AppController {

	public function index() {
		$this->autoRender = false;
		return 'app:TwinsController::index';
	}

}
