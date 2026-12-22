<?php

App::uses('AppController', 'Controller');

/**
 * An application controller whose templates and elements name other view files.
 */
class NestingController extends AppController {

	public function renders() {
	}

	public function outside() {
		$this->render('/Shared/outer');
	}

	public function rendercamel() {
	}

	public function rendersub() {
	}

	public function renderroot() {
	}

	public function renderelement() {
	}

	public function prefixedrender() {
		$this->render('Probe.prefixed_rendering');
	}

	public function themedrender() {
		$this->theme = 'Skin';
	}

	public function prefixedrenderfallback() {
	}

	public function barepluginrender() {
	}

	public function prefixedrenderplugin() {
	}

	public function pathedrender() {
		$this->viewPath = 'Shared';
		$this->render('/Nesting/pathed_rendering');
	}

	public function rendermissing() {
	}

	public function themedprefixedrender() {
		$this->theme = 'Skin';
	}

	public function prefixedrendersub() {
	}

	public function prefixedrenderparent() {
	}

	public function pathedrendergadgets() {
		$this->viewPath = 'Gadgets';
		$this->render('/Nesting/pathed_rendering');
	}
}
