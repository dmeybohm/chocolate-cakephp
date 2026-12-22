<?php

namespace App\Controller;

/**
 * An application controller that declares the viewPath property.
 */
class DeclaredViewPathController extends AppController
{
    public $viewPath = 'Shared';

    public function relative()
    {
        $this->render('/Nesting/pathed_rendering');
    }
}
