<?php
declare(strict_types=1);

namespace App\Controller;

/**
 * An application controller, outside any plugin.
 */
#[\AllowDynamicProperties]
class WidgetsController extends AppController
{
    public function templatelayout(): void
    {
        $this->viewBuilder()->enableAutoLayout(true);
    }

    public function unprefixed(): void
    {
        $this->render('only_in_plugin');
    }

    public function prefixed(): void
    {
        $this->render('Probe.only_in_plugin');
    }

    public function wrongcaseelement(): void
    {
    }

    public function pluginelement(): void
    {
    }

    public function prefixedelement(): void
    {
    }

    public function showcell(): void
    {
        $this->set('name', $this->getRequest()->getQuery('name'));
        $this->set('data', $this->getRequest()->getQuery('data', []));
    }

    public function prefixedfallback(): void
    {
        $this->render('Probe.app_only');
    }

    public function prefixedoverride(): void
    {
        $this->render('Probe.overridden_widget');
    }

    public function prefixedappelement(): void
    {
    }

    public function barepluginelement(): void
    {
    }

    public function prefixedinner(): void
    {
        $this->render('Probe.inner');
    }

    public function othershowcell(): void
    {
        $this->set('name', $this->getRequest()->getQuery('name'));
        $this->render('Other.showcell');
    }

    public function cellnamedtemplate(): void
    {
    }

    public function helpertemplate(): void
    {
        $this->viewBuilder()->addHelper('Aliased', ['className' => 'Marker']);
    }

    public function helpercell(): void
    {
        $this->viewBuilder()->addHelper('Aliased', ['className' => 'Marker']);
        $this->set('name', $this->getRequest()->getQuery('name'));
    }

    public function viewAll(): void
    {
    }

    public function rendercamel(): void
    {
        $this->render('viewAll');
    }

    public function rendersub(): void
    {
        $this->render('Sub/viewAll');
    }

    public function camelelement(): void
    {
    }

    public function buildercamel(): void
    {
        $this->viewBuilder()->setTemplate('viewAll');
    }

    public function buildersub(): void
    {
        $this->viewBuilder()->setTemplate('Sub/viewAll');
    }

    public function builderpathcamel(): void
    {
        $this->viewBuilder()->setTemplatePath('Gadgets')->setTemplate('viewAll');
    }

    public function builderPathOnly(): void
    {
        $this->viewBuilder()->setTemplatePath('Gadgets');
    }

    public function builderpathafter(): void
    {
        $this->viewBuilder()->setTemplate('viewAll');
        $this->viewBuilder()->setTemplatePath('Gadgets');
    }

    public function renderafterpath(): void
    {
        $this->viewBuilder()->setTemplatePath('Gadgets');
        $this->render('viewAll');
    }

    public function renderbeforepath(): void
    {
        $this->render('viewAll');
        $this->viewBuilder()->setTemplatePath('Gadgets');
    }

    public function renderbetweenpaths(): void
    {
        $name = 'viewAll';
        $this->viewBuilder()->setTemplatePath('Gadgets');
        if ($this->getRequest()->getQuery('quick')) {
            $this->render($name);
        }
        $this->viewBuilder()->setTemplatePath('Trinkets');
        $this->viewBuilder()->setTemplate($name);
    }

    public function buildertwotemplates(): void
    {
        $this->viewBuilder()->setTemplate('appOnly');
        $this->viewBuilder()->setTemplate('viewAll');
    }

    public function buildertwotemplateschained(): void
    {
        $this->viewBuilder()->setTemplate('appOnly')->setTemplate('viewAll');
    }

    public function builderpathreplaced(): void
    {
        $this->viewBuilder()->setTemplatePath('Gadgets');
        $this->viewBuilder()->setTemplatePath('Nowhere');
        $this->viewBuilder()->setTemplate('viewAll');
    }

    public function builderpluginpath(): void
    {
        $this->viewBuilder()->setTemplatePath('Gadgets');
        $this->viewBuilder()->setTemplate('Probe.viewAll');
    }

    public function builderuntakenpath(): void
    {
        if ($this->getRequest()->getQuery('move')) {
            $this->viewBuilder()->setTemplatePath('Gadgets');
        }
        $this->viewBuilder()->setTemplate('viewAll');
    }

    public function rendersubafterpath(): void
    {
        $this->viewBuilder()->setTemplatePath('Gadgets');
        $this->render('Sub/viewAll');
    }

    public function builderPathConditional(): void
    {
        $this->viewBuilder()->setTemplatePath('Gadgets');
        if ($this->request->getQuery('pick')) {
            $this->viewBuilder()->setTemplate('viewAll');
        }
    }

    public function cellrendercamel(): void
    {
    }

    public function cellrenderoverride(): void
    {
    }

    public function cellmethodrender(): void
    {
    }

    public function prefixedoverrideelement(): void
    {
    }

    public function themedcell(): void
    {
        $this->viewBuilder()->setTheme('Probe');
    }

    public function themedelement(): void
    {
        $this->viewBuilder()->setTheme('Probe');
    }

    public function themedappelement(): void
    {
        $this->viewBuilder()->setTheme('Probe');
    }

    public function themedtemplate(): void
    {
        $this->viewBuilder()->setTheme('Other');
    }

    public function themedapptemplate(): void
    {
        $this->viewBuilder()->setTheme('Other');
    }

    public function unloadedtheme(): void
    {
        $this->viewBuilder()->setTheme('Unloaded');
    }

    public function nowheretheme(): void
    {
        $this->viewBuilder()->setTheme('Nowhere');
    }

    public function secondpath(): void
    {
    }

    public function bothpaths(): void
    {
    }

    public function otherkindonly(): void
    {
    }

    public function unloadedprefix(): void
    {
        $this->render('Unloaded.viewAll');
    }

    public function othercaseprefix(): void
    {
        $this->render('probe.only_in_plugin');
    }

    public function lowerprefix(): void
    {
        $this->render('lower.only_in_lower');
    }

    public function pluginsub(): void
    {
        $this->render('Probe.Sub/viewAll');
    }

    public function unloadedprefixelement(): void
    {
    }

    public function unloadedprefixafterpath(): void
    {
        $this->viewBuilder()->setTemplatePath('Gadgets');
        $this->render('Unloaded.viewAll');
    }

    public function vendorprefixedelement(): void
    {
    }

    public function ignoremissingelement(): void
    {
    }

    public function buildermissing(): void
    {
        $this->viewBuilder()->setTemplate('nowhere');
    }

    public function frameworkelement(): void
    {
    }

    public function pluginfalseprefixed(): void
    {
    }

    public function subdirtemplate(): void
    {
        $this->viewBuilder()->setClassName('Json');
        $this->render('sub_dir_target');
    }

    public function subdirbuilder(): void
    {
        $this->viewBuilder()->setClassName('Json')->setTemplate('sub_dir_target');
    }

    public function subdirrender(): void
    {
        $this->viewBuilder()->setClassName('Json');
    }

    public function subdirelement(): void
    {
        $this->viewBuilder()->setClassName('Json');
    }

    public function subdirappelement(): void
    {
        $this->viewBuilder()->setClassName('Json');
    }

    public function pluginsubinapp(): void
    {
        $this->render('Probe.Sub/inApp');
    }

    public function pluginabsolute(): void
    {
        $this->viewBuilder()->setTemplatePath('Gadgets');
        $this->render('Probe./Sub/viewAll');
    }

    public function pluginsubdir(): void
    {
        $this->viewBuilder()->setClassName('Json');
        $this->render('Probe.sub_dir_target');
    }

    public function pluginsubundersubdir(): void
    {
        $this->viewBuilder()->setClassName('Json');
        $this->render('Probe.Sub/viewAll');
    }

    public function pluginabsoluteundersubdir(): void
    {
        $this->viewBuilder()->setClassName('Json');
        $this->render('Probe./Sub/viewAll');
    }

    public function themedprefixed(): void
    {
        $this->viewBuilder()->setTheme('Other');
        $this->render('Probe.themed_target');
    }

    public function themedprefixedoverride(): void
    {
        $this->viewBuilder()->setTheme('Other');
        $this->render('Probe.themed_override');
    }

    public function builderpluginsub(): void
    {
        $this->viewBuilder()->setTemplate('Probe.Sub/viewAll');
    }

    public function pluginsubafterpath(): void
    {
        $this->viewBuilder()->setTemplatePath('Gadgets');
        $this->render('Probe.Sub/viewAll');
    }

    public function pluginsubafterownpath(): void
    {
        $this->viewBuilder()->setTemplatePath('Widgets');
        $this->render('Probe.Sub/viewAll');
    }

    public function pluginsubafterslashedpath(): void
    {
        $this->viewBuilder()->setTemplatePath('Widgets/');
        $this->render('Probe.Sub/viewAll');
    }

    public function themedprefixedelement(): void
    {
        $this->viewBuilder()->setTheme('Other');
    }

    public function themedoverrideelement(): void
    {
        $this->viewBuilder()->setTheme('Other');
    }

    public function themedplugincell(): void
    {
        $this->viewBuilder()->setTheme('Other');
    }

    public function viewpathassigned(): void
    {
        $this->viewPath = 'Gadgets';
        $this->render('viewAll');
    }

    public function rendersubundersubdir(): void
    {
        $this->viewBuilder()->setClassName('Json');
        $this->render('Sub/viewAll');
    }

    public function rendersubafterpathundersubdir(): void
    {
        $this->viewBuilder()->setClassName('Json')->setTemplatePath('Gadgets');
        $this->render('Sub/viewAll');
    }

    public function absoluteundersubdir(): void
    {
        $this->viewBuilder()->setClassName('Json');
        $this->render('/Shared/other');
    }

    public function pluginsubafterpathundersubdir(): void
    {
        $this->viewBuilder()->setClassName('Json')->setTemplatePath('Gadgets');
        $this->render('Probe.Sub/viewAll');
    }

    public function subdirrendersub(): void
    {
        $this->viewBuilder()->setClassName('Json');
    }

    public function subdirnestedrender(): void
    {
        $this->viewBuilder()->setClassName('Json');
        $this->render('Sub/nestedrender');
    }

    public function renderparent(): void
    {
        $this->render('../Gadgets/view_all');
    }

    public function builderparent(): void
    {
        $this->viewBuilder()->setTemplate('../Gadgets/view_all');
    }

    public function renderparentafternestedpath(): void
    {
        $this->viewBuilder()->setTemplatePath('Gadgets/Sub');
        $this->render('../view_all');
    }

    public function renderparentthroughmissingdirectory(): void
    {
        $this->viewBuilder()->setTemplatePath('Nowhere');
        $this->render('../Gadgets/view_all');
    }

    public function renderoutsidetemplates(): void
    {
        $this->render('../../outside/escaped');
    }

    public function rendercurrentdirectory(): void
    {
        $this->render('./view_all');
    }

    public function renderdoubleslash(): void
    {
        $this->render('Sub//viewAll');
    }

    public function parentelement(): void
    {
    }

    public function outsideelement(): void
    {
    }

    public function cellrenderparent(): void
    {
    }

    public function subdirprefixedrenderparent(): void
    {
        $this->viewBuilder()->setClassName('Json');
    }

    public function subdirrenderparent(): void
    {
        $this->viewBuilder()->setClassName('Json');
    }
}
