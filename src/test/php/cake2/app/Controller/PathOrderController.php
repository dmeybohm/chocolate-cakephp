<?php

App::uses('AppController', 'Controller');

/**
 * An application controller that declares the viewPath property, and sets it in beforeFilter() and
 * in an action.
 */
class PathOrderController extends AppController {

	public $viewPath = 'Nesting';

	public function beforeFilter() {
		$this->viewPath = 'Shared';
	}

	public function relative() {
		$this->render('/Nesting/pathed_rendering');
	}

	public function inaction() {
		$this->viewPath = 'Gadgets';
		$this->render('/Nesting/pathed_rendering');
	}
}
