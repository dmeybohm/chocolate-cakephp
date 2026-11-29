<?php

App::uses('RoutedBaseController', 'Controller');

/**
 * An application controller that names a model of another name in `$uses`.
 */
class FormsController extends RoutedBaseController {

	public $uses = array('Gadget');

	public function links() {
		$this->render('/Routed/links');
	}

}
