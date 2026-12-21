<?php
declare(strict_types=1);

namespace App\View\Cell;

use Cake\View\Cell;

/**
 * An application cell, outside any plugin.
 */
class LampCell extends Cell
{
    public function chooses(): void
    {
        $this->viewBuilder()->setTemplate('chosen');
    }

    public function moved(): void
    {
        $this->viewBuilder()->setTemplatePath('Gadgets')->setTemplate('moved_cell');
    }

    public function pathOnly(): void
    {
        $this->viewBuilder()->setTemplatePath('Gadgets');
    }

    public function pathAfter(): void
    {
        $this->viewBuilder()->setTemplate('moved_cell');
        $this->viewBuilder()->setTemplatePath('Gadgets');
    }

    public function pathConditional(): void
    {
        $this->viewBuilder()->setTemplatePath('Gadgets');
        if ($this->request->getQuery('pick')) {
            $this->viewBuilder()->setTemplate('moved_cell');
        }
    }

    public function themed(): void
    {
    }

    public function redirect(): void
    {
    }

    public function display(): void
    {
    }

    public function showAll(): void
    {
    }

    public function own(): void
    {
    }

    public function pluginonly(): void
    {
    }

    public function elementinapp(): void
    {
    }

    public function helper(): void
    {
    }

    public function helperelement(): void
    {
    }

    public function ownhelper(): void
    {
        $this->viewBuilder()->addHelper('OwnAliased', ['className' => 'Marker']);
    }

    public function named($id): void
    {
        $this->set('id', $id);
    }

    public function variadic(...$args): void
    {
        $this->set('args', $args);
    }

    public function summary(): string
    {
        return $this->render('explicit');
    }

    public function viewproperty(): void
    {
        $this->view = 'chosen';
    }

    public function buildermissing(): void
    {
        $this->viewBuilder()->setTemplate('nowhere');
    }

    public function prefixed(): void
    {
        $this->viewBuilder()->setTemplate('Probe.viewAll');
    }

    public function prefixedsub(): void
    {
        $this->viewBuilder()->setTemplate('Probe.Sub/viewAll');
    }
}
