<?php
declare(strict_types=1);

namespace Probe\Controller;

use App\Controller\AppController;

/**
 * A controller inside the Probe plugin that has no templates of its own, and renders the application's.
 */
class JointController extends AppController
{
    public function rendersub(): void
    {
    }
}
