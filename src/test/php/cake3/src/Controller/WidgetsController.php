<?php

namespace App\Controller;

/**
 * An application controller, outside any plugin.
 */
class WidgetsController extends AppController
{
    public function templatelayout()
    {
        $this->viewBuilder()->enableAutoLayout(true);
    }

    public function unprefixed()
    {
        $this->render('only_in_plugin');
    }

    public function prefixed()
    {
        $this->render('Probe.only_in_plugin');
    }

    public function wrongcaseelement()
    {
    }

    public function pluginelement()
    {
    }

    public function prefixedelement()
    {
    }

    public function showcell()
    {
        $this->set('name', $this->getRequest()->getQuery('name'));
        $this->set('data', $this->getRequest()->getQuery('data', []));
    }

    public function prefixedfallback()
    {
        $this->render('Probe.app_only');
    }

    public function prefixedoverride()
    {
        $this->render('Probe.overridden_widget');
    }

    public function prefixedappelement()
    {
    }

    public function barepluginelement()
    {
    }

    public function prefixedinner()
    {
        $this->render('Probe.inner');
    }

    public function othershowcell()
    {
        $this->set('name', $this->getRequest()->getQuery('name'));
        $this->render('Other.showcell');
    }

    public function cellnamedtemplate()
    {
    }

    public function helpertemplate()
    {
        $this->viewBuilder()->setHelpers(['Aliased' => ['className' => 'Marker']]);
    }

    public function helpercell()
    {
        $this->viewBuilder()->setHelpers(['Aliased' => ['className' => 'Marker']]);
        $this->set('name', $this->getRequest()->getQuery('name'));
    }

    public function viewAll()
    {
    }

    public function rendercamel()
    {
        $this->render('viewAll');
    }

    public function rendersub()
    {
        $this->render('Sub/viewAll');
    }

    public function camelelement()
    {
    }

    public function buildercamel()
    {
        $this->viewBuilder()->setTemplate('viewAll');
    }

    public function buildersub()
    {
        $this->viewBuilder()->setTemplate('Sub/viewAll');
    }

    public function builderpathcamel()
    {
        $this->viewBuilder()->setTemplatePath('Gadgets')->setTemplate('viewAll');
    }

    public function builderPathOnly()
    {
        $this->viewBuilder()->setTemplatePath('Gadgets');
    }

    public function builderpathafter()
    {
        $this->viewBuilder()->setTemplate('viewAll');
        $this->viewBuilder()->setTemplatePath('Gadgets');
    }

    public function renderafterpath()
    {
        $this->viewBuilder()->setTemplatePath('Gadgets');
        $this->render('viewAll');
    }

    public function renderbeforepath()
    {
        $this->render('viewAll');
        $this->viewBuilder()->setTemplatePath('Gadgets');
    }

    public function renderbetweenpaths()
    {
        $name = 'viewAll';
        $this->viewBuilder()->setTemplatePath('Gadgets');
        if ($this->getRequest()->getQuery('quick')) {
            $this->render($name);
        }
        $this->viewBuilder()->setTemplatePath('Trinkets');
        $this->viewBuilder()->setTemplate($name);
    }

    public function buildertwotemplates()
    {
        $this->viewBuilder()->setTemplate('appOnly');
        $this->viewBuilder()->setTemplate('viewAll');
    }

    public function buildertwotemplateschained()
    {
        $this->viewBuilder()->setTemplate('appOnly')->setTemplate('viewAll');
    }

    public function builderpathreplaced()
    {
        $this->viewBuilder()->setTemplatePath('Gadgets');
        $this->viewBuilder()->setTemplatePath('Nowhere');
        $this->viewBuilder()->setTemplate('viewAll');
    }

    public function builderpluginpath()
    {
        $this->viewBuilder()->setTemplatePath('Gadgets');
        $this->viewBuilder()->setTemplate('Probe.viewAll');
    }

    public function builderuntakenpath()
    {
        if ($this->getRequest()->getQuery('move')) {
            $this->viewBuilder()->setTemplatePath('Gadgets');
        }
        $this->viewBuilder()->setTemplate('viewAll');
    }

    public function rendersubafterpath()
    {
        $this->viewBuilder()->setTemplatePath('Gadgets');
        $this->render('Sub/viewAll');
    }

    public function builderPathConditional()
    {
        $this->viewBuilder()->setTemplatePath('Gadgets');
        if ($this->request->getQuery('pick')) {
            $this->viewBuilder()->setTemplate('viewAll');
        }
    }

    public function cellrendercamel()
    {
    }

    public function cellrenderoverride()
    {
    }

    public function cellmethodrender()
    {
    }

    public function prefixedoverrideelement()
    {
    }

    public function themedcell()
    {
        $this->viewBuilder()->setTheme('Probe');
    }

    public function themedelement()
    {
        $this->viewBuilder()->setTheme('Probe');
    }

    public function themedappelement()
    {
        $this->viewBuilder()->setTheme('Probe');
    }

    public function themedtemplate()
    {
        $this->viewBuilder()->setTheme('Other');
    }

    public function themedapptemplate()
    {
        $this->viewBuilder()->setTheme('Other');
    }

    public function unloadedtheme()
    {
        $this->viewBuilder()->setTheme('Unloaded');
    }

    public function nowheretheme()
    {
        $this->viewBuilder()->setTheme('Nowhere');
    }

    public function secondpath()
    {
    }

    public function bothpaths()
    {
    }

    public function otherkindonly()
    {
    }

    public function unloadedprefix()
    {
        $this->render('Unloaded.viewAll');
    }

    public function othercaseprefix()
    {
        $this->render('probe.only_in_plugin');
    }

    public function lowerprefix()
    {
        $this->render('lower.only_in_lower');
    }

    public function pluginsub()
    {
        $this->render('Probe.Sub/viewAll');
    }

    public function unloadedprefixelement()
    {
    }

    public function unloadedprefixafterpath()
    {
        $this->viewBuilder()->setTemplatePath('Gadgets');
        $this->render('Unloaded.viewAll');
    }

    public function vendorprefixedelement()
    {
    }

    public function ignoremissingelement()
    {
    }

    public function buildermissing()
    {
        $this->viewBuilder()->setTemplate('nowhere');
    }

    public function frameworkelement()
    {
    }

    public function pluginfalseprefixed()
    {
    }

    public function subdirtemplate()
    {
        $this->viewBuilder()->setClassName('Json');
        $this->render('sub_dir_target');
    }

    public function subdirbuilder()
    {
        $this->viewBuilder()->setClassName('Json')->setTemplate('sub_dir_target');
    }

    public function subdirrender()
    {
        $this->viewBuilder()->setClassName('Json');
    }

    public function subdirelement()
    {
        $this->viewBuilder()->setClassName('Json');
    }

    public function subdirappelement()
    {
        $this->viewBuilder()->setClassName('Json');
    }

    public function pluginsubinapp()
    {
        $this->render('Probe.Sub/inApp');
    }

    public function pluginabsolute()
    {
        $this->viewBuilder()->setTemplatePath('Gadgets');
        $this->render('Probe./Sub/viewAll');
    }

    public function pluginsubdir()
    {
        $this->viewBuilder()->setClassName('Json');
        $this->render('Probe.sub_dir_target');
    }

    public function pluginsubundersubdir()
    {
        $this->viewBuilder()->setClassName('Json');
        $this->render('Probe.Sub/viewAll');
    }

    public function pluginabsoluteundersubdir()
    {
        $this->viewBuilder()->setClassName('Json');
        $this->render('Probe./Sub/viewAll');
    }

    public function themedprefixed()
    {
        $this->viewBuilder()->setTheme('Other');
        $this->render('Probe.themed_target');
    }

    public function themedprefixedoverride()
    {
        $this->viewBuilder()->setTheme('Other');
        $this->render('Probe.themed_override');
    }

    public function builderpluginsub()
    {
        $this->viewBuilder()->setTemplate('Probe.Sub/viewAll');
    }

    public function pluginsubafterpath()
    {
        $this->viewBuilder()->setTemplatePath('Gadgets');
        $this->render('Probe.Sub/viewAll');
    }

    public function pluginsubafterownpath()
    {
        $this->viewBuilder()->setTemplatePath('Widgets');
        $this->render('Probe.Sub/viewAll');
    }

    public function pluginsubafterslashedpath()
    {
        $this->viewBuilder()->setTemplatePath('Widgets/');
        $this->render('Probe.Sub/viewAll');
    }

    public function themedprefixedelement()
    {
        $this->viewBuilder()->setTheme('Other');
    }

    public function themedoverrideelement()
    {
        $this->viewBuilder()->setTheme('Other');
    }

    public function themedplugincell()
    {
        $this->viewBuilder()->setTheme('Other');
    }

    public function viewpathassigned()
    {
        $this->viewPath = 'Gadgets';
        $this->render('viewAll');
    }

    public function viewpropertyafterpath()
    {
        $this->viewBuilder()->setTemplatePath('Gadgets');
        $this->view = 'viewAll';
    }

    public function viewpathonly()
    {
        $this->viewPath = 'Gadgets';
    }

    public function rendersubundersubdir()
    {
        $this->viewBuilder()->setClassName('Json');
        $this->render('Sub/viewAll');
    }

    public function rendersubafterpathundersubdir()
    {
        $this->viewBuilder()->setClassName('Json')->setTemplatePath('Gadgets');
        $this->render('Sub/viewAll');
    }

    public function absoluteundersubdir()
    {
        $this->viewBuilder()->setClassName('Json');
        $this->render('/Shared/other');
    }

    public function pluginsubafterpathundersubdir()
    {
        $this->viewBuilder()->setClassName('Json')->setTemplatePath('Gadgets');
        $this->render('Probe.Sub/viewAll');
    }

    public function subdirrendersub()
    {
        $this->viewBuilder()->setClassName('Json');
    }

    public function subdirnestedrender()
    {
        $this->viewBuilder()->setClassName('Json');
        $this->render('Sub/nestedrender');
    }

    public function renderparent()
    {
        $this->render('../Gadgets/view_all');
    }

    public function builderparent()
    {
        $this->viewBuilder()->setTemplate('../Gadgets/view_all');
    }

    public function renderparentafternestedpath()
    {
        $this->viewBuilder()->setTemplatePath('Gadgets/Sub');
        $this->render('../view_all');
    }

    public function renderparentthroughmissingdirectory()
    {
        $this->viewBuilder()->setTemplatePath('Nowhere');
        $this->render('../Gadgets/view_all');
    }

    public function renderoutsidetemplates()
    {
        $this->render('../../outside/escaped');
    }

    public function rendercurrentdirectory()
    {
        $this->render('./view_all');
    }

    public function renderdoubleslash()
    {
        $this->render('Sub//viewAll');
    }

    public function parentelement()
    {
    }

    public function outsideelement()
    {
    }

    public function cellrenderparent()
    {
    }

    public function subdirprefixedrenderparent()
    {
        $this->viewBuilder()->setClassName('Json');
    }

    public function subdirrenderparent()
    {
        $this->viewBuilder()->setClassName('Json');
    }
}
