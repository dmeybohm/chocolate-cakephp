<?php

App::uses('ThemedBaseController', 'Controller');

/**
 * A controller whose parent sets the theme.
 */
class InheritingController extends ThemedBaseController {

	public function index() {
		$this->render('only_in_theme');
	}

}
