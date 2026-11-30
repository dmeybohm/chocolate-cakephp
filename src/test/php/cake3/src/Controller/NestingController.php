<?php

namespace App\Controller;

/**
 * An application controller whose templates, elements and layouts name other view files.
 */
class NestingController extends AppController
{
    public function renders()
    {
    }

    public function outside()
    {
        $this->render('/Shared/outer');
    }

    public function rendercamel()
    {
    }

    public function rendersub()
    {
    }

    public function renderroot()
    {
    }

    public function renderelement()
    {
    }

    public function extends()
    {
    }

    public function extendsoutside()
    {
        $this->render('/Shared/extending');
    }

    public function extendscamel()
    {
    }

    public function extendssub()
    {
    }

    public function extendsroot()
    {
    }

    public function extendsplugin()
    {
    }

    public function extendelement()
    {
    }

    public function extendelementcamel()
    {
    }

    public function extendlayout()
    {
        $this->viewBuilder()->enableAutoLayout(true);
        $this->viewBuilder()->setLayout('extending');
    }

    public function extendlayoutcamel()
    {
        $this->viewBuilder()->enableAutoLayout(true);
        $this->viewBuilder()->setLayout('extending_camel');
        $this->render('extendlayout');
    }

    public function extendelementroot()
    {
    }

    public function extendlayoutroot()
    {
        $this->viewBuilder()->enableAutoLayout(true);
        $this->viewBuilder()->setLayout('extending_root');
        $this->render('extendlayout');
    }

    public function prefixedrender()
    {
        $this->render('Probe.prefixed_rendering');
    }

    public function prefixedextend()
    {
        $this->render('Probe.prefixed_extending');
    }

    public function themedrender()
    {
        $this->viewBuilder()->setTheme('Probe');
    }

    public function themedextend()
    {
        $this->viewBuilder()->setTheme('Probe');
    }

    public function prefixedrenderfallback()
    {
    }

    public function prefixedrenderplugin()
    {
    }

    public function prefixedextendfallback()
    {
    }

    public function pathedrender()
    {
        $this->viewBuilder()->setTemplatePath('Shared');
        $this->render('/Nesting/pathed_rendering');
    }

    public function pathedextend()
    {
        $this->viewBuilder()->setTemplatePath('Shared');
        $this->render('/Nesting/pathed_extending');
    }
}
