<?php

CakePlugin::load('Probe');
CakePlugin::load('Other');
CakePlugin::load('Rooted');
CakePlugin::load('Bare');
CakePlugin::load('Pathed', array('path' => ROOT . DS . 'packages' . DS . 'Pathed' . DS));

// For RouteTargetTest: whether the Router has read the prefixes by the time this file runs
Configure::write('RouteTarget.routerLoadedInBootstrap', class_exists('Router', false));
