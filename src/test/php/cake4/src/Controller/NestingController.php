<?php
declare(strict_types=1);

namespace App\Controller;

/**
 * An application controller whose templates, elements and layouts name other view files.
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

    public function extends(): void
    {
    }

    public function extendsoutside(): void
    {
        $this->render('/Shared/extending');
    }

    public function extendscamel(): void
    {
    }

    public function extendssub(): void
    {
    }

    public function extendsroot(): void
    {
    }

    public function extendsplugin(): void
    {
    }

    public function extendelement(): void
    {
    }

    public function extendelementcamel(): void
    {
    }

    public function extendlayout(): void
    {
        $this->viewBuilder()->enableAutoLayout(true);
        $this->viewBuilder()->setLayout('extending');
    }

    public function extendlayoutcamel(): void
    {
        $this->viewBuilder()->enableAutoLayout(true);
        $this->viewBuilder()->setLayout('extending_camel');
        $this->render('extendlayout');
    }

    public function extendelementroot(): void
    {
    }

    public function extendlayoutroot(): void
    {
        $this->viewBuilder()->enableAutoLayout(true);
        $this->viewBuilder()->setLayout('extending_root');
        $this->render('extendlayout');
    }

    public function prefixedrender(): void
    {
        $this->render('Probe.prefixed_rendering');
    }

    public function prefixedextend(): void
    {
        $this->render('Probe.prefixed_extending');
    }

    public function themedrender(): void
    {
        $this->viewBuilder()->setTheme('Probe');
    }

    public function themedextend(): void
    {
        $this->viewBuilder()->setTheme('Probe');
    }

    public function prefixedrenderfallback(): void
    {
    }

    public function prefixedrenderplugin(): void
    {
    }

    public function prefixedextendfallback(): void
    {
    }

    public function pathedrender(): void
    {
        $this->viewBuilder()->setTemplatePath('Shared');
        $this->render('/Nesting/pathed_rendering');
    }

    public function pathedextend(): void
    {
        $this->viewBuilder()->setTemplatePath('Shared');
        $this->render('/Nesting/pathed_extending');
    }
}
