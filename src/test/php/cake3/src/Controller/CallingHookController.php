<?php

namespace App\Controller;

use Cake\Event\Event;

/**
 * An application controller that overrides beforeFilter() and calls its parent, which sets the template path there.
 */
class CallingHookController extends PathInBeforeFilterController
{
    public function beforeFilter(Event $event)
    {
        parent::beforeFilter($event);
    }
}
