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

	public function themedtemplate() {
		$this->theme = 'Skin';
	}

	public function themedapptemplate() {
		$this->theme = 'Skin';
	}

	public function missingtheme() {
		$this->theme = 'Nowhere';
	}

	public function unloadedprefix() {
		$this->render('Unloaded.viewAll');
	}

	public function othercaseprefix() {
		$this->render('probe.only_in_plugin');
	}

	public function lowerprefix() {
		$this->render('lower.only_in_lower');
	}

	public function pluginsub() {
		$this->render('Probe.Sub/viewAll');
	}

	public function unloadedprefixelement() {
	}

	public function ignoremissingelement() {
	}

	public function viewpropertymissing() {
		$this->view = 'nowhere';
	}

	public function frameworkelement() {
	}

	public function admin_prefixelement() {
	}

	public function pluginoptionelement() {
	}

	public function subdirtemplate() {
		$this->viewClass = 'Json';
		$this->render('sub_dir_target');
	}

	public function subdirproperty() {
		$this->viewClass = 'Json';
		$this->view = 'sub_dir_target';
	}

	public function subdirrender() {
		$this->viewClass = 'Json';
	}

	public function subdirelement() {
		$this->viewClass = 'Json';
	}

	public function subdirappelement() {
		$this->viewClass = 'Json';
	}

	public function pluginsubinapp() {
		$this->render('Probe.Sub/inApp');
	}

	public function pluginabsolute() {
		$this->viewPath = 'Gadgets';
		$this->render('Probe./Sub/viewAll');
	}

	public function pluginsubdir() {
		$this->viewClass = 'Json';
		$this->render('Probe.sub_dir_target');
	}

	public function pluginsubundersubdir() {
		$this->viewClass = 'Json';
		$this->render('Probe.Sub/viewAll');
	}

	public function pluginabsoluteundersubdir() {
		$this->viewClass = 'Json';
		$this->render('Probe./Sub/viewAll');
	}

	public function themedprefixed() {
		$this->theme = 'Skin';
		$this->render('Probe.themed_target');
	}

	public function themedprefixedoverride() {
		$this->theme = 'Skin';
		$this->render('Probe.themed_override');
	}

	public function admin_pluginsub() {
		$this->render('Probe.Sub/viewAll');
	}

	public function viewpropertyplugin() {
		$this->view = 'Probe.only_in_plugin';
	}

	public function viewpropertypluginsub() {
		$this->view = 'Probe.Sub/viewAll';
	}

	public function themedprefixedelement() {
		$this->theme = 'Skin';
	}

	public function themedoverrideelement() {
		$this->theme = 'Skin';
	}

	public function rendersubundersubdir() {
		$this->viewClass = 'Json';
		$this->render('Sub/viewAll');
	}

	public function absoluteundersubdir() {
		$this->viewClass = 'Json';
		$this->render('/Shared/other');
	}

	public function subdirrendersub() {
		$this->viewClass = 'Json';
	}

	public function subdirnestedrender() {
		$this->viewClass = 'Json';
		$this->render('Sub/nestedrender');
	}

	public function renderparent() {
		$this->render('../Gadgets/view_all');
	}

	public function viewpropertyparent() {
		$this->view = '../Gadgets/view_all';
	}

	public function renderparentafternestedpath() {
		$this->viewPath = 'Gadgets/Sub';
		$this->render('../view_all');
	}

	public function renderdotafternestedpath() {
		$this->viewPath = 'Gadgets/Sub';
		$this->render('../Gadgets/view_all');
	}

	public function renderoutsidetemplates() {
		$this->render('../../outside/escaped');
	}

	public function rendercurrentdirectory() {
		$this->render('./view_all');
	}

	public function renderdoubleslash() {
		$this->render('Sub//viewAll');
	}

	public function parentelement() {
	}

	public function outsideelement() {
	}

	public function subdirprefixedrenderparent() {
		$this->viewClass = 'Json';
	}
}
