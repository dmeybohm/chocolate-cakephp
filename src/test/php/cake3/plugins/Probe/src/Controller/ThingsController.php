<?php

namespace Probe\Controller;

use App\Controller\AppController;

/**
 * A controller inside the Probe plugin.
 */
class ThingsController extends AppController
{
    public function index()
    {
    }

    public function other()
    {
        $this->render('other');
    }

    public function overridden()
    {
    }

    public function sharedelement()
    {
    }

    public function appelement()
    {
    }

    public function appfallback()
    {
    }

    public function themedtemplate()
    {
        $this->viewBuilder()->setTheme('Other');
    }

    public function themedoverride()
    {
        $this->viewBuilder()->setTheme('Other');
    }

    public function showcell()
    {
        $this->set('name', $this->getRequest()->getQuery('name'));
    }

    public function crossplugin()
    {
        $this->render('Other.in_other');
    }

    public function crossfallback()
    {
        $this->render('Other.in_app');
    }

    public function crossnotcaller()
    {
        $this->render('Other.in_probe');
    }

    public function crossoverride()
    {
        $this->render('Other.overridden_other');
    }

    public function crossinner()
    {
        $this->render('Other.inner');
    }

    public function crosselement()
    {
    }

    public function crosselementfallback()
    {
    }

    public function crosselementnotcaller()
    {
    }

    public function fallbackinner()
    {
    }

    public function loadTable($alias)
    {
        return $this->getTableLocator()->get($alias);
    }

    public function helpercell()
    {
        $this->viewBuilder()->setHelpers(['Aliased' => ['className' => 'Marker']]);
        $this->set('name', $this->getRequest()->getQuery('name'));
    }

    public function overriddenelement()
    {
    }

    public function nestedrender()
    {
    }

    public function nestedrenderapp()
    {
    }

    public function nestedfallback()
    {
    }

    public function pluginfalseelement()
    {
    }

    public function rendersub()
    {
        $this->render('Sub/viewAll');
    }

    public function rendersubinapp()
    {
        $this->render('Sub/inApp');
    }

    public function rendersuboverridden()
    {
        $this->render('Sub/overridden');
    }

    public function rendersubundersubdir()
    {
        $this->viewBuilder()->setClassName('Json');
        $this->render('Sub/viewAll');
    }

    public function nestedrendersub()
    {
    }

    public function rendersubafterpath()
    {
        $this->viewBuilder()->setTemplatePath('Gadgets');
        $this->render('Sub/viewAll');
    }

    public function buildersub()
    {
        $this->viewBuilder()->setTemplate('Sub/viewAll');
    }

    public function overriderender()
    {
    }

    public function nestedrendersubafterpath()
    {
        $this->viewBuilder()->setTemplatePath('Gadgets');
        $this->render('/Things/nestedrendersub');
    }

    public function nestedrendervariable()
    {
    }

    public function rendersubafterpathundersubdir()
    {
        $this->viewBuilder()->setClassName('Json')->setTemplatePath('Gadgets');
        $this->render('Sub/viewAll');
    }
}
