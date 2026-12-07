<?php
declare(strict_types=1);

namespace App\Test\TestCase;

use Acme\Vendored\Controller\Component\StampComponent as VendoredStampComponent;
use Acme\Vendored\View\Helper\StampHelper as VendoredStampHelper;
use App\Controller\Component\BadgeComponent as AppBadgeComponent;
use App\Controller\Component\Sub\NestedComponent as AppNestedComponent;
use App\Model\Table\WidgetsTable as AppWidgets;
use App\View\Helper\BadgeHelper as AppBadgeHelper;
use App\View\Helper\Sub\NestedHelper as AppNestedHelper;
use Cake\Controller\Component\FlashComponent;
use Cake\Controller\Controller;
use Cake\Controller\Exception\MissingComponentException;
use Cake\Http\ServerRequest;
use Cake\ORM\Table;
use Cake\ORM\TableRegistry;
use Cake\TestSuite\TestCase;
use Cake\View\Exception\MissingHelperException;
use Cake\View\Helper\HtmlHelper;
use Cake\View\View;
use Cake\View\ViewBuilder;
use Probe\Controller\Component\BadgeComponent as ProbeBadgeComponent;
use Probe\Model\Table\GadgetsTable as ProbeGadgets;
use Probe\Model\Table\WidgetsTable as ProbeWidgets;
use Probe\View\Helper\BadgeHelper as ProbeBadgeHelper;

/**
 * How the name in a string that configures a component, a helper or an association is read,
 * which completion of those strings depends on.
 */
class ConfiguredNameTest extends TestCase
{
    public function setUp(): void
    {
        parent::setUp();
        $this->loadPlugins(['Probe', 'Other', 'Acme/Vendored']);
        TableRegistry::getTableLocator()->clear();
    }

    private function controller()
    {
        return new Controller(new ServerRequest());
    }

    private function table()
    {
        return new Table(['alias' => 'Hosts', 'table' => 'hosts']);
    }

    public function testPluginComponentLoadsUnderShortAlias(): void
    {
        $controller = $this->controller();
        $component = $controller->loadComponent('Probe.Badge');
        $this->assertSame(ProbeBadgeComponent::class, get_class($component));
        $this->assertSame(['Badge'], $controller->components()->loaded());
    }

    public function testVendorPrefixedComponentMapsSlashesToNamespace(): void
    {
        $controller = $this->controller();
        $component = $controller->loadComponent('Acme/Vendored.Stamp');
        $this->assertSame(VendoredStampComponent::class, get_class($component));
        $this->assertSame(['Stamp'], $controller->components()->loaded());
    }

    public function testBareComponentNameLoadsAppComponent(): void
    {
        $this->assertSame(AppBadgeComponent::class, get_class($this->controller()->loadComponent('Badge')));
    }

    public function testBareComponentNameLoadsCoreComponent(): void
    {
        $this->assertSame(FlashComponent::class, get_class($this->controller()->loadComponent('Flash')));
    }

    public function testBareComponentNameDoesNotReachPlugin(): void
    {
        $this->expectException(MissingComponentException::class);
        $this->controller()->loadComponent('Gizmo');
    }

    public function testSlashInComponentNameSelectsSubNamespace(): void
    {
        $controller = $this->controller();
        $component = $controller->loadComponent('Sub/Nested');
        $this->assertSame(AppNestedComponent::class, get_class($component));
        $this->assertSame(['Sub/Nested'], $controller->components()->loaded());
    }

    public function testComponentClassNameOptionAcceptsPluginNotation(): void
    {
        $controller = $this->controller();
        $component = $controller->loadComponent('Mark', ['className' => 'Probe.Badge']);
        $this->assertSame(ProbeBadgeComponent::class, get_class($component));
        $this->assertSame(['Mark'], $controller->components()->loaded());
    }

    public function testPluginHelperLoadsUnderShortAlias(): void
    {
        $view = new View();
        $helper = $view->loadHelper('Probe.Badge');
        $this->assertSame(ProbeBadgeHelper::class, get_class($helper));
        $this->assertSame(['Badge'], $view->helpers()->loaded());
    }

    public function testVendorPrefixedHelperMapsSlashesToNamespace(): void
    {
        $view = new View();
        $helper = $view->loadHelper('Acme/Vendored.Stamp');
        $this->assertSame(VendoredStampHelper::class, get_class($helper));
        $this->assertSame(['Stamp'], $view->helpers()->loaded());
    }

    public function testBareHelperNameLoadsAppHelper(): void
    {
        $this->assertSame(AppBadgeHelper::class, get_class((new View())->loadHelper('Badge')));
    }

    public function testBareHelperNameLoadsCoreHelper(): void
    {
        $this->assertSame(HtmlHelper::class, get_class((new View())->loadHelper('Html')));
    }

    public function testBareHelperNameDoesNotReachPlugin(): void
    {
        $this->expectException(MissingHelperException::class);
        (new View())->loadHelper('Gizmo');
    }

    public function testSlashInHelperNameSelectsSubNamespace(): void
    {
        $view = new View();
        $helper = $view->loadHelper('Sub/Nested');
        $this->assertSame(AppNestedHelper::class, get_class($helper));
        $this->assertSame(['Sub/Nested'], $view->helpers()->loaded());
    }

    public function testHelperClassNameOptionAcceptsPluginNotation(): void
    {
        $view = new View();
        $helper = $view->loadHelper('Mark', ['className' => 'Probe.Badge']);
        $this->assertSame(ProbeBadgeHelper::class, get_class($helper));
        $this->assertSame(['Mark'], $view->helpers()->loaded());
    }

    public function testViewBuilderHelpersReadNamesAndClassNames(): void
    {
        $view = (new ViewBuilder())
            ->addHelpers(['Probe.Badge', 'Mark' => ['className' => 'Acme/Vendored.Stamp']])
            ->build();
        $this->assertSame(ProbeBadgeHelper::class, get_class($view->Badge));
        $this->assertSame(VendoredStampHelper::class, get_class($view->Mark));
    }

    public function testPluginAssociationTargetsPluginTable(): void
    {
        $association = $this->table()->belongsTo('Probe.Widgets');
        $this->assertSame('Widgets', $association->getName());
        $this->assertSame(ProbeWidgets::class, get_class($association->getTarget()));
    }

    public function testBareAssociationTargetsAppTable(): void
    {
        $association = $this->table()->belongsTo('Widgets');
        $this->assertSame(AppWidgets::class, get_class($association->getTarget()));
    }

    public function testBareAssociationDoesNotReachPluginTable(): void
    {
        $association = $this->table()->belongsTo('Gadgets');
        $this->assertSame(Table::class, get_class($association->getTarget()));
    }

    public function testAssociationClassNameAcceptsPluginNotation(): void
    {
        $association = $this->table()->hasMany('Owners', ['className' => 'Probe.Widgets']);
        $this->assertSame('Owners', $association->getName());
        $this->assertSame(ProbeWidgets::class, get_class($association->getTarget()));
        $this->assertSame('Owners', $association->getTarget()->getAlias());
    }

    public function testAddAssociationsReadsNamesAndClassNames(): void
    {
        $table = $this->table();
        $table->addAssociations([
            'belongsTo' => ['Probe.Widgets'],
            'hasMany' => ['Owners' => ['className' => 'Probe.Gadgets']],
        ]);
        $this->assertSame(ProbeWidgets::class, get_class($table->associations()->get('Widgets')->getTarget()));
        $this->assertSame(ProbeGadgets::class, get_class($table->associations()->get('Owners')->getTarget()));
    }

    public function testLoadModelAcceptsPluginNotation(): void
    {
        $this->deprecated(function (): void {
            $controller = $this->controller();
            $table = $controller->loadModel('Probe.Widgets');
            $this->assertSame(ProbeWidgets::class, get_class($table));
            $this->assertSame($table, $controller->Widgets);
        });
    }

    public function testBareLoadModelDoesNotReachPluginTable(): void
    {
        $this->deprecated(function (): void {
            $this->assertSame(Table::class, get_class($this->controller()->loadModel('Gadgets')));
        });
    }
}
