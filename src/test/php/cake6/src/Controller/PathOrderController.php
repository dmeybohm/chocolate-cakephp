<?php
declare(strict_types=1);

namespace App\Controller;

use Cake\Event\EventInterface;

/**
 * An application controller that sets its template path in initialize(), in beforeFilter() and in an action.
 */
class PathOrderController extends AppController
{
    public function initialize(): void
    {
        parent::initialize();
        $this->viewBuilder()->setTemplatePath('Nesting');
    }

    public function beforeFilter(EventInterface $event): void
    {
        $this->viewBuilder()->setTemplatePath('Shared');
    }

    public function relative(): void
    {
        $this->render('/Nesting/pathed_rendering');
    }

    public function inaction(): void
    {
        $this->viewBuilder()->setTemplatePath('Gadgets');
        $this->render('/Nesting/pathed_rendering');
    }
}
