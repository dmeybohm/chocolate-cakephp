<?php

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

    public function setUp()
    {
        parent::setUp();
        $this->disableErrorHandlerMiddleware();
        $this->useHttpServer(true);
    }

    public function testPluginControllerRendersImplicitTemplateFromPlugin()
    {
        $this->get('/probe/things/index');
        $this->assertResponseEquals('plugin:Things/index');
    }

    public function testPluginControllerRendersUnprefixedTemplateFromPlugin()
    {
        $this->get('/probe/things/other');
        $this->assertResponseEquals('plugin:Things/other');
    }

    public function testPluginControllerFallsBackToAppTemplate()
    {
        $this->get('/probe/things/appfallback');
        $this->assertResponseEquals('app:Things/appfallback');
    }

    public function testAppOverrideWinsOverPluginTemplate()
    {
        $this->get('/probe/things/overridden');
        $this->assertResponseEquals('override:Things/overridden');
    }

    public function testAppControllerDoesNotReachPluginTemplateUnprefixed()
    {
        $this->expectException(MissingTemplateException::class);
        $this->expectExceptionMessage('only_in_plugin');
        $this->get('/widgets/unprefixed');
    }

    public function testThemeTemplateWinsOverAppTemplate()
    {
        $this->get('/widgets/themedtemplate');
        $this->assertResponseEquals('theme:Widgets/themedtemplate');
    }

    public function testThemeFallsBackToAppTemplate()
    {
        $this->get('/widgets/themedapptemplate');
        $this->assertResponseEquals('app:Widgets/themedapptemplate');
    }

    public function testThemeTemplateWinsOverPluginControllerTemplate()
    {
        $this->get('/probe/things/themedtemplate');
        $this->assertResponseEquals('theme:Things/themedtemplate');
    }

    public function testThemeOverrideOfPluginWinsOverThemeTemplate()
    {
        $this->get('/probe/things/themedoverride');
        $this->assertResponseEquals('themeoverride:Things/themedoverride');
    }

    public function testThemeThatIsNotALoadedPluginFails()
    {
        $this->expectException(MissingPluginException::class);
        $this->get('/widgets/unloadedtheme');
    }

    public function testThemeWithNoPluginDirectoryFails()
    {
        $this->expectException(MissingPluginException::class);
        $this->get('/widgets/nowheretheme');
    }

    public function testSecondAppTemplatesPathIsLookedIn()
    {
        $this->getWithSecondTemplatesPath('/widgets/secondpath');
        $this->assertResponseEquals('second:Widgets/secondpath');
    }

    public function testFirstAppTemplatesPathWinsOverTheSecond()
    {
        $this->getWithSecondTemplatesPath('/widgets/bothpaths');
        $this->assertResponseEquals('app:Widgets/bothpaths');
    }

    public function testTemplatesDirectoryOfTheOtherKindIsNotLookedIn()
    {
        $this->expectException(MissingTemplateException::class);
        $this->expectExceptionMessage('otherkindonly');
        $this->get('/widgets/otherkindonly');
    }

    private function getWithSecondTemplatesPath($url)
    {
        $paths = Configure::read('App.paths.templates');
        Configure::write('App.paths.templates', array_merge($paths, [ROOT . '/alt_templates/']));
        try {
            $this->get($url);
        } finally {
            Configure::write('App.paths.templates', $paths);
        }
    }

    public function testAppControllerRendersPrefixedPluginTemplate()
    {
        $this->get('/widgets/prefixed');
        $this->assertResponseEquals('plugin:Widgets/only_in_plugin');
    }

    public function testRoutingPrefixResolvesToPrefixTemplate()
    {
        $this->get('/admin/widgets/index');
        $this->assertResponseEquals('app:Admin/Widgets/index');
    }

    public function testPrefixedRenderFallsBackToAppTemplate()
    {
        $this->get('/widgets/prefixedfallback');
        $this->assertResponseEquals('app:Widgets/app_only');
    }

    public function testAppOverrideWinsForPrefixedRender()
    {
        $this->get('/widgets/prefixedoverride');
        $this->assertResponseEquals('override:Widgets/overridden_widget');
    }

    public function testPluginControllerRendersOtherPluginTemplate()
    {
        $this->get('/probe/things/crossplugin');
        $this->assertResponseEquals('other:Things/in_other');
    }

    public function testRenderOfOtherPluginFallsBackToAppTemplate()
    {
        $this->get('/probe/things/crossfallback');
        $this->assertResponseEquals('app:Things/in_app');
    }

    public function testRenderOfOtherPluginDoesNotFallBackToCallingPlugin()
    {
        $this->expectException(MissingTemplateException::class);
        $this->expectExceptionMessage('in_probe');
        $this->get('/probe/things/crossnotcaller');
    }

    public function testAppOverrideWinsForRenderOfOtherPlugin()
    {
        $this->get('/probe/things/crossoverride');
        $this->assertResponseEquals('override:Things/overridden_other');
    }

    public function testLayoutNamedFromTemplateWraps()
    {
        $this->get('/widgets/templatelayout');
        $this->assertResponseEquals('layout:app:Widgets/templatelayout');
    }

    public function testCamelCaseActionRendersImplicitTemplate()
    {
        $this->get('/widgets/view-all');
        $this->assertResponseEquals('app:Widgets/view_all');
    }

    public function testCamelCaseRenderNameRendersUnderscoredTemplate()
    {
        $this->get('/widgets/rendercamel');
        $this->assertResponseEquals('app:Widgets/view_all');
    }

    public function testRenderNameWithSlashIsNotUnderscored()
    {
        $this->get('/widgets/rendersub');
        $this->assertResponseEquals('app:Widgets/Sub/viewAll');
    }

    public function testBuilderSetTemplateNameIsUnderscored()
    {
        $this->get('/widgets/buildercamel');
        $this->assertResponseEquals('app:Widgets/view_all');
    }

    public function testBuilderSetTemplateNameWithSlashIsUnderControllerDirectory()
    {
        $this->get('/widgets/buildersub');
        $this->assertResponseEquals('app:Widgets/Sub/viewAll');
    }

    public function testBuilderSetTemplateAfterSetTemplatePathIsUnderscored()
    {
        $this->get('/widgets/builderpathcamel');
        $this->assertResponseEquals('app:Gadgets/view_all');
    }

    public function testBuilderSetTemplatePathAloneRendersActionTemplateUnderIt()
    {
        $this->get('/widgets/builder-path-only');
        $this->assertResponseEquals('app:Gadgets/builder_path_only');
    }

    public function testBuilderSetTemplatePathAfterSetTemplateStillApplies()
    {
        $this->get('/widgets/builderpathafter');
        $this->assertResponseEquals('app:Gadgets/view_all');
    }

    public function testRenderNameAfterSetTemplatePathIsUnderThatPath()
    {
        $this->get('/widgets/renderafterpath');
        $this->assertResponseEquals('app:Gadgets/view_all');
    }

    public function testRenderNameWithSlashAfterSetTemplatePathIsUnderThatPath()
    {
        $this->get('/widgets/rendersubafterpath');
        $this->assertResponseEquals('app:Gadgets/Sub/viewAll');
    }

    public function testBuilderPluginSetTemplateAfterSetTemplatePathIsUnderThatPathInThePlugin()
    {
        $this->get('/widgets/builderpluginpath');
        $this->assertResponseEquals('plugin:Gadgets/view_all');
    }

    public function testBuilderSetTemplateWithUntakenSetTemplatePathRendersUnderControllerDirectory()
    {
        $this->get('/widgets/builderuntakenpath');
        $this->assertResponseEquals('app:Widgets/view_all');
    }

    public function testSetTemplatePathAfterRenderDoesNotApplyToIt()
    {
        $this->get('/widgets/renderbeforepath');
        $this->assertResponseEquals('app:Widgets/view_all');
    }

    public function testSetTemplateAfterTwoSetTemplatePathsRendersUnderTheLast()
    {
        $this->get('/widgets/renderbetweenpaths');
        $this->assertResponseEquals('app:Trinkets/view_all');
    }

    public function testRenderBetweenTwoSetTemplatePathsRendersUnderTheFirst()
    {
        $this->get('/widgets/renderbetweenpaths?quick=1');
        $this->assertResponseEquals('app:Gadgets/view_all');
    }

    public function testLaterSetTemplateReplacesAnEarlierOne()
    {
        $this->get('/widgets/buildertwotemplates');
        $this->assertResponseEquals('app:Widgets/view_all');
    }

    public function testLaterChainedSetTemplateReplacesAnEarlierOne()
    {
        $this->get('/widgets/buildertwotemplateschained');
        $this->assertResponseEquals('app:Widgets/view_all');
    }

    public function testReplacedSetTemplatePathIsNotLookedIn()
    {
        $this->expectException(MissingTemplateException::class);
        $this->expectExceptionMessage('view_all');
        $this->get('/widgets/builderpathreplaced');
    }

    public function testBuilderSetTemplatePathWithUntakenSetTemplateRendersActionTemplateUnderIt()
    {
        $this->get('/widgets/builder-path-conditional');
        $this->assertResponseEquals('app:Gadgets/builder_path_conditional');
    }

    public function testPluginLoadedWithExplicitPathRendersItsTemplate()
    {
        $this->get('/pathed/trinkets/index');
        $this->assertResponseEquals('pathed:Trinkets/index');
    }

    public function testPluginInsideAnotherPluginsVendorDirectoryIsNotFound()
    {
        $this->expectException(MissingPluginException::class);
        (new Application(CONFIG))->addPlugin('Acme/Nested');
    }

    public function testComposerInstalledPluginIsFoundUnderTheComposerJsonDirectory()
    {
        $this->assertFileExists(ROOT . DS . 'composer.json');
        $this->assertSame(
            ROOT . DS . 'vendor' . DS . 'acme' . DS . 'installed' . DS,
            (new PluginCollection())->findPath('Acme/Installed')
        );
        $this->assertContains(
            "\$baseDir . '/vendor/acme/installed/'",
            file_get_contents(ROOT . DS . 'vendor' . DS . 'cakephp-plugins.php')
        );
    }

    public function testPluginsDirectoryPluginIsFoundByNameWithoutAManifestEntry()
    {
        Configure::write('plugins', []);
        $this->assertSame(
            ROOT . DS . 'plugins' . DS . 'Probe' . DS,
            (new PluginCollection())->findPath('Probe')
        );
    }

    public function testPrefixOfUnloadedPluginIsPartOfTemplateName()
    {
        $this->get('/widgets/unloadedprefix');
        $this->assertResponseEquals('app:Widgets/unloaded.view_all');
    }

    public function testPluginPrefixInAnotherCaseIsPartOfTemplateName()
    {
        $this->get('/widgets/othercaseprefix');
        $this->assertResponseEquals('app:Widgets/probe.only_in_plugin');
    }

    public function testPluginRenderNameWithSlashIsUnderThePluginTemplatesRoot()
    {
        $this->get('/widgets/pluginsub');
        $this->assertResponseEquals('plugin:Sub/viewAll');
    }

    public function testPrefixOfUnloadedPluginAfterSetTemplatePathIsUnderThatPath()
    {
        $this->get('/widgets/unloadedprefixafterpath');
        $this->assertResponseEquals('app:Gadgets/unloaded.view_all');
    }

    public function testLowerCasePluginNameIsAPrefix()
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

    public function testBuilderSetTemplateOfMissingTemplateFails()
    {
        $this->expectException(MissingTemplateException::class);
        $this->expectExceptionMessage('nowhere');
        $this->get('/widgets/buildermissing');
    }

    public function testRenderInInheritedActionUsesSubclassDirectory()
    {
        $this->get('/routed/renderedbybase');
        $this->assertResponseEquals('app:Routed/from_base');
    }

    public function testTemplateUnderSubDirIsFoundInTheSubdirectory()
    {
        $this->get('/widgets/subdirtemplate');
        $this->assertResponseEquals('app:Widgets/json/sub_dir_target');
    }

    public function testBuilderSetTemplateUnderSubDirIsFoundInTheSubdirectory()
    {
        $this->get('/widgets/subdirbuilder');
        $this->assertResponseEquals('app:Widgets/json/sub_dir_target');
    }

    public function testPluginRenderNameWithSlashFallsBackToTheAppTemplatesRoot()
    {
        $this->get('/widgets/pluginsubinapp');
        $this->assertResponseEquals('app:Sub/inApp');
    }

    public function testPluginRenderNameWithLeadingSlashIsUnderThePluginTemplatesRoot()
    {
        $this->get('/widgets/pluginabsolute');
        $this->assertResponseEquals('plugin:Sub/viewAll');
    }

    public function testPluginRenderUnderSubDirIsFoundInTheSubdirectoryInThePlugin()
    {
        $this->get('/widgets/pluginsubdir');
        $this->assertResponseEquals('plugin:Widgets/json/sub_dir_target');
    }

    public function testPluginRenderNameWithSlashUnderSubDir()
    {
        $this->get('/widgets/pluginsubundersubdir');
        $this->assertResponseEquals('plugin:json/Sub/viewAll');
    }

    public function testPluginRenderNameWithLeadingSlashUnderSubDir()
    {
        $this->get('/widgets/pluginabsoluteundersubdir');
        $this->assertResponseEquals('plugin:Sub/viewAll');
    }

    public function testThemeTemplateWinsForPrefixedRender()
    {
        $this->get('/widgets/themedprefixed');
        $this->assertResponseEquals('theme:Widgets/themed_target');
    }

    public function testThemeOverrideOfPluginWinsOverThemeTemplateForPrefixedRender()
    {
        $this->get('/widgets/themedprefixedoverride');
        $this->assertResponseEquals('themeoverride:Widgets/themed_override');
    }

    public function testPluginControllerRenderNameWithSlashIsUnderThePluginTemplatesRoot()
    {
        $this->get('/probe/things/rendersub');
        $this->assertResponseEquals('plugin:Sub/viewAll');
    }

    public function testPluginRenderNameWithSlashUnderRoutingPrefix()
    {
        $this->get('/admin/widgets/pluginsub');
        $this->assertResponseEquals('plugin:Admin/Widgets/Sub/viewAll');
    }

    public function testBuilderPluginSetTemplateNameWithSlashIsUnderThePluginTemplatesRoot()
    {
        $this->get('/widgets/builderpluginsub');
        $this->assertResponseEquals('plugin:Sub/viewAll');
    }

    public function testPluginRenderNameWithSlashAfterSetTemplatePathIsUnderThatPathInThePlugin()
    {
        $this->get('/widgets/pluginsubafterpath');
        $this->assertResponseEquals('plugin:Gadgets/Sub/viewAll');
    }

    public function testPluginRenderNameWithSlashAfterSetTemplatePathOfTheControllerNameIsUnderThePluginTemplatesRoot()
    {
        $this->get('/widgets/pluginsubafterownpath');
        $this->assertResponseEquals('plugin:Sub/viewAll');
    }

    public function testPluginRenderUnderRoutingPrefixIsUnderThePrefixedPathInThePlugin()
    {
        $this->get('/admin/widgets/plugincamel');
        $this->assertResponseEquals('plugin:Admin/Widgets/view_all');
    }

    public function testPluginRenderNameWithSlashAfterSetTemplatePathOfTheControllerNameWithATrailingSlashIsUnderThatPathInThePlugin()
    {
        $this->get('/widgets/pluginsubafterslashedpath');
        $this->assertResponseEquals('plugin:Widgets/Sub/viewAll');
    }

    public function testPluginControllerRenderNameWithSlashFallsBackToTheAppTemplatesRoot()
    {
        $this->get('/probe/things/rendersubinapp');
        $this->assertResponseEquals('app:Sub/inApp');
    }

    public function testAppOverrideWinsForPluginControllerRenderNameWithSlash()
    {
        $this->get('/probe/things/rendersuboverridden');
        $this->assertResponseEquals('override:Sub/overridden');
    }

    public function testPluginControllerRenderNameWithSlashUnderSubDir()
    {
        $this->get('/probe/things/rendersubundersubdir');
        $this->assertResponseEquals('plugin:json/Sub/viewAll');
    }

    public function testPluginControllerRenderNameWithSlashAfterSetTemplatePathIsUnderThatPathInThePlugin()
    {
        $this->get('/probe/things/rendersubafterpath');
        $this->assertResponseEquals('plugin:Gadgets/Sub/viewAll');
    }

    public function testBuilderSetTemplateNameWithSlashInPluginControllerIsUnderThePluginTemplatesRoot()
    {
        $this->get('/probe/things/buildersub');
        $this->assertResponseEquals('plugin:Sub/viewAll');
    }

    public function testPluginControllerRenderNameWithSlashUnderRoutingPrefix()
    {
        $this->get('/probe/admin/things/rendersub');
        $this->assertResponseEquals('plugin:Admin/Things/Sub/viewAll');
    }

    public function testViewPathAssignmentSetsTheTemplatePath()
    {
        $this->deprecated(function () {
            $this->get('/widgets/viewpathassigned');
        });
        $this->assertResponseEquals('app:Gadgets/view_all');
    }

    public function testViewPropertyAfterSetTemplatePathIsUnderThatPath()
    {
        $this->deprecated(function () {
            $this->get('/widgets/viewpropertyafterpath');
        });
        $this->assertResponseEquals('app:Gadgets/view_all');
    }

    public function testViewPathAloneRendersActionTemplateUnderIt()
    {
        $this->deprecated(function () {
            $this->get('/widgets/viewpathonly');
        });
        $this->assertResponseEquals('app:Gadgets/viewpathonly');
    }

    public function testRenderNameWithSlashUnderSubDir()
    {
        $this->get('/widgets/rendersubundersubdir');
        $this->assertResponseEquals('app:Widgets/json/Sub/viewAll');
    }

    public function testRenderNameWithSlashAfterSetTemplatePathUnderSubDir()
    {
        $this->get('/widgets/rendersubafterpathundersubdir');
        $this->assertResponseEquals('app:Gadgets/json/Sub/viewAll');
    }

    public function testRenderNameWithLeadingSlashUnderSubDir()
    {
        $this->get('/widgets/absoluteundersubdir');
        $this->assertResponseEquals('app:Shared/other');
    }

    public function testPluginRenderNameWithSlashAfterSetTemplatePathUnderSubDir()
    {
        $this->get('/widgets/pluginsubafterpathundersubdir');
        $this->assertResponseEquals('plugin:Gadgets/json/Sub/viewAll');
    }

    public function testPluginControllerRenderNameWithSlashAfterSetTemplatePathUnderSubDir()
    {
        $this->get('/probe/things/rendersubafterpathundersubdir');
        $this->assertResponseEquals('plugin:Gadgets/json/Sub/viewAll');
    }

    public function testRenderNameWithParentDirectoryRendersTheSiblingDirectoryTemplate()
    {
        $this->get('/widgets/renderparent');
        $this->assertResponseEquals('app:Gadgets/view_all');
    }

    public function testBuilderSetTemplateNameWithParentDirectoryRendersTheSiblingDirectoryTemplate()
    {
        $this->get('/widgets/builderparent');
        $this->assertResponseEquals('app:Gadgets/view_all');
    }

    public function testRenderNameWithParentDirectoryAfterNestedTemplatePath()
    {
        $this->get('/widgets/renderparentafternestedpath');
        $this->assertResponseEquals('app:Gadgets/view_all');
    }

    public function testRenderNameWithParentDirectoryThroughAMissingDirectoryFails()
    {
        $this->expectException(MissingTemplateException::class);
        $this->expectExceptionMessage('view_all');
        $this->get('/widgets/renderparentthroughmissingdirectory');
    }

    public function testRenderNameLeavingTheTemplatesDirectory()
    {
        $this->expectException(\InvalidArgumentException::class);
        $this->expectExceptionMessage('not within any view template path');
        $this->get('/widgets/renderoutsidetemplates');
    }

    public function testRenderNameWithCurrentDirectory()
    {
        $this->get('/widgets/rendercurrentdirectory');
        $this->assertResponseEquals('app:Widgets/view_all');
    }

    public function testRenderNameWithDoubleSlash()
    {
        $this->get('/widgets/renderdoubleslash');
        $this->assertResponseEquals('app:Widgets/Sub/viewAll');
    }
}
