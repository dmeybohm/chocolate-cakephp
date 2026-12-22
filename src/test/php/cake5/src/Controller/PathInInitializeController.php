<?php
declare(strict_types=1);

namespace App\Controller;

/**
 * An application controller that sets its template path in initialize().
 */
class PathInInitializeController extends AppController
{
    public function initialize(): void
    {
        parent::initialize();
        $this->viewBuilder()->setTemplatePath('Shared');
    }

    public function relative(): void
    {
        $this->render('/Nesting/pathed_rendering');
    }
}
