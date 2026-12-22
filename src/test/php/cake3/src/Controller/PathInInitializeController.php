<?php

namespace App\Controller;

/**
 * An application controller that sets its template path in initialize().
 */
class PathInInitializeController extends AppController
{
    public function initialize()
    {
        parent::initialize();
        $this->viewBuilder()->setTemplatePath('Shared');
    }

    public function relative()
    {
        $this->render('/Nesting/pathed_rendering');
    }
}
