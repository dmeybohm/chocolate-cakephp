<?php
namespace Probe\Controller\Admin;

use App\Controller\AppController;

/**
 * A controller inside the Probe plugin, under the Admin routing prefix.
 */
class ThingsController extends AppController
{
    public function rendersub()
    {
        $this->render('Sub/viewAll');
    }

    public function nestedrendersub()
    {
    }
}
