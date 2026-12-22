<?php
declare(strict_types=1);

namespace App\Test\TestCase;

use App\Application;
use Cake\Core\BasePlugin;
use Cake\Core\Configure;
use Cake\Core\Exception\MissingPluginException;
use Cake\Core\Plugin;
use Cake\Core\PluginCollection;
use Cake\TestSuite\IntegrationTestTrait;
use Cake\TestSuite\TestCase;
use Cake\View\Exception\MissingTemplateException;

/**
 * Template resolution, which view navigation and view file creation depend on.
 */
class TemplateResolutionTest extends TestCase
{
    use IntegrationTestTrait;

    public function setUp(): void
    {
        parent::setUp();
        $this->disableErrorHandlerMiddleware();
    }

    public function testPluginControllerRendersImplicitTemplateFromPlugin(): void
    {
        $this->get('/probe/things/index');
        $this->assertResponseEquals('plugin:Things/index');
    }

    public function testPluginControllerRendersUnprefixedTemplateFromPlugin(): void
    {
        $this->get('/probe/things/other');
        $this->assertResponseEquals('plugin:Things/other');
    }

    public function testPluginControllerFallsBackToAppTemplate(): void
    {
        $this->get('/probe/things/appfallback');
        $this->assertResponseEquals('app:Things/appfallback');
    }

    public function testAppOverrideWinsOverPluginTemplate(): void
    {
        $this->get('/probe/things/overridden');
        $this->assertResponseEquals('override:Things/overridden');
    }

    public function testAppControllerDoesNotReachPluginTemplateUnprefixed(): void
    {
        $this->expectException(MissingTemplateException::class);
        $this->expectExceptionMessage('only_in_plugin');
        $this->get('/widgets/unprefixed');
    }

    public function testThemeTemplateWinsOverAppTemplate(): void
    {
        $this->get('/widgets/themedtemplate');
        $this->assertResponseEquals('theme:Widgets/themedtemplate');
    }

    public function testThemeFallsBackToAppTemplate(): void
    {
        $this->get('/widgets/themedapptemplate');
        $this->assertResponseEquals('app:Widgets/themedapptemplate');
    }

    public function testThemeTemplateWinsOverPluginControllerTemplate(): void
    {
        $this->get('/probe/things/themedtemplate');
        $this->assertResponseEquals('theme:Things/themedtemplate');
    }

    public function testThemeOverrideOfPluginWinsOverThemeTemplate(): void
    {
        $this->get('/probe/things/themedoverride');
        $this->assertResponseEquals('themeoverride:Things/themedoverride');
    }

    public function testThemeThatIsNotALoadedPluginIsFoundInThePluginsDirectory(): void
    {
        try {
            $this->get('/widgets/unloadedtheme');
        } finally {
            Plugin::getCollection()->remove('Unloaded');
        }
        $this->assertResponseEquals('unloaded:Widgets/unloadedtheme');
    }

    public function testThemeWithNoPluginDirectoryFails(): void
    {
        $this->expectException(MissingPluginException::class);
        $this->get('/widgets/nowheretheme');
    }

    public function testSecondAppTemplatesPathIsLookedIn(): void
    {
        $this->getWithSecondTemplatesPath('/widgets/secondpath');
        $this->assertResponseEquals('second:Widgets/secondpath');
    }

    public function testFirstAppTemplatesPathWinsOverTheSecond(): void
    {
        $this->getWithSecondTemplatesPath('/widgets/bothpaths');
        $this->assertResponseEquals('app:Widgets/bothpaths');
    }

    public function testTemplatesDirectoryOfTheOtherKindIsNotLookedIn(): void
    {
        $this->expectException(MissingTemplateException::class);
        $this->expectExceptionMessage('otherkindonly');
        $this->get('/widgets/otherkindonly');
    }

    private function getWithSecondTemplatesPath(string $url): void
    {
        $paths = Configure::read('App.paths.templates');
        Configure::write('App.paths.templates', array_merge($paths, [ROOT . '/alt_templates/']));
        try {
            $this->get($url);
        } finally {
            Configure::write('App.paths.templates', $paths);
        }
    }

    public function testAppControllerRendersPrefixedPluginTemplate(): void
    {
        $this->get('/widgets/prefixed');
        $this->assertResponseEquals('plugin:Widgets/only_in_plugin');
    }

    public function testRoutingPrefixResolvesToPrefixTemplate(): void
    {
        $this->get('/admin/widgets/index');
        $this->assertResponseEquals('app:Admin/Widgets/index');
    }

    public function testPrefixedRenderFallsBackToAppTemplate(): void
    {
        $this->get('/widgets/prefixedfallback');
        $this->assertResponseEquals('app:Widgets/app_only');
    }

    public function testAppOverrideWinsForPrefixedRender(): void
    {
        $this->get('/widgets/prefixedoverride');
        $this->assertResponseEquals('override:Widgets/overridden_widget');
    }

    public function testPluginControllerRendersOtherPluginTemplate(): void
    {
        $this->get('/probe/things/crossplugin');
        $this->assertResponseEquals('other:Things/in_other');
    }

    public function testRenderOfOtherPluginFallsBackToAppTemplate(): void
    {
        $this->get('/probe/things/crossfallback');
        $this->assertResponseEquals('app:Things/in_app');
    }

    public function testRenderOfOtherPluginDoesNotFallBackToCallingPlugin(): void
    {
        $this->expectException(MissingTemplateException::class);
        $this->expectExceptionMessage('in_probe');
        $this->get('/probe/things/crossnotcaller');
    }

    public function testAppOverrideWinsForRenderOfOtherPlugin(): void
    {
        $this->get('/probe/things/crossoverride');
        $this->assertResponseEquals('override:Things/overridden_other');
    }

    public function testLayoutNamedFromTemplateWraps(): void
    {
        $this->get('/widgets/templatelayout');
        $this->assertResponseEquals('layout:app:Widgets/templatelayout');
    }

    public function testCamelCaseActionRendersImplicitTemplate(): void
    {
        $this->get('/widgets/view-all');
        $this->assertResponseEquals('app:Widgets/view_all');
    }

    public function testCamelCaseRenderNameRendersUnderscoredTemplate(): void
    {
        $this->get('/widgets/rendercamel');
        $this->assertResponseEquals('app:Widgets/view_all');
    }

    public function testRenderNameWithSlashIsNotUnderscored(): void
    {
        $this->get('/widgets/rendersub');
        $this->assertResponseEquals('app:Widgets/Sub/viewAll');
    }

    public function testBuilderSetTemplateNameIsUnderscored(): void
    {
        $this->get('/widgets/buildercamel');
        $this->assertResponseEquals('app:Widgets/view_all');
    }

    public function testBuilderSetTemplateNameWithSlashIsUnderControllerDirectory(): void
    {
        $this->get('/widgets/buildersub');
        $this->assertResponseEquals('app:Widgets/Sub/viewAll');
    }

    public function testBuilderSetTemplateAfterSetTemplatePathIsUnderscored(): void
    {
        $this->get('/widgets/builderpathcamel');
        $this->assertResponseEquals('app:Gadgets/view_all');
    }

    public function testBuilderSetTemplatePathAloneRendersActionTemplateUnderIt(): void
    {
        $this->get('/widgets/builder-path-only');
        $this->assertResponseEquals('app:Gadgets/builder_path_only');
    }

    public function testBuilderSetTemplatePathAfterSetTemplateStillApplies(): void
    {
        $this->get('/widgets/builderpathafter');
        $this->assertResponseEquals('app:Gadgets/view_all');
    }

    public function testRenderNameAfterSetTemplatePathIsUnderThatPath(): void
    {
        $this->get('/widgets/renderafterpath');
        $this->assertResponseEquals('app:Gadgets/view_all');
    }

    public function testRenderNameWithSlashAfterSetTemplatePathIsUnderThatPath(): void
    {
        $this->get('/widgets/rendersubafterpath');
        $this->assertResponseEquals('app:Gadgets/Sub/viewAll');
    }

    public function testBuilderPluginSetTemplateAfterSetTemplatePathIsUnderThatPathInThePlugin(): void
    {
        $this->get('/widgets/builderpluginpath');
        $this->assertResponseEquals('plugin:Gadgets/view_all');
    }

    public function testBuilderSetTemplateWithUntakenSetTemplatePathRendersUnderControllerDirectory(): void
    {
        $this->get('/widgets/builderuntakenpath');
        $this->assertResponseEquals('app:Widgets/view_all');
    }

    public function testSetTemplatePathAfterRenderDoesNotApplyToIt(): void
    {
        $this->get('/widgets/renderbeforepath');
        $this->assertResponseEquals('app:Widgets/view_all');
    }

    public function testSetTemplateAfterTwoSetTemplatePathsRendersUnderTheLast(): void
    {
        $this->get('/widgets/renderbetweenpaths');
        $this->assertResponseEquals('app:Trinkets/view_all');
    }

    public function testRenderBetweenTwoSetTemplatePathsRendersUnderTheFirst(): void
    {
        $this->get('/widgets/renderbetweenpaths?quick=1');
        $this->assertResponseEquals('app:Gadgets/view_all');
    }

    public function testLaterSetTemplateReplacesAnEarlierOne(): void
    {
        $this->get('/widgets/buildertwotemplates');
        $this->assertResponseEquals('app:Widgets/view_all');
    }

    public function testLaterChainedSetTemplateReplacesAnEarlierOne(): void
    {
        $this->get('/widgets/buildertwotemplateschained');
        $this->assertResponseEquals('app:Widgets/view_all');
    }

    public function testReplacedSetTemplatePathIsNotLookedIn(): void
    {
        $this->expectException(MissingTemplateException::class);
        $this->expectExceptionMessage('view_all');
        $this->get('/widgets/builderpathreplaced');
    }

    public function testBuilderSetTemplatePathWithUntakenSetTemplateRendersActionTemplateUnderIt(): void
    {
        $this->get('/widgets/builder-path-conditional');
        $this->assertResponseEquals('app:Gadgets/builder_path_conditional');
    }

    public function testPluginLoadedWithExplicitPathRendersItsTemplate(): void
    {
        $this->get('/pathed/trinkets/index');
        $this->assertResponseEquals('pathed:Trinkets/index');
    }

    public function testPluginInsideAnotherPluginsVendorDirectoryIsNotFound(): void
    {
        $this->expectException(MissingPluginException::class);
        (new Application(CONFIG))->addPlugin('Acme/Nested');
    }

    public function testComposerInstalledPluginIsFoundUnderTheComposerJsonDirectory(): void
    {
        $this->assertFileExists(ROOT . DS . 'composer.json');
        $this->assertSame(
            ROOT . DS . 'vendor' . DS . 'acme' . DS . 'installed' . DS,
            (new PluginCollection())->findPath('Acme/Installed')
        );
        $this->assertStringContainsString(
            "\$baseDir . '/vendor/acme/installed/'",
            file_get_contents(ROOT . DS . 'vendor' . DS . 'cakephp-plugins.php')
        );
    }

    public function testPluginsDirectoryPluginIsFoundByNameWithoutAManifestEntry(): void
    {
        Configure::write('plugins', []);
        $this->assertSame(
            ROOT . DS . 'plugins' . DS . 'Probe' . DS,
            (new PluginCollection())->findPath('Probe')
        );
    }

    public function testPrefixOfUnloadedPluginIsPartOfTemplateName(): void
    {
        $this->get('/widgets/unloadedprefix');
        $this->assertResponseEquals('app:Widgets/unloaded.view_all');
    }

    public function testPluginPrefixInAnotherCaseIsPartOfTemplateName(): void
    {
        $this->get('/widgets/othercaseprefix');
        $this->assertResponseEquals('app:Widgets/probe.only_in_plugin');
    }

    public function testPluginRenderNameWithSlashIsUnderThePluginTemplatesRoot(): void
    {
        $this->get('/widgets/pluginsub');
        $this->assertResponseEquals('plugin:Sub/viewAll');
    }

    public function testPrefixOfUnloadedPluginAfterSetTemplatePathIsUnderThatPath(): void
    {
        $this->get('/widgets/unloadedprefixafterpath');
        $this->assertResponseEquals('app:Gadgets/unloaded.view_all');
    }

    public function testLowerCasePluginNameIsAPrefix(): void
    {
        Plugin::getCollection()->add(new BasePlugin([
            'name' => 'lower',
            'path' => ROOT . DS . 'packages' . DS . 'lower' . DS,
        ]));
        try {
            $this->get('/widgets/lowerprefix');
        } finally {
            Plugin::getCollection()->remove('lower');
        }
        $this->assertResponseEquals('lower:Widgets/only_in_lower');
    }

    public function testBuilderSetTemplateOfMissingTemplateFails(): void
    {
        $this->expectException(MissingTemplateException::class);
        $this->expectExceptionMessage('nowhere');
        $this->get('/widgets/buildermissing');
    }

    public function testRenderInInheritedActionUsesSubclassDirectory(): void
    {
        $this->get('/routed/renderedbybase');
        $this->assertResponseEquals('app:Routed/from_base');
    }

    public function testTemplateUnderSubDirIsFoundInTheSubdirectory(): void
    {
        $this->get('/widgets/subdirtemplate');
        $this->assertResponseEquals('app:Widgets/json/sub_dir_target');
    }

    public function testBuilderSetTemplateUnderSubDirIsFoundInTheSubdirectory(): void
    {
        $this->get('/widgets/subdirbuilder');
        $this->assertResponseEquals('app:Widgets/json/sub_dir_target');
    }

    public function testPluginRenderNameWithSlashFallsBackToTheAppTemplatesRoot(): void
    {
        $this->get('/widgets/pluginsubinapp');
        $this->assertResponseEquals('app:Sub/inApp');
    }

    public function testPluginRenderNameWithLeadingSlashIsUnderThePluginTemplatesRoot(): void
    {
        $this->get('/widgets/pluginabsolute');
        $this->assertResponseEquals('plugin:Sub/viewAll');
    }

    public function testPluginRenderUnderSubDirIsFoundInTheSubdirectoryInThePlugin(): void
    {
        $this->get('/widgets/pluginsubdir');
        $this->assertResponseEquals('plugin:Widgets/json/sub_dir_target');
    }

    public function testPluginRenderNameWithSlashUnderSubDir(): void
    {
        $this->get('/widgets/pluginsubundersubdir');
        $this->assertResponseEquals('plugin:json/Sub/viewAll');
    }

    public function testPluginRenderNameWithLeadingSlashUnderSubDir(): void
    {
        $this->get('/widgets/pluginabsoluteundersubdir');
        $this->assertResponseEquals('plugin:Sub/viewAll');
    }

    public function testThemeTemplateWinsForPrefixedRender(): void
    {
        $this->get('/widgets/themedprefixed');
        $this->assertResponseEquals('theme:Widgets/themed_target');
    }

    public function testThemeOverrideOfPluginWinsOverThemeTemplateForPrefixedRender(): void
    {
        $this->get('/widgets/themedprefixedoverride');
        $this->assertResponseEquals('themeoverride:Widgets/themed_override');
    }

    public function testPluginControllerRenderNameWithSlashIsUnderThePluginTemplatesRoot(): void
    {
        $this->get('/probe/things/rendersub');
        $this->assertResponseEquals('plugin:Sub/viewAll');
    }

    public function testPluginRenderNameWithSlashUnderRoutingPrefix(): void
    {
        $this->get('/admin/widgets/pluginsub');
        $this->assertResponseEquals('plugin:Admin/Widgets/Sub/viewAll');
    }

    public function testBuilderPluginSetTemplateNameWithSlashIsUnderThePluginTemplatesRoot(): void
    {
        $this->get('/widgets/builderpluginsub');
        $this->assertResponseEquals('plugin:Sub/viewAll');
    }

    public function testPluginRenderNameWithSlashAfterSetTemplatePathIsUnderThatPathInThePlugin(): void
    {
        $this->get('/widgets/pluginsubafterpath');
        $this->assertResponseEquals('plugin:Gadgets/Sub/viewAll');
    }

    public function testPluginRenderNameWithSlashAfterSetTemplatePathOfTheControllerNameIsUnderThePluginTemplatesRoot(): void
    {
        $this->get('/widgets/pluginsubafterownpath');
        $this->assertResponseEquals('plugin:Sub/viewAll');
    }

    public function testPluginRenderUnderRoutingPrefixIsUnderThePrefixedPathInThePlugin(): void
    {
        $this->get('/admin/widgets/plugincamel');
        $this->assertResponseEquals('plugin:Admin/Widgets/view_all');
    }

    public function testPluginRenderNameWithSlashAfterSetTemplatePathOfTheControllerNameWithATrailingSlashIsUnderThatPathInThePlugin(): void
    {
        $this->get('/widgets/pluginsubafterslashedpath');
        $this->assertResponseEquals('plugin:Widgets/Sub/viewAll');
    }

    public function testPluginControllerRenderNameWithSlashFallsBackToTheAppTemplatesRoot(): void
    {
        $this->get('/probe/things/rendersubinapp');
        $this->assertResponseEquals('app:Sub/inApp');
    }

    public function testAppOverrideWinsForPluginControllerRenderNameWithSlash(): void
    {
        $this->get('/probe/things/rendersuboverridden');
        $this->assertResponseEquals('override:Sub/overridden');
    }

    public function testPluginControllerRenderNameWithSlashUnderSubDir(): void
    {
        $this->get('/probe/things/rendersubundersubdir');
        $this->assertResponseEquals('plugin:json/Sub/viewAll');
    }

    public function testPluginControllerRenderNameWithSlashAfterSetTemplatePathIsUnderThatPathInThePlugin(): void
    {
        $this->get('/probe/things/rendersubafterpath');
        $this->assertResponseEquals('plugin:Gadgets/Sub/viewAll');
    }

    public function testBuilderSetTemplateNameWithSlashInPluginControllerIsUnderThePluginTemplatesRoot(): void
    {
        $this->get('/probe/things/buildersub');
        $this->assertResponseEquals('plugin:Sub/viewAll');
    }

    public function testPluginControllerRenderNameWithSlashUnderRoutingPrefix(): void
    {
        $this->get('/probe/admin/things/rendersub');
        $this->assertResponseEquals('plugin:Admin/Things/Sub/viewAll');
    }

    public function testViewPathAssignmentHasNoEffect(): void
    {
        $this->get('/widgets/viewpathassigned');
        $this->assertResponseEquals('app:Widgets/view_all');
    }

    public function testRenderNameWithSlashUnderSubDir(): void
    {
        $this->get('/widgets/rendersubundersubdir');
        $this->assertResponseEquals('app:Widgets/json/Sub/viewAll');
    }

    public function testRenderNameWithSlashAfterSetTemplatePathUnderSubDir(): void
    {
        $this->get('/widgets/rendersubafterpathundersubdir');
        $this->assertResponseEquals('app:Gadgets/json/Sub/viewAll');
    }

    public function testRenderNameWithLeadingSlashUnderSubDir(): void
    {
        $this->get('/widgets/absoluteundersubdir');
        $this->assertResponseEquals('app:Shared/other');
    }

    public function testPluginRenderNameWithSlashAfterSetTemplatePathUnderSubDir(): void
    {
        $this->get('/widgets/pluginsubafterpathundersubdir');
        $this->assertResponseEquals('plugin:Gadgets/json/Sub/viewAll');
    }

    public function testPluginControllerRenderNameWithSlashAfterSetTemplatePathUnderSubDir(): void
    {
        $this->get('/probe/things/rendersubafterpathundersubdir');
        $this->assertResponseEquals('plugin:Gadgets/json/Sub/viewAll');
    }

    public function testRenderNameWithParentDirectoryRendersTheSiblingDirectoryTemplate(): void
    {
        $this->get('/widgets/renderparent');
        $this->assertResponseEquals('app:Gadgets/view_all');
    }

    public function testBuilderSetTemplateNameWithParentDirectoryRendersTheSiblingDirectoryTemplate(): void
    {
        $this->get('/widgets/builderparent');
        $this->assertResponseEquals('app:Gadgets/view_all');
    }

    public function testRenderNameWithParentDirectoryAfterNestedTemplatePath(): void
    {
        $this->get('/widgets/renderparentafternestedpath');
        $this->assertResponseEquals('app:Gadgets/view_all');
    }

    public function testRenderNameWithParentDirectoryThroughAMissingDirectoryFails(): void
    {
        $this->expectException(MissingTemplateException::class);
        $this->expectExceptionMessage('view_all');
        $this->get('/widgets/renderparentthroughmissingdirectory');
    }

    public function testRenderNameLeavingTheTemplatesDirectory(): void
    {
        $this->expectException(\InvalidArgumentException::class);
        $this->expectExceptionMessage('not within any view template path');
        $this->get('/widgets/renderoutsidetemplates');
    }

    public function testRenderNameWithCurrentDirectory(): void
    {
        $this->get('/widgets/rendercurrentdirectory');
        $this->assertResponseEquals('app:Widgets/view_all');
    }

    public function testRenderNameWithDoubleSlash(): void
    {
        $this->get('/widgets/renderdoubleslash');
        $this->assertResponseEquals('app:Widgets/Sub/viewAll');
    }
}
