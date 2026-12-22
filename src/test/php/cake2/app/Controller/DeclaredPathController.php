<?php

App::uses('AppController', 'Controller');

/**
 * An application controller declaring a `viewPath` property.
 */
class DeclaredPathController extends AppController {

	public $viewPath = 'Gadgets';

	public function index() {
	}

}
