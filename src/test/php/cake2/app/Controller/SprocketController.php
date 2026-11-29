<?php

App::uses('Controller', 'Controller');

/**
 * A controller with a singular name and the framework's default `$uses`.
 */
class SprocketController extends Controller {

	public $autoLayout = false;

	public $helpers = array('Html', 'Form');

	public function links() {
		$this->render('/Routed/links');
	}

}
