<?php

namespace App\Controller;

use Cake\Event\Event;

/**
 * An application controller that overrides framework methods beside its actions.
 */
class ActionsController extends AppController
{
    public function beforeFilter(Event $event)
    {
        if ($this->request->getQuery('path')) {
            $this->viewBuilder()->setTemplatePath('Gadgets');
        }
        if ($this->request->getQuery('early')) {
            return $this->render('early');
        }
    }

    public function beforeRender(Event $event)
    {
        if ($this->request->getQuery('swap')) {
            $this->viewBuilder()->setTemplate('swapped');
        }
    }

    public function viewBuilder()
    {
        return parent::viewBuilder();
    }

    public function _viewPath()
    {
        return parent::_viewPath();
    }

    public function index()
    {
    }

    public function _hidden()
    {
    }

    protected function guarded()
    {
    }
}
