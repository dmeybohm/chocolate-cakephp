<?php

App::uses('AppModel', 'Model');

/**
 * A model without a table, whose associations name a Probe plugin model.
 */
class Holder extends AppModel {

	public $useTable = false;

	public $belongsTo = array('Probe.Trinket');

	public $hasOne = array('Owner' => array('className' => 'Probe.Trinket'));

}
