<?php
declare(strict_types=1);

namespace Probe\Controller;

use App\Controller\AppController;

/**
 * A controller inside the Probe plugin.
 */
class ThingsController extends AppController
{
    public function index(): void
    {
    }

    public function other(): void
    {
        $this->render('other');
    }

    public function overridden(): void
    {
    }

    public function sharedelement(): void
    {
    }

    public function appelement(): void
    {
    }

    public function appfallback(): void
    {
    }

    public function themedtemplate(): void
    {
        $this->viewBuilder()->setTheme('Other');
    }

    public function themedoverride(): void
    {
        $this->viewBuilder()->setTheme('Other');
    }

    public function showcell(): void
    {
        $this->set('name', $this->getRequest()->getQuery('name'));
    }

    public function crossplugin(): void
    {
        $this->render('Other.in_other');
    }

    public function crossfallback(): void
    {
        $this->render('Other.in_app');
    }

    public function crossnotcaller(): void
    {
        $this->render('Other.in_probe');
    }

    public function crossoverride(): void
    {
        $this->render('Other.overridden_other');
    }

    public function crossinner(): void
    {
        $this->render('Other.inner');
    }

    public function crosselement(): void
    {
    }

    public function crosselementfallback(): void
    {
    }

    public function crosselementnotcaller(): void
    {
    }

    public function fallbackinner(): void
    {
    }

    public function loadTable($alias)
    {
        return $this->fetchTable($alias);
    }

    public function helpercell(): void
    {
        $this->viewBuilder()->addHelper('Aliased', ['className' => 'Marker']);
        $this->set('name', $this->getRequest()->getQuery('name'));
    }

    public function overriddenelement(): void
    {
    }

    public function nestedrender(): void
    {
    }

    public function nestedrenderapp(): void
    {
    }

    public function nestedfallback(): void
    {
    }

    public function pluginfalseelement(): void
    {
    }

    public function rendersub(): void
    {
        $this->render('Sub/viewAll');
    }

    public function rendersubinapp(): void
    {
        $this->render('Sub/inApp');
    }

    public function rendersuboverridden(): void
    {
        $this->render('Sub/overridden');
    }

    public function rendersubundersubdir(): void
    {
        $this->viewBuilder()->setClassName('Json');
        $this->render('Sub/viewAll');
    }

    public function nestedrendersub(): void
    {
    }

    public function rendersubafterpath(): void
    {
        $this->viewBuilder()->setTemplatePath('Gadgets');
        $this->render('Sub/viewAll');
    }

    public function buildersub(): void
    {
        $this->viewBuilder()->setTemplate('Sub/viewAll');
    }

    public function overriderender(): void
    {
    }

    public function nestedrendersubafterpath(): void
    {
        $this->viewBuilder()->setTemplatePath('Gadgets');
        $this->render('/Things/nestedrendersub');
    }

    public function nestedrendervariable(): void
    {
    }

    public function rendersubafterpathundersubdir(): void
    {
        $this->viewBuilder()->setClassName('Json')->setTemplatePath('Gadgets');
        $this->render('Sub/viewAll');
    }
}
