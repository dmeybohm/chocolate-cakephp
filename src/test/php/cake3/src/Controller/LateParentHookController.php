<?php

namespace App\Controller;

use Cake\Event\Event;

/**
 * An application controller that sets its template path in beforeFilter() and then calls its parent, which sets it too.
 */
class LateParentHookController extends PathInBeforeFilterController
{
    public function beforeFilter(Event $event)
    {
        $this->viewBuilder()->setTemplatePath('Gadgets');
        parent::beforeFilter($event);
    }
}
