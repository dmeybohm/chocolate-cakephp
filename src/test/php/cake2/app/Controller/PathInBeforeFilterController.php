<?php

App::uses('AppController', 'Controller');

/**
 * An application controller that sets its view path in beforeFilter().
 */
class PathInBeforeFilterController extends AppController {

	public function beforeFilter() {
		$this->viewPath = 'Shared';
	}

	public function relative() {
		$this->render('/Nesting/pathed_rendering');
	}
}
