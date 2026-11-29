<?php

// For RouteTargetTest: the prefixes the Router has read by the time this file runs
Configure::write('RouteTarget.prefixesInRoutes', Router::prefixes());

// Route targets for RouteTargetTest, ahead of the default routes:
Router::connect('/rt/lower', array('controller' => 'routed', 'action' => 'view'));
Router::connect('/rt/camel', array('controller' => 'Routed', 'action' => 'view'));
Router::connect('/rt/two-lower', array('controller' => 'routed_things', 'action' => 'index'));
Router::connect('/rt/two-camel', array('controller' => 'RoutedThings', 'action' => 'index'));
Router::connect('/rt/plugin-lower', array('plugin' => 'probe', 'controller' => 'probed', 'action' => 'index'));
Router::connect('/rt/plugin-camel', array('plugin' => 'Probe', 'controller' => 'probed', 'action' => 'index'));
Router::connect('/rt/plugin-null', array('plugin' => null, 'controller' => 'routed', 'action' => 'view'));
Router::connect('/rt/plugin-false', array('plugin' => false, 'controller' => 'routed', 'action' => 'view'));
Router::connect('/rt/plugin-only', array('plugin' => 'probe'));
Router::connect('/rt/plugin-app-controller', array('plugin' => 'probe', 'controller' => 'routed', 'action' => 'index'));
Router::connect('/rt/app-plugin-controller', array('controller' => 'probed', 'action' => 'index'));
Router::connect('/rt/twin-app', array('controller' => 'twins', 'action' => 'index'));
Router::connect('/rt/twin-plugin', array('plugin' => 'probe', 'controller' => 'twins', 'action' => 'index'));
Router::connect('/rt/action', array('controller' => 'routed', 'action' => 'viewAll'));
Router::connect('/rt/action-case', array('controller' => 'routed', 'action' => 'VIEWALL'));
Router::connect('/rt/action-underscored', array('controller' => 'routed', 'action' => 'view_all'));
Router::connect('/rt/action-inherited', array('controller' => 'routed', 'action' => 'inherited'));
Router::connect('/rt/action-controller-method', array('controller' => 'routed', 'action' => 'redirect'));
Router::connect('/rt/action-object-method', array('controller' => 'routed', 'action' => 'requestAction'));
Router::connect('/rt/action-protected', array('controller' => 'routed', 'action' => 'guarded'));
Router::connect('/rt/action-hidden', array('controller' => 'routed', 'action' => '_hidden'));
Router::connect('/rt/action-prefixed-method', array('controller' => 'routed', 'action' => 'admin_index'));
Router::connect('/rt/admin-flag', array('controller' => 'routed', 'action' => 'index', 'admin' => true));
Router::connect('/rt/admin-prefix', array('controller' => 'routed', 'action' => 'index', 'prefix' => 'admin'));
Router::connect('/rt/admin-missing', array('controller' => 'routed', 'action' => 'view', 'admin' => true));
Router::connect('/rt/admin-flag-params', array('controller' => 'routed', 'action' => 'params', 'admin' => true));
Router::connect('/rt/admin-prefix-params', array('controller' => 'routed', 'action' => 'params', 'prefix' => 'admin'));
Router::connect('/rt/admin-prefix-build', array('controller' => 'routed', 'action' => 'build', 'prefix' => 'admin'));

require CAKE . 'Config' . DS . 'routes.php';
