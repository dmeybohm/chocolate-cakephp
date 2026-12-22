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

    public function barepluginrender()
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

    public function olderpathedrender()
    {
        // Deprecated since 3.4, but still a working setter on 3.10:
        @$this->viewBuilder()->templatePath('Shared');
        $this->render('/Nesting/pathed_rendering');
    }

    public function rendermissing()
    {
    }

    public function themedprefixedrender()
    {
        $this->viewBuilder()->setTheme('Other');
    }

    public function prefixedrendersub()
    {
    }

    public function prefixedrenderparent()
    {
    }

    public function pathedrendergadgets()
    {
        $this->viewBuilder()->setTemplatePath('Gadgets');
        $this->render('/Nesting/pathed_rendering');
    }

    public function propertypathedrender()
    {
        // Deprecated since 3.1, so the notice is silenced:
        @$this->viewPath = 'Shared';
        $this->render('/Nesting/pathed_rendering');
    }
}
