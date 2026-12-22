<?php

App::uses('AppController', 'Controller');

/**
 * An application controller whose actions move their templates with `viewPath`.
 */
class ViewPathsController extends AppController {

	public function beforeFilter() {
		if (isset($this->request->query['path'])) {
			$this->viewPath = 'Gadgets';
		}
	}

	public function index() {
	}

	public function pathonly() {
		$this->viewPath = 'Gadgets';
	}

	public function viewafterpath() {
		$this->viewPath = 'Gadgets';
		$this->view = 'viewAll';
	}

	public function viewbeforepath() {
		$this->view = 'viewAll';
		$this->viewPath = 'Gadgets';
	}

	public function renderafterpath() {
		$this->viewPath = 'Gadgets';
		$this->render('viewAll');
	}

	public function renderbeforepath() {
		$this->render('viewAll');
		$this->viewPath = 'Gadgets';
	}

	public function twice() {
		$this->viewPath = 'Gadgets';
		$this->viewPath = 'Trinkets';
		$this->view = 'viewAll';
	}

	public function replaced() {
		$this->viewPath = 'Gadgets';
		$this->viewPath = 'Nowhere';
		$this->view = 'viewAll';
	}

	public function slash() {
		$this->viewPath = 'Gadgets';
		$this->view = 'Sub/viewAll';
	}

	public function pluginprefixed() {
		$this->viewPath = 'Gadgets';
		$this->render('Probe.viewAll');
	}

	public function pluginprefixedslash() {
		$this->viewPath = 'Gadgets';
		$this->render('Probe.Sub/viewAll');
	}

	public function pathonlyundersubdir() {
		$this->viewClass = 'Json';
		$this->viewPath = 'Gadgets';
	}

	public function rendersubundersubdir() {
		$this->viewClass = 'Json';
		$this->viewPath = 'Gadgets';
		$this->render('Sub/viewAll');
	}

	public function pluginsubundersubdir() {
		$this->viewClass = 'Json';
		$this->viewPath = 'Gadgets';
		$this->render('Probe.Sub/viewAll');
	}

}
