<?php
declare(strict_types=1);

namespace App\Controller;

use Cake\Event\EventInterface;
use Cake\View\ViewBuilder;

/**
 * An application controller that overrides framework methods beside its actions.
 */
class ActionsController extends AppController
{
    public function beforeFilter(EventInterface $event): void
    {
        if ($this->request->getQuery('path')) {
            $this->viewBuilder()->setTemplatePath('Gadgets');
        }
        if ($this->request->getQuery('early')) {
            $event->setResult($this->render('early'));
        }
    }

    public function beforeRender(EventInterface $event): void
    {
        if ($this->request->getQuery('swap')) {
            $this->viewBuilder()->setTemplate('swapped');
        }
    }

    public function viewBuilder(): ViewBuilder
    {
        return parent::viewBuilder();
    }

    public function chooseViewClass(): ?string
    {
        return parent::chooseViewClass();
    }

    public function index(): void
    {
    }

    public function _hidden(): void
    {
    }

    protected function guarded(): void
    {
    }
}
