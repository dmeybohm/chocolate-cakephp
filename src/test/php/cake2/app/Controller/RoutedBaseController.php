<?php

App::uses('AppController', 'Controller');

/**
 * The app's own base class for the controllers route targets name.
 */
class RoutedBaseController extends AppController {

	public $helpers = array('Html', 'Form');

	public function inherited() {
		return $this->_report(__FUNCTION__);
	}

	protected function _report($method) {
		$this->autoRender = false;
		return 'app:' . get_class($this) . '::' . $method;
	}

	protected function _params() {
		$this->autoRender = false;
		$params = $this->request->params;
		return json_encode(array(
			'plugin' => $params['plugin'],
			'controller' => $params['controller'],
			'action' => $params['action'],
			'prefix' => isset($params['prefix']) ? $params['prefix'] : null,
			'admin' => array_key_exists('admin', $params) ? $params['admin'] : 'unset',
		));
	}

	protected function _url() {
		$this->autoRender = false;
		return Router::url(Configure::read('RouteTarget.url'));
	}

	public function renderedbybase() {
		$this->render('from_base');
	}
}
