<?php
declare(strict_types=1);

namespace App\Controller\Admin;

use App\Controller\AppController;

/**
 * An application controller under the Admin routing prefix.
 */
class WidgetsController extends AppController
{
    public function index(): void
    {
    }

    public function prefixelement(): void
    {
    }

    public function prefixshadow(): void
    {
    }

    public function pluginsub(): void
    {
        $this->render('Probe.Sub/viewAll');
    }

    public function plugincamel(): void
    {
        $this->render('Probe.viewAll');
    }
}
