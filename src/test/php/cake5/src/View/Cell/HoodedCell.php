<?php
declare(strict_types=1);

namespace App\View\Cell;

use Cake\View\Cell;

/**
 * A cell whose methods are not public instance methods.
 */
class HoodedCell extends Cell
{
    protected function shaded(): void
    {
    }

    private function sealed(): void
    {
    }

    public static function fixed(): void
    {
    }
}
