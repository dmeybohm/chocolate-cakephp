<?php
declare(strict_types=1);

namespace App\Controller;

use Cake\Event\EventInterface;

/**
 * An application controller that overrides beforeFilter() without calling its parent, which sets the template path there.
 */
class SilentHookController extends PathInBeforeFilterController
{
    public function beforeFilter(EventInterface $event): void
    {
    }
}
