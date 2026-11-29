<?php

App::uses('AppController', 'Controller');

/**
 * An application controller with a two-word name.
 */
class RoutedThingsController extends AppController {

	public function index() {
		$this->autoRender = false;
		return 'app:RoutedThingsController::index';
	}

}
