<?php

namespace App\Controller;

use Cake\Event\Event;

/**
 * An application controller that overrides beforeFilter() without calling its parent, which sets the template path there.
 */
class SilentHookController extends PathInBeforeFilterController
{
    public function beforeFilter(Event $event)
    {
    }
}
