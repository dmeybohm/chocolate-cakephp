<?php
declare(strict_types=1);

namespace App\Test\TestCase;

use BadMethodCallException;
use Cake\TestSuite\IntegrationTestTrait;
use Cake\TestSuite\TestCase;
use Cake\View\Exception\MissingCellException;
use Cake\View\Exception\MissingCellTemplateException;
use Cake\View\Exception\MissingHelperException;

/**
 * Cell class and template resolution, which cell navigation and cell view variables depend on.
 */
class CellTest extends TestCase
{
    use IntegrationTestTrait;

    public function setUp(): void
    {
        parent::setUp();
        $this->disableErrorHandlerMiddleware();
    }

    public function testPluginCellRendersTemplateFromPlugin(): void
    {
        $this->get('/widgets/showcell?name=Probe.Gadget::own');
        $this->assertResponseEquals('plugin:cell/Gadget/own');
    }

    public function testPluginCellFallsBackToAppTemplate(): void
    {
        $this->get('/widgets/showcell?name=Probe.Gadget::appfallback');
        $this->assertResponseEquals('app:cell/Gadget/appfallback');
    }

    public function testAppOverrideWinsOverPluginCellTemplate(): void
    {
        $this->get('/widgets/showcell?name=Probe.Gadget::overridden');
        $this->assertResponseEquals('override:cell/Gadget/overridden');
    }

    public function testAppCellDoesNotReachPluginTemplate(): void
    {
        $this->expectException(MissingCellTemplateException::class);
        $this->expectExceptionMessage('pluginonly');
        $this->get('/widgets/showcell?name=Lamp::pluginonly');
    }

    public function testAppTemplateDoesNotReachPluginCellUnprefixed(): void
    {
        $this->expectException(MissingCellException::class);
        $this->expectExceptionMessage('Gadget');
        $this->get('/widgets/showcell?name=Gadget::own');
    }

    public function testPluginTemplateDoesNotReachOwnPluginCellUnprefixed(): void
    {
        $this->expectException(MissingCellException::class);
        $this->expectExceptionMessage('Gadget');
        $this->get('/probe/things/showcell?name=Gadget::own');
    }

    public function testPluginTemplateRendersAppCellUnprefixed(): void
    {
        $this->get('/probe/things/showcell?name=Lamp::own');
        $this->assertResponseEquals('app:cell/Lamp/own');
    }

    public function testPluginTemplateRendersOtherPluginCell(): void
    {
        $this->get('/probe/things/showcell?name=Other.Sprocket::own');
        $this->assertResponseEquals('other:cell/Sprocket/own');
    }

    public function testOtherPluginCellDoesNotFallBackToCallingPlugin(): void
    {
        $this->expectException(MissingCellTemplateException::class);
        $this->expectExceptionMessage('inprobe');
        $this->get('/probe/things/showcell?name=Other.Sprocket::inprobe');
    }

    public function testElementInPluginCellTemplateResolvesInCellPlugin(): void
    {
        $this->get('/widgets/showcell?name=Probe.Gadget::elementinplugin');
        $this->assertResponseEquals('plugin:element/shared');
    }

    public function testElementInFallbackCellTemplateResolvesInCellPlugin(): void
    {
        $this->get('/widgets/showcell?name=Probe.Gadget::elementinapp');
        $this->assertResponseEquals('plugin:element/shared');
    }

    public function testElementInCellCalledFromOtherPluginTemplateResolvesInCellPlugin(): void
    {
        $this->get('/widgets/othershowcell?name=Probe.Gadget::elementinplugin');
        $this->assertResponseEquals('plugin:element/shared');
    }

    public function testElementInAppCellCalledFromPluginResolvesInApp(): void
    {
        $this->get('/probe/things/showcell?name=Lamp::elementinapp');
        $this->assertResponseEquals('app:element/shared');
    }

    public function testElementInNamedCellTemplateResolvesInCellPlugin(): void
    {
        $this->get('/widgets/cellnamedtemplate');
        $this->assertResponseEquals('plugin:element/shared');
    }

    public function testElementInPluginCellFallsBackToAppElement(): void
    {
        $this->get('/widgets/showcell?name=Probe.Gadget::elementappfallback');
        $this->assertResponseEquals('app:element/app_only');
    }

    public function testControllerHelperReachesItsTemplate(): void
    {
        $this->get('/widgets/helpertemplate');
        $this->assertResponseEquals('App\\View\\Helper\\MarkerHelper');
    }

    public function testControllerHelperReachesCellTemplate(): void
    {
        $this->get('/widgets/helpercell?name=Lamp::helper');
        $this->assertResponseEquals('App\\View\\Helper\\MarkerHelper');
    }

    public function testControllerHelperReachesElementInCellTemplate(): void
    {
        $this->get('/widgets/helpercell?name=Lamp::helperelement');
        $this->assertResponseEquals('App\\View\\Helper\\MarkerHelper');
    }

    public function testCellTemplateHasNoHelperItsCallerLacks(): void
    {
        $this->expectException(MissingHelperException::class);
        $this->expectExceptionMessage('AliasedHelper');
        $this->get('/widgets/showcell?name=Lamp::helper');
    }

    public function testCellRenderNameIsUnderscored(): void
    {
        $this->get('/widgets/cellrendercamel');
        $this->assertResponseEquals('app:cell/Lamp/view_all');
    }

    public function testCellWithoutActionRendersDisplayTemplate(): void
    {
        $this->get('/widgets/showcell?name=Lamp');
        $this->assertResponseEquals('app:cell/Lamp/display');
    }

    public function testCellInvokesAFrameworkMethodNamedAsItsAction(): void
    {
        $this->get('/widgets/showcell?name=Lamp::initialize');
        $this->assertResponseEquals('app:cell/Lamp/initialize');
    }

    public function testCellMethodNamedLikeAControllerMethodIsAnAction(): void
    {
        $this->get('/widgets/showcell?name=Lamp::redirect');
        $this->assertResponseEquals('app:cell/Lamp/redirect');
    }

    public function testFrameworkCellPublicMethodNames(): void
    {
        $names = [];
        foreach ((new \ReflectionClass(\Cake\View\Cell::class))->getMethods(\ReflectionMethod::IS_PUBLIC) as $method) {
            $names[] = $method->getName();
        }
        sort($names);

        $this->assertSame([
            '__construct', '__debugInfo', '__toString', 'createView', 'dispatchEvent', 'fetchModel',
            'fetchTable', 'getEventManager', 'getModelType', 'getTableLocator', 'initialize',
            'loadModel', 'modelFactory', 'render', 'set', 'setEventManager', 'setModelType',
            'setTableLocator', 'viewBuilder',
        ], $names);
    }

    public function testCellActionTemplateIsTheUnderscoredActionName(): void
    {
        $this->get('/widgets/showcell?name=Lamp::showAll');
        $this->assertResponseEquals('app:cell/Lamp/show_all');
    }

    public function testNestedCellTemplateIsUnderItsPath(): void
    {
        $this->get('/widgets/showcell?name=Admin/Shelf');
        $this->assertResponseEquals('app:cell/Admin/Shelf/display');
    }

    public function testCellWithMissingActionFails(): void
    {
        $this->expectException(BadMethodCallException::class);
        $this->expectExceptionMessage('nope');
        $this->get('/widgets/showcell?name=Lamp::nope');
    }

    public function testCellWithoutDisplayFailsWhenCalledBare(): void
    {
        $this->expectException(BadMethodCallException::class);
        $this->expectExceptionMessage('display');
        $this->get('/widgets/showcell?name=Framed');
    }

    public function testCellProtectedMethodIsAnAction(): void
    {
        $this->get('/widgets/showcell?name=Hooded::shaded');
        $this->assertResponseEquals('app:cell/Hooded/shaded');
    }

    public function testCellPrivateMethodIsAnAction(): void
    {
        $this->get('/widgets/showcell?name=Hooded::sealed');
        $this->assertResponseEquals('app:cell/Hooded/sealed');
    }

    public function testCellStaticMethodIsAnAction(): void
    {
        $this->get('/widgets/showcell?name=Hooded::fixed');
        $this->assertResponseEquals('app:cell/Hooded/fixed');
    }

    public function testCellActionInheritedFromParentCellIsReachable(): void
    {
        $this->get('/widgets/showcell?name=Sconce::own');
        $this->assertResponseEquals('app:cell/Sconce/own');
    }

    public function testCellDataKeyIsDroppedSoNeedsNoParameter(): void
    {
        $this->get('/widgets/showcell?name=Lamp&data[id]=42');
        $this->assertResponseEquals('app:cell/Lamp/display');
    }

    public function testCellPositionalDataNeedsNoParameter(): void
    {
        $this->get('/widgets/showcell?name=Lamp&data[]=42');
        $this->assertResponseEquals('app:cell/Lamp/display');
    }

    public function testCellDataKeyReachesFirstParameterByPosition(): void
    {
        $this->get('/widgets/showcell?name=Lamp::named&data[id]=42');
        $this->assertResponseEquals('id:42');
    }

    public function testCellDataKeyReachesVariadicParameterWithoutItsKey(): void
    {
        $this->get('/widgets/showcell?name=Lamp::variadic&data[id]=42');
        $this->assertResponseEquals('["42"]');
    }

    public function testSetTemplateInCellActionReplacesActionTemplate(): void
    {
        $this->get('/widgets/showcell?name=Lamp::chooses');
        $this->assertResponseEquals('app:cell/Lamp/chosen');
    }

    public function testRenderInCellMethodRendersTheNameUnderTheCellDirectory(): void
    {
        $this->get('/widgets/cellmethodrender');
        $this->assertResponseEquals('app:cell/Lamp/explicit');
    }

    public function testViewPropertyInCellActionDoesNotChangeItsTemplate(): void
    {
        $this->get('/widgets/showcell?name=Lamp::viewproperty');
        $this->assertResponseEquals('app:cell/Lamp/viewproperty');
    }

    public function testCellRenderNameWinsOverSetTemplateInAction(): void
    {
        $this->get('/widgets/cellrenderoverride');
        $this->assertResponseEquals('app:cell/Lamp/explicit');
    }

    public function testSetTemplatePathInCellActionMovesCellTemplate(): void
    {
        $this->get('/widgets/showcell?name=Lamp::moved');
        $this->assertResponseEquals('app:Gadgets/moved_cell');
    }

    public function testSetTemplatePathAloneInCellActionRendersActionTemplateUnderIt(): void
    {
        $this->get('/widgets/showcell?name=Lamp::pathOnly');
        $this->assertResponseEquals('app:Gadgets/path_only');
    }

    public function testSetTemplatePathAfterSetTemplateInCellActionStillApplies(): void
    {
        $this->get('/widgets/showcell?name=Lamp::pathAfter');
        $this->assertResponseEquals('app:Gadgets/moved_cell');
    }

    public function testSetTemplatePathWithUntakenSetTemplateInCellActionRendersActionTemplateUnderIt(): void
    {
        $this->get('/widgets/showcell?name=Lamp::pathConditional');
        $this->assertResponseEquals('app:Gadgets/path_conditional');
    }

    public function testThemedCellTemplateWinsOverAppCellTemplate(): void
    {
        $this->get('/widgets/themedcell');
        $this->assertResponseEquals('plugin:cell/Lamp/themed');
    }

    public function testCellBuilderSetTemplateOfMissingTemplateFails(): void
    {
        $this->expectException(MissingCellTemplateException::class);
        $this->expectExceptionMessage('nowhere');
        $this->get('/widgets/showcell?name=Lamp::buildermissing');
    }

    public function testPluginSetTemplateInCellActionIsUnderTheCellDirectoryInThePlugin(): void
    {
        $this->get('/widgets/showcell?name=Lamp::prefixed');
        $this->assertResponseEquals('plugin:cell/Lamp/view_all');
    }

    public function testPluginSetTemplateNameWithSlashInCellActionIsUnderTheCellDirectoryInThePlugin(): void
    {
        $this->get('/widgets/showcell?name=Lamp::prefixedsub');
        $this->assertResponseEquals('plugin:cell/Lamp/Sub/viewAll');
    }

    public function testThemedCellTemplateWinsOverPluginCellTemplate(): void
    {
        $this->get('/widgets/themedplugincell');
        $this->assertResponseEquals('theme:cell/Gadget/own');
    }

    public function testSetTemplateNameWithSlashInPluginCellActionIsUnderTheCellDirectory(): void
    {
        $this->get('/widgets/showcell?name=Probe.Gadget::sub');
        $this->assertResponseEquals('plugin:cell/Gadget/Sub/viewAll');
    }
}
