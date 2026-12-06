<?php
declare(strict_types=1);

namespace App\Test\TestCase;

use Cake\Core\Configure;
use Cake\TestSuite\TestCase;
use Composer\InstalledVersions;

/**
 * The framework release the suite runs against.
 */
class FrameworkVersionTest extends TestCase
{
    public function testInstalledFrameworkIsThePinnedRelease(): void
    {
        $this->assertSame('6.0.0-dev', Configure::version());
        $this->assertSame(
            '9328d551ab3848c554788be61ddcd1b6c52ff136',
            InstalledVersions::getReference('cakephp/cakephp'),
        );
    }
}
