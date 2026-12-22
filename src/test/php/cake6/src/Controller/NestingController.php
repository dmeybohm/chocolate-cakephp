<?php
declare(strict_types=1);

namespace App\Controller;

/**
 * An application controller whose templates and elements name other view files.
 */
class NestingController extends AppController
{
    public function renders(): void
    {
    }

    public function outside(): void
    {
        $this->render('/Shared/outer');
    }

    public function rendercamel(): void
    {
    }

    public function rendersub(): void
    {
    }

    public function renderroot(): void
    {
    }

    public function renderelement(): void
    {
    }

    public function prefixedrender(): void
    {
        $this->render('Probe.prefixed_rendering');
    }

    public function themedrender(): void
    {
        $this->viewBuilder()->setTheme('Probe');
    }

    public function prefixedrenderfallback(): void
    {
    }

    public function barepluginrender(): void
    {
    }

    public function prefixedrenderplugin(): void
    {
    }

    public function pathedrender(): void
    {
        $this->viewBuilder()->setTemplatePath('Shared');
        $this->render('/Nesting/pathed_rendering');
    }

    public function rendermissing(): void
    {
    }

    public function themedprefixedrender(): void
    {
        $this->viewBuilder()->setTheme('Other');
    }

    public function prefixedrendersub(): void
    {
    }

    public function prefixedrenderparent(): void
    {
    }

    public function pathedrendergadgets(): void
    {
        $this->viewBuilder()->setTemplatePath('Gadgets');
        $this->render('/Nesting/pathed_rendering');
    }
}
