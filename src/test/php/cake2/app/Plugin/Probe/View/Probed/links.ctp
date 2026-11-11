<?php
$url = Configure::read('RouteTarget.url');
echo json_encode(array(
	'url' => $this->Html->url($url),
	'link' => $this->Html->link('t', $url),
	'postLink' => $this->Form->postLink('t', $url),
	'postButton' => $this->Form->postButton('t', $url),
	'create' => $this->Form->create(false, array('url' => $url)),
	'createModel' => $this->Form->create('Gadget', array('url' => $url)),
));
