<?php

namespace App\Controller\Admin;

use App\Controller\AppController;

/**
 * An application controller under the Admin routing prefix.
 */
class WidgetsController extends AppController
{
    public function index()
    {
    }

    public function prefixelement()
    {
    }

    public function prefixshadow()
    {
    }

    public function pluginsub()
    {
        $this->render('Probe.Sub/viewAll');
    }

    public function plugincamel()
    {
        $this->render('Probe.viewAll');
    }
}
