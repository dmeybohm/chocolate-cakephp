<?php
declare(strict_types=1);

namespace App\Controller\Admin;

use App\Controller\AppController;

/**
 * An application controller under the Admin routing prefix that renders a template of the
 * unprefixed Nesting controller.
 */
class NestingController extends AppController
{
    public function outside(): void
    {
        $this->render('/Nesting/prefixedrendersub');
    }
}
