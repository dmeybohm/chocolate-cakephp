<?php

App::uses('AppModel', 'Model');

/**
 * A Probe plugin model without a table, which nothing loads by its plugin name.
 */
class Loner extends AppModel {

	public $useTable = false;

}
