<?php

namespace App\Controller;

/**
 * An application controller whose templates and elements name other view files.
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

    public function prefixedrender()
    {
        $this->render('Probe.prefixed_rendering');
    }

    public function themedrender()
    {
        $this->viewBuilder()->setTheme('Probe');
    }

    public function prefixedrenderfallback()
    {
    }

    public function prefixedrenderplugin()
    {
    }

    public function pathedrender()
    {
        $this->viewBuilder()->setTemplatePath('Shared');
        $this->render('/Nesting/pathed_rendering');
    }
}
