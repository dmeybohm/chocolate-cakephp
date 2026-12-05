<?php

App::uses('AppController', 'Controller');

/**
 * An application controller that overrides framework methods beside its actions.
 */
class ActionsController extends AppController {

	public function beforeFilter() {
		if (!empty($this->request->query['early'])) {
			$this->render('early');
		}
	}

	public function beforeRender() {
		if (!empty($this->request->query['swap'])) {
			$this->view = 'swapped';
		}
	}

	public function index() {
	}

}
