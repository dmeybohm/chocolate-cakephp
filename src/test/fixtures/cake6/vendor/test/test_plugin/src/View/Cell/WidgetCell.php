<?php

namespace TestPlugin\View\Cell;

use Cake\View\Cell;

class WidgetCell extends Cell
{
    public function display(): void
    {
        $this->set('title', 'Widget');
    }

    public function featured(string $title, int $count = 3, bool $framed = false): void
    {
        $this->set(compact('title', 'count', 'framed'));
    }
}
