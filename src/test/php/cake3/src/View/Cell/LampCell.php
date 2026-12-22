<?php

namespace App\View\Cell;

use Cake\View\Cell;

/**
 * An application cell, outside any plugin.
 */
class LampCell extends Cell
{
    public function chooses()
    {
        $this->viewBuilder()->setTemplate('chosen');
    }

    public function moved()
    {
        $this->viewBuilder()->setTemplatePath('Gadgets')->setTemplate('moved_cell');
    }

    public function pathOnly()
    {
        $this->viewBuilder()->setTemplatePath('Gadgets');
    }

    public function pathAfter()
    {
        $this->viewBuilder()->setTemplate('moved_cell');
        $this->viewBuilder()->setTemplatePath('Gadgets');
    }

    public function pathConditional()
    {
        $this->viewBuilder()->setTemplatePath('Gadgets');
        if ($this->request->getQuery('pick')) {
            $this->viewBuilder()->setTemplate('moved_cell');
        }
    }

    public function themed()
    {
    }

    public function redirect()
    {
    }

    public function display()
    {
    }

    public function showAll()
    {
    }

    public function own()
    {
    }

    public function pluginonly()
    {
    }

    public function elementinapp()
    {
    }

    public function helper()
    {
    }

    public function helperelement()
    {
    }

    public function ownhelper()
    {
        $this->viewBuilder()->setHelpers(['OwnAliased' => ['className' => 'Marker']]);
    }

    public function named($id)
    {
        $this->set('id', $id);
    }

    public function variadic(...$args)
    {
        $this->set('args', $args);
    }

    public function summary()
    {
        return $this->render('explicit');
    }

    public function viewproperty()
    {
        $this->view = 'chosen';
    }

    public function viewpath()
    {
        $this->viewPath = 'Gadgets';
    }

    public function buildermissing()
    {
        $this->viewBuilder()->setTemplate('nowhere');
    }

    public function prefixed()
    {
        $this->viewBuilder()->setTemplate('Probe.viewAll');
    }

    public function prefixedsub()
    {
        $this->viewBuilder()->setTemplate('Probe.Sub/viewAll');
    }
}
