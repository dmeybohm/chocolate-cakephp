<?php

App::uses('PathInBeforeFilterController', 'Controller');

/**
 * An application controller that sets its view path in beforeFilter() and then calls its parent, which sets it too.
 */
class LateParentHookController extends PathInBeforeFilterController {

	public function beforeFilter() {
		$this->viewPath = 'Gadgets';
		parent::beforeFilter();
	}
}
