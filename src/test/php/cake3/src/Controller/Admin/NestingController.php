<?php

namespace App\Controller\Admin;

use App\Controller\AppController;

/**
 * An application controller under the Admin routing prefix that renders a template of the
 * unprefixed Nesting controller.
 */
class NestingController extends AppController
{
    public function outside()
    {
        $this->render('/Nesting/prefixedrendersub');
    }
}
