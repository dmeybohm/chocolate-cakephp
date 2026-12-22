<?php

namespace App\Controller;

use Cake\Event\Event;

/**
 * An application controller that sets its template path in initialize(), in beforeFilter() and in an action.
 */
class PathOrderController extends AppController
{
    public function initialize()
    {
        parent::initialize();
        $this->viewBuilder()->setTemplatePath('Nesting');
    }

    public function beforeFilter(Event $event)
    {
        $this->viewBuilder()->setTemplatePath('Shared');
    }

    public function relative()
    {
        $this->render('/Nesting/pathed_rendering');
    }

    public function inaction()
    {
        $this->viewBuilder()->setTemplatePath('Gadgets');
        $this->render('/Nesting/pathed_rendering');
    }
}
