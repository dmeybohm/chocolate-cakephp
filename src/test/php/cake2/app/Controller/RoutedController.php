<?php

App::uses('RoutedBaseController', 'Controller');

/**
 * An application controller whose actions report the method a route target dispatched to, the
 * request params, and the URL the array in `RouteTarget.url` builds in the current request.
 */
class RoutedController extends RoutedBaseController {

	public $uses = false;

	public function index() {
		return $this->_report(__FUNCTION__);
	}

	public function viewAll() {
		return $this->_report(__FUNCTION__);
	}

	public function view_all() {
		return $this->_report(__FUNCTION__);
	}

	public function view() {
		return $this->_report(__FUNCTION__);
	}

	public function admin_index() {
		return $this->_report(__FUNCTION__);
	}

	public function manager_index() {
		return $this->_report(__FUNCTION__);
	}

	public function _hidden() {
		return $this->_report(__FUNCTION__);
	}

	protected function guarded() {
		return $this->_report(__FUNCTION__);
	}

	public function params() {
		return $this->_params();
	}

	public function admin_params() {
		return $this->_params();
	}

	public function url() {
		return $this->_url();
	}

	public function admin_url() {
		return $this->_url();
	}

	public function admin_build() {
		return $this->_url();
	}

	public function links() {
	}

	public function admin_links() {
		$this->render('links');
	}

	public function redirecting() {
		$this->autoRender = false;
		$this->redirect(Configure::read('RouteTarget.url'), null, false);
	}

}
