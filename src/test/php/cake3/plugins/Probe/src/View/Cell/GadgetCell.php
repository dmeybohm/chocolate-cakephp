<?php

namespace Probe\View\Cell;

use Cake\View\Cell;

/**
 * A cell inside the Probe plugin.
 */
class GadgetCell extends Cell
{
    public function own()
    {
    }

    public function appfallback()
    {
    }

    public function overridden()
    {
    }

    public function elementinplugin()
    {
    }

    public function elementinapp()
    {
    }

    public function elementappfallback()
    {
    }

    public function helper()
    {
    }

    public function helperelement()
    {
    }

    public function sub()
    {
        $this->viewBuilder()->setTemplate('Sub/viewAll');
    }
}
