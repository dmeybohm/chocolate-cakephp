<?php
declare(strict_types=1);

namespace Probe\Controller\Admin;

use App\Controller\AppController;

/**
 * A controller inside the Probe plugin, under the Admin routing prefix.
 */
class ThingsController extends AppController
{
    public function rendersub(): void
    {
        $this->render('Sub/viewAll');
    }

    public function nestedrendersub(): void
    {
    }
}
