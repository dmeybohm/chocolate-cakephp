<?php

namespace App\Test\TestCase;

use BadMethodCallException;
use Cake\TestSuite\IntegrationTestTrait;
use Cake\TestSuite\TestCase;
use Cake\View\Exception\MissingCellException;
use Cake\View\Exception\MissingCellViewException;
use Cake\View\Exception\MissingHelperException;

/**
 * Cell class and template resolution, which cell navigation and cell view variables depend on.
 */
class CellTest extends TestCase
{
    use IntegrationTestTrait;

    public function setUp()
    {
        parent::setUp();
        $this->disableErrorHandlerMiddleware();
        $this->useHttpServer(true);
    }

    public function testPluginCellRendersTemplateFromPlugin()
    {
        $this->get('/widgets/showcell?name=Probe.Gadget::own');
        $this->assertResponseEquals('plugin:cell/Gadget/own');
    }

    public function testPluginCellFallsBackToAppTemplate()
    {
        $this->get('/widgets/showcell?name=Probe.Gadget::appfallback');
        $this->assertResponseEquals('app:cell/Gadget/appfallback');
    }

    public function testAppOverrideWinsOverPluginCellTemplate()
    {
        $this->get('/widgets/showcell?name=Probe.Gadget::overridden');
        $this->assertResponseEquals('override:cell/Gadget/overridden');
    }

    public function testAppCellDoesNotReachPluginTemplate()
    {
        $this->expectException(MissingCellViewException::class);
        $this->expectExceptionMessage('pluginonly');
        $this->get('/widgets/showcell?name=Lamp::pluginonly');
    }

    public function testAppTemplateDoesNotReachPluginCellUnprefixed()
    {
        $this->expectException(MissingCellException::class);
        $this->expectExceptionMessage('Gadget');
        $this->get('/widgets/showcell?name=Gadget::own');
    }

    public function testPluginTemplateDoesNotReachOwnPluginCellUnprefixed()
    {
        $this->expectException(MissingCellException::class);
        $this->expectExceptionMessage('Gadget');
        $this->get('/probe/things/showcell?name=Gadget::own');
    }

    public function testPluginTemplateRendersAppCellUnprefixed()
    {
        $this->get('/probe/things/showcell?name=Lamp::own');
        $this->assertResponseEquals('app:cell/Lamp/own');
    }

    public function testPluginTemplateRendersOtherPluginCell()
    {
        $this->get('/probe/things/showcell?name=Other.Sprocket::own');
        $this->assertResponseEquals('other:cell/Sprocket/own');
    }

    public function testOtherPluginCellDoesNotFallBackToCallingPlugin()
    {
        $this->expectException(MissingCellViewException::class);
        $this->expectExceptionMessage('inprobe');
        $this->get('/probe/things/showcell?name=Other.Sprocket::inprobe');
    }

    public function testElementInPluginCellTemplateResolvesInCellPlugin()
    {
        $this->get('/widgets/showcell?name=Probe.Gadget::elementinplugin');
        $this->assertResponseEquals('plugin:element/shared');
    }

    public function testElementInFallbackCellTemplateResolvesInCellPlugin()
    {
        $this->get('/widgets/showcell?name=Probe.Gadget::elementinapp');
        $this->assertResponseEquals('plugin:element/shared');
    }

    public function testElementInCellCalledFromOtherPluginTemplateResolvesInCellPlugin()
    {
        $this->get('/widgets/othershowcell?name=Probe.Gadget::elementinplugin');
        $this->assertResponseEquals('plugin:element/shared');
    }

    public function testElementInAppCellCalledFromPluginResolvesInApp()
    {
        $this->get('/probe/things/showcell?name=Lamp::elementinapp');
        $this->assertResponseEquals('app:element/shared');
    }

    public function testElementInNamedCellTemplateResolvesInCellPlugin()
    {
        $this->get('/widgets/cellnamedtemplate');
        $this->assertResponseEquals('plugin:element/shared');
    }

    public function testElementInPluginCellFallsBackToAppElement()
    {
        $this->get('/widgets/showcell?name=Probe.Gadget::elementappfallback');
        $this->assertResponseEquals('app:element/app_only');
    }

    public function testControllerHelperReachesItsTemplate()
    {
        $this->get('/widgets/helpertemplate');
        $this->assertResponseEquals('App\\View\\Helper\\MarkerHelper');
    }

    public function testControllerHelperReachesCellTemplate()
    {
        $this->get('/widgets/helpercell?name=Lamp::helper');
        $this->assertResponseEquals('App\\View\\Helper\\MarkerHelper');
    }

    public function testControllerHelperReachesElementInCellTemplate()
    {
        $this->get('/widgets/helpercell?name=Lamp::helperelement');
        $this->assertResponseEquals('App\\View\\Helper\\MarkerHelper');
    }

    public function testCellTemplateHasNoHelperItsCallerLacks()
    {
        $this->expectException(MissingHelperException::class);
        $this->expectExceptionMessage('AliasedHelper');
        $this->get('/widgets/showcell?name=Lamp::helper');
    }

    public function testCellRenderNameIsUnderscored()
    {
        $this->get('/widgets/cellrendercamel');
        $this->assertResponseEquals('app:cell/Lamp/view_all');
    }

    public function testCellWithoutActionRendersDisplayTemplate()
    {
        $this->get('/widgets/showcell?name=Lamp');
        $this->assertResponseEquals('app:cell/Lamp/display');
    }

    public function testCellInvokesAFrameworkMethodNamedAsItsAction()
    {
        $this->get('/widgets/showcell?name=Lamp::initialize');
        $this->assertResponseEquals('app:cell/Lamp/initialize');
    }

    public function testCellMethodNamedLikeAControllerMethodIsAnAction()
    {
        $this->get('/widgets/showcell?name=Lamp::redirect');
        $this->assertResponseEquals('app:cell/Lamp/redirect');
    }

    public function testFrameworkCellPublicMethodNames()
    {
        $names = [];
        foreach ((new \ReflectionClass(\Cake\View\Cell::class))->getMethods(\ReflectionMethod::IS_PUBLIC) as $method) {
            $names[] = $method->getName();
        }
        sort($names);

        $this->assertSame([
            '__construct', '__debugInfo', '__get', '__set', '__toString', 'createView',
            'dispatchEvent', 'eventManager', 'getEventManager', 'getModelType', 'getTableLocator',
            'initialize', 'loadModel', 'modelFactory', 'modelType', 'render', 'set',
            'setEventManager', 'setModelType', 'setTableLocator', 'tableLocator', 'viewBuilder',
            'viewOptions',
        ], $names);
    }

    public function testCellActionTemplateIsTheUnderscoredActionName()
    {
        $this->get('/widgets/showcell?name=Lamp::showAll');
        $this->assertResponseEquals('app:cell/Lamp/show_all');
    }

    public function testNestedCellTemplateIsUnderItsPath()
    {
        $this->get('/widgets/showcell?name=Admin/Shelf');
        $this->assertResponseEquals('app:cell/Admin/Shelf/display');
    }

    public function testCellWithMissingActionFails()
    {
        $this->expectException(BadMethodCallException::class);
        $this->expectExceptionMessage('nope');
        $this->get('/widgets/showcell?name=Lamp::nope');
    }

    public function testCellWithoutDisplayFailsWhenCalledBare()
    {
        $this->expectException(BadMethodCallException::class);
        $this->expectExceptionMessage('display');
        $this->get('/widgets/showcell?name=Framed');
    }

    public function testCellProtectedMethodIsNotAnAction()
    {
        $this->expectException(BadMethodCallException::class);
        $this->expectExceptionMessage('does not have a "shaded" method');
        $this->get('/widgets/showcell?name=Hooded::shaded');
    }

    public function testCellPrivateMethodIsNotAnAction()
    {
        $this->expectException(BadMethodCallException::class);
        $this->expectExceptionMessage('does not have a "sealed" method');
        $this->get('/widgets/showcell?name=Hooded::sealed');
    }

    public function testCellStaticMethodIsAnAction()
    {
        $this->get('/widgets/showcell?name=Hooded::fixed');
        $this->assertResponseEquals('app:cell/Hooded/fixed');
    }

    public function testCellActionInheritedFromParentCellIsReachable()
    {
        $this->get('/widgets/showcell?name=Sconce::own');
        $this->assertResponseEquals('app:cell/Sconce/own');
    }

    public function testCellDataKeyIsDroppedSoNeedsNoParameter()
    {
        $this->get('/widgets/showcell?name=Lamp&data[id]=42');
        $this->assertResponseEquals('app:cell/Lamp/display');
    }

    public function testCellPositionalDataNeedsNoParameter()
    {
        $this->get('/widgets/showcell?name=Lamp&data[]=42');
        $this->assertResponseEquals('app:cell/Lamp/display');
    }

    public function testCellDataKeyReachesFirstParameterByPosition()
    {
        $this->get('/widgets/showcell?name=Lamp::named&data[id]=42');
        $this->assertResponseEquals('id:42');
    }

    public function testCellDataKeyReachesVariadicParameterWithoutItsKey()
    {
        $this->get('/widgets/showcell?name=Lamp::variadic&data[id]=42');
        $this->assertResponseEquals('["42"]');
    }

    public function testSetTemplateInCellActionReplacesActionTemplate()
    {
        $this->get('/widgets/showcell?name=Lamp::chooses');
        $this->assertResponseEquals('app:cell/Lamp/chosen');
    }

    public function testRenderInCellMethodRendersTheNameUnderTheCellDirectory()
    {
        $this->get('/widgets/cellmethodrender');
        $this->assertResponseEquals('app:cell/Lamp/explicit');
    }

    public function testViewPropertyInCellActionDoesNotChangeItsTemplate()
    {
        $this->deprecated(function () {
            $this->get('/widgets/showcell?name=Lamp::viewproperty');
        });
        $this->assertResponseEquals('app:cell/Lamp/viewproperty');
    }

    public function testViewPathInCellActionMovesCellTemplate()
    {
        $this->deprecated(function () {
            $this->get('/widgets/showcell?name=Lamp::viewpath');
        });
        $this->assertResponseEquals('app:Gadgets/viewpath');
    }

    public function testCellRenderNameWinsOverSetTemplateInAction()
    {
        $this->get('/widgets/cellrenderoverride');
        $this->assertResponseEquals('app:cell/Lamp/explicit');
    }

    public function testSetTemplatePathInCellActionMovesCellTemplate()
    {
        $this->get('/widgets/showcell?name=Lamp::moved');
        $this->assertResponseEquals('app:Gadgets/moved_cell');
    }

    public function testSetTemplatePathAloneInCellActionRendersActionTemplateUnderIt()
    {
        $this->get('/widgets/showcell?name=Lamp::pathOnly');
        $this->assertResponseEquals('app:Gadgets/path_only');
    }

    public function testSetTemplatePathAfterSetTemplateInCellActionStillApplies()
    {
        $this->get('/widgets/showcell?name=Lamp::pathAfter');
        $this->assertResponseEquals('app:Gadgets/moved_cell');
    }

    public function testSetTemplatePathWithUntakenSetTemplateInCellActionRendersActionTemplateUnderIt()
    {
        $this->get('/widgets/showcell?name=Lamp::pathConditional');
        $this->assertResponseEquals('app:Gadgets/path_conditional');
    }

    public function testThemedCellTemplateWinsOverAppCellTemplate()
    {
        $this->get('/widgets/themedcell');
        $this->assertResponseEquals('plugin:cell/Lamp/themed');
    }

    public function testCellBuilderSetTemplateOfMissingTemplateFails()
    {
        $this->expectException(MissingCellViewException::class);
        $this->expectExceptionMessage('nowhere');
        $this->get('/widgets/showcell?name=Lamp::buildermissing');
    }

    public function testPluginSetTemplateInCellActionIsUnderTheCellDirectoryInThePlugin()
    {
        $this->get('/widgets/showcell?name=Lamp::prefixed');
        $this->assertResponseEquals('plugin:cell/Lamp/view_all');
    }

    public function testPluginSetTemplateNameWithSlashInCellActionIsUnderTheCellDirectoryInThePlugin()
    {
        $this->get('/widgets/showcell?name=Lamp::prefixedsub');
        $this->assertResponseEquals('plugin:cell/Lamp/Sub/viewAll');
    }

    public function testThemedCellTemplateWinsOverPluginCellTemplate()
    {
        $this->get('/widgets/themedplugincell');
        $this->assertResponseEquals('theme:cell/Gadget/own');
    }

    public function testSetTemplateNameWithSlashInPluginCellActionIsUnderTheCellDirectory()
    {
        $this->get('/widgets/showcell?name=Probe.Gadget::sub');
        $this->assertResponseEquals('plugin:cell/Gadget/Sub/viewAll');
    }

    public function testCellRenderNameWithParentDirectoryRendersTheSiblingCellTemplate()
    {
        $this->get('/widgets/cellrenderparent');
        $this->assertResponseEquals('app:cell/Sconce/own');
    }
}
