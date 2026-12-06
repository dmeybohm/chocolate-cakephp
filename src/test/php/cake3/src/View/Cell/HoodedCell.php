<?php
namespace App\View\Cell;

use Cake\View\Cell;

/**
 * A cell whose methods are not public instance methods.
 */
class HoodedCell extends Cell
{
    protected function shaded()
    {
    }

    private function sealed()
    {
    }

    public static function fixed()
    {
    }
}
