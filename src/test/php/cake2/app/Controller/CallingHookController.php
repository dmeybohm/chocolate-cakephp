<?php

App::uses('PathInBeforeFilterController', 'Controller');

/**
 * An application controller that overrides beforeFilter() and calls its parent, which sets the view path there.
 */
class CallingHookController extends PathInBeforeFilterController {

	public function beforeFilter() {
		parent::beforeFilter();
	}
}
