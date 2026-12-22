<?php
declare(strict_types=1);

namespace App\Controller;

use Cake\Event\EventInterface;

/**
 * An application controller that sets its template path in beforeFilter().
 */
class PathInBeforeFilterController extends AppController
{
    public function beforeFilter(EventInterface $event): void
    {
        $this->viewBuilder()->setTemplatePath('Shared');
    }

    public function relative(): void
    {
        $this->render('/Nesting/pathed_rendering');
    }
}
