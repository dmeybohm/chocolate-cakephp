<?php

namespace App\Controller;

use Cake\Event\Event;

/**
 * An application controller that sets its template path in beforeFilter().
 */
class PathInBeforeFilterController extends AppController
{
    public function beforeFilter(Event $event)
    {
        $this->viewBuilder()->setTemplatePath('Shared');
    }

    public function relative()
    {
        $this->render('/Nesting/pathed_rendering');
    }
}
