<?php

App::uses('ProbeAppController', 'Probe.Controller');

/**
 * A controller inside the Probe plugin.
 */
class ThingsController extends ProbeAppController {

	public function index() {
	}

	public function other() {
		$this->render('other');
	}

	public function overridden() {
	}

	public function sharedelement() {
	}

	public function appelement() {
	}

	public function appfallback() {
	}

	public function themedtemplate() {
		$this->theme = 'Skin';
	}

	public function themedoverride() {
		$this->theme = 'Skin';
	}

	public function crossplugin() {
		$this->render('Other.in_other');
	}

	public function crossfallback() {
		$this->render('Other.in_app');
	}

	public function crossnotcaller() {
		$this->render('Other.in_probe');
	}

	public function crossoverride() {
		$this->render('Other.overridden_other');
	}

	public function crossinner() {
		$this->render('Other.inner');
	}

	public function crosselement() {
	}

	public function crosselementfallback() {
	}

	public function crosselementnotcaller() {
	}

	public function fallbackinner() {
	}

	public function overriddenelement() {
	}

	public function nestedrender() {
	}

	public function nestedrenderapp() {
	}

	public function nestedfallback() {
	}

	public function rendersub() {
		$this->render('Sub/viewAll');
	}

	public function rendersubinapp() {
		$this->render('Sub/inApp');
	}

	public function rendersuboverridden() {
		$this->render('Sub/overridden');
	}

	public function rendersubundersubdir() {
		$this->viewClass = 'Json';
		$this->render('Sub/viewAll');
	}

	public function nestedrendersub() {
	}

	public function viewpropertysub() {
		$this->view = 'Sub/viewAll';
	}

	public function viewpropertysubafterpath() {
		$this->viewPath = 'Gadgets';
		$this->view = 'Sub/viewAll';
	}

	public function viewpropertysubafterownpath() {
		$this->viewPath = 'Things';
		$this->view = 'Sub/viewAll';
	}

	public function rendersubafterpathundersubdir() {
		$this->viewClass = 'Json';
		$this->viewPath = 'Gadgets';
		$this->render('Sub/viewAll');
	}

	public function overriderender() {
	}

	public function nestedrendersubafterpath() {
		$this->viewPath = 'Gadgets';
		$this->render('/Things/nestedrendersub');
	}

	public function nestedrendervariable() {
	}
}
