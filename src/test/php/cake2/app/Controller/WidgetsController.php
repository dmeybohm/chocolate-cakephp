<?php

App::uses('AppController', 'Controller');

/**
 * An application controller, outside any plugin.
 */
class WidgetsController extends AppController {

	public function templatelayout() {
		$this->autoLayout = true;
	}

	public function unprefixed() {
		$this->render('only_in_plugin');
	}

	public function prefixed() {
		$this->render('Probe.only_in_plugin');
	}

	public function wrongcaseelement() {
	}

	public function pluginelement() {
	}

	public function prefixedelement() {
	}

	public function admin_index() {
	}

	public function prefixedfallback() {
		$this->render('Probe.app_only');
	}

	public function prefixedoverride() {
		$this->render('Probe.overridden_widget');
	}

	public function prefixedappelement() {
	}

	public function barepluginelement() {
	}

	public function prefixedinner() {
		$this->render('Probe.inner');
	}

	public function viewAll() {
	}
	public function rendercamel() {
		$this->render('viewAll');
	}

	public function rendersub() {
		$this->render('Sub/viewAll');
	}

	public function camelelement() {
	}

	public function viewproperty() {
		$this->view = 'viewAll';
	}

	public function prefixedoverrideelement() {
	}

	public function themedelement() {
		$this->theme = 'Skin';
	}

	public function themedappelement() {
		$this->theme = 'Skin';
	}
}
