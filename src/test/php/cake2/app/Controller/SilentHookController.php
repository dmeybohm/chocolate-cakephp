<?php

App::uses('PathInBeforeFilterController', 'Controller');

/**
 * An application controller that overrides beforeFilter() without calling its parent, which sets the view path there.
 */
class SilentHookController extends PathInBeforeFilterController {

	public function beforeFilter() {
	}
}
