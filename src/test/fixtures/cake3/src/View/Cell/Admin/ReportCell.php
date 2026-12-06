<?php

namespace App\View\Cell\Admin;

use Cake\View\Cell;

class ReportCell extends Cell
{
    public function display()
    {
        $this->set('total', 10);
    }

    public function monthly($month)
    {
        $this->set('month', $month);
    }
}
