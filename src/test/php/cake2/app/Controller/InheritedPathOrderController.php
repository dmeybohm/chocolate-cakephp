<?php

App::uses('PathInBeforeFilterController', 'Controller');

/**
 * An application controller that declares the viewPath property, under a parent that sets it in
 * beforeFilter().
 */
class InheritedPathOrderController extends PathInBeforeFilterController {

	public $viewPath = 'Nesting';
}
