<?php
declare(strict_types=1);

namespace App\Controller;

use Cake\Event\EventInterface;

/**
 * An application controller that sets its template path in beforeFilter() and then calls its parent, which sets it too.
 */
class LateParentHookController extends PathInBeforeFilterController
{
    public function beforeFilter(EventInterface $event): void
    {
        $this->viewBuilder()->setTemplatePath('Gadgets');
        parent::beforeFilter($event);
    }
}
