<?php

App::uses('AppController', 'Controller');

/**
 * An application controller whose templates, elements and layouts name other view files.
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

	public function extends() {
	}

	public function extendsoutside() {
		$this->render('/Shared/extending');
	}

	public function extendscamel() {
	}

	public function extendssub() {
	}

	public function extendsroot() {
	}

	public function extendsplugin() {
	}

	public function extendelement() {
	}

	public function extendelementcamel() {
	}

	public function extendlayout() {
		$this->autoLayout = true;
		$this->layout = 'extending';
	}

	public function extendlayoutcamel() {
		$this->autoLayout = true;
		$this->layout = 'extending_camel';
		$this->render('extendlayout');
	}

	public function extendelementroot() {
	}

	public function extendlayoutroot() {
		$this->autoLayout = true;
		$this->layout = 'extending_root';
		$this->render('extendlayout');
	}

	public function prefixedrender() {
		$this->render('Probe.prefixed_rendering');
	}

	public function prefixedextend() {
		$this->render('Probe.prefixed_extending');
	}

	public function themedrender() {
		$this->theme = 'Skin';
	}

	public function themedextend() {
		$this->theme = 'Skin';
	}

	public function prefixedrenderfallback() {
	}

	public function prefixedrenderplugin() {
	}

	public function prefixedextendfallback() {
	}

	public function pathedrender() {
		$this->viewPath = 'Shared';
		$this->render('/Nesting/pathed_rendering');
	}

	public function pathedextend() {
		$this->viewPath = 'Shared';
		$this->render('/Nesting/pathed_extending');
	}
}
