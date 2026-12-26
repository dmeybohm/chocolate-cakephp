import org.jetbrains.changelog.Changelog
import org.jetbrains.changelog.markdownToHTML
import org.jetbrains.intellij.platform.gradle.IntelliJPlatformType
import org.jetbrains.intellij.platform.gradle.tasks.VerifyPluginTask
import org.jetbrains.kotlin.gradle.dsl.JvmTarget
import org.jetbrains.kotlin.gradle.dsl.KotlinVersion
import java.net.URI
import java.security.MessageDigest

fun properties(key: String) = providers.gradleProperty(key)
fun environment(key: String) = providers.environmentVariable(key)

plugins {
    id("java") // Java support
    alias(libs.plugins.kotlin) // Kotlin support
    alias(libs.plugins.intellijPlatform) // IntelliJ Platform Gradle Plugin 2.x
    alias(libs.plugins.changelog) // Gradle Changelog Plugin
}

group = properties("pluginGroup").get()
version = properties("pluginVersion").get()

// Configure project's dependencies
repositories {
    mavenCentral()

    intellijPlatform {
        defaultRepositories()
        marketplace()
    }
}

val ktlint: Configuration = configurations.create("ktlint")

// Dependencies are managed with Gradle version catalog - read more: https://docs.gradle.org/current/userguide/platforms.html#sub:version-catalog
dependencies {
    intellijPlatform {
        create(IntelliJPlatformType.IntellijIdeaUltimate, properties("platformVersion"))

        // Plugin Dependencies - PHP plugin from JetBrains Marketplace
        // Parse platformPlugins property (format: "com.jetbrains.php:233.15026.12")
        plugins(properties("platformPlugins").get()
            .split(',').map(String::trim).filter(String::isNotEmpty))

        // Required for testing
        testFramework(org.jetbrains.intellij.platform.gradle.TestFrameworkType.Platform)
        testFramework(org.jetbrains.intellij.platform.gradle.TestFrameworkType.Plugin.Java)
    }

    // Test dependencies
    testImplementation("junit:junit:4.13.2")
    testRuntimeOnly("org.junit.vintage:junit-vintage-engine:6.1.3")
    // For ForkSandboxListener (LauncherSessionListener), which gives each Gradle
    // test fork its own IDE sandbox so forks can run in parallel.
    testImplementation("org.junit.platform:junit-platform-launcher:6.1.3")

    ktlint(libs.ktlint.cli) {
        attributes {
            attribute(Bundling.BUNDLING_ATTRIBUTE, objects.named(Bundling.EXTERNAL))
        }
    }
}

// Set the JVM language level used to build the project. Use Java 11 for 2020.3+, and Java 17 for 2022.2+.
kotlin {
    jvmToolchain(17)
    // Kotlin 1.8.20 is the stdlib of the oldest supported IDE (since-build 232)
    compilerOptions {
        apiVersion.set(KotlinVersion.KOTLIN_1_8)
        languageVersion.set(KotlinVersion.KOTLIN_1_8)
    }
}

// Configure IntelliJ Platform Gradle Plugin 2.x - read more: https://plugins.jetbrains.com/docs/intellij/tools-intellij-platform-gradle-plugin.html
intellijPlatform {
    pluginConfiguration {
        name = properties("pluginName")
        version = properties("pluginVersion")

        ideaVersion {
            sinceBuild = properties("pluginSinceBuild")
        }
    }

    signing {
        certificateChain = environment("CERTIFICATE_CHAIN")
        privateKey = environment("PRIVATE_KEY")
        password = environment("PRIVATE_KEY_PASSWORD")
    }

    publishing {
        token = environment("PUBLISH_TOKEN")
        // The pluginVersion is based on the SemVer (https://semver.org) and supports pre-release labels,
        // like 2.1.7-alpha.3. Specify pre-release label to publish the plugin in a custom Release Channel
        // automatically. Read more:
        // https://plugins.jetbrains.com/docs/intellij/deployment.html#specifying-a-release-channel
        channels = properties("pluginVersion").map {
            listOf(it.split('-').getOrElse(1) { "default" }.split('.').first())
        }
    }

    pluginVerification {
        ides {
            create(IntelliJPlatformType.IntellijIdeaUltimate, "2023.2")
            create(IntelliJPlatformType.IntellijIdeaUltimate, "2024.3.7")
            create(IntelliJPlatformType.PhpStorm, "2026.2")
        }
        freeArgs = listOf(
            "-mute",
            "TemplateWordInPluginId",
        )
        failureLevel = listOf(
            VerifyPluginTask.FailureLevel.COMPATIBILITY_PROBLEMS,
            VerifyPluginTask.FailureLevel.DEPRECATED_API_USAGES,
            VerifyPluginTask.FailureLevel.SCHEDULED_FOR_REMOVAL_API_USAGES,
            VerifyPluginTask.FailureLevel.INTERNAL_API_USAGES,
        )
    }
}

// Configure Gradle Changelog Plugin - read more: https://github.com/JetBrains/gradle-changelog-plugin
changelog {
    groups.empty()
    repositoryUrl = properties("pluginRepositoryUrl")
}

// Configure UI tests plugin - read more: https://github.com/JetBrains/intellij-ui-test-robot
intellijPlatformTesting {
    runIde {
        register("runIdeForUiTests") {
            task {
                jvmArgumentProviders += CommandLineArgumentProvider {
                    listOf(
                        "-Drobot-server.port=8082",
                        "-Dide.mac.message.dialogs.as.sheets=false",
                        "-Djb.privacy.policy.text=<!--999.999-->",
                        "-Djb.consents.confirmation.enabled=false",
                    )
                }
            }
            plugins {
                robotServerPlugin()
            }
        }
    }
}

tasks {
    wrapper {
        gradleVersion = properties("gradleVersion").get()
    }

    compileKotlin {
        compilerOptions.jvmTarget.set(JvmTarget.fromTarget(properties("kotlinJvmTarget").get()))
    }

    compileTestKotlin {
        compilerOptions.jvmTarget.set(JvmTarget.fromTarget(properties("kotlinJvmTarget").get()))
    }

    // The tests run against these pinned CakePHP releases, attached to the test project as a library
    val cakeReleases = mapOf(
        6 to CakeRelease(
            "6.0.0-dev", "ab4f3a9b04177f64b3c78d36406364294abe972b2a9909c9d2e9548ec2f265a4",
            commit = "9328d551ab3848c554788be61ddcd1b6c52ff136",
        ),
        5 to CakeRelease("5.4.3", "72618190ab60cd1d15ef3404cc4d4750bc01ccd070f9edf7868801b6b9f3b9f8"),
        4 to CakeRelease("4.6.5", "1d63f746514db6cabab084737a6d29f3853129e19a356ca525e21b9043240436"),
        3 to CakeRelease("3.10.5", "c3b54ac5e2ea9005f4cfc1711b3e8cf365d75db9c27084eff58986c4a9718d2d"),
        2 to CakeRelease(
            "2.10.24", "4551b765812ecabe0d82d60dc196c50061bbb5c3ff9be55cb274ca8e7826fc9f",
            sourceDir = "lib/Cake", excludedDirs = listOf("lib/Cake/Test"),
        ),
    )
    val fetchCakeVendors = cakeReleases.map { (major, release) ->
        register<FetchCakePhpVendor>("fetchCake${major}Vendor") {
            cakeVersion = release.version
            commit = release.commit ?: ""
            sha256 = release.sha256
            sourceDir = release.sourceDir
            excludedDirs = release.excludedDirs
            downloadDir = gradle.gradleUserHomeDir.resolve("caches/chocolate-cakephp")
            outputDir = layout.buildDirectory.dir("cakephp-vendor/$major")
        }
    }

    test {
        useJUnitPlatform()

        // The tests read their fixtures from disk rather than the classpath.
        inputs.dir("src/test/fixtures")
            .withPathSensitivity(PathSensitivity.RELATIVE)
            .withPropertyName("testFixtures")

        // The Gradle plugin puts each Marketplace plugin on the test classpath twice: from the
        // sandbox and from the Gradle cache. Keep the sandbox copy only
        // (see features/2026/12/dedupe-php-plugin-test-classpath.md).
        val cachedPluginJars = configurations["intellijPlatformTestClasspath"].incoming.artifactView {
            componentFilter { it is ModuleComponentIdentifier && it.group == "com.jetbrains.plugins" }
        }.files
        classpath -= cachedPluginJars
        doFirst {
            if (cachedPluginJars.isEmpty) {
                throw GradleException(
                    "No Marketplace plugin jars were found to remove from the test classpath, " +
                        "so plugins may be on it twice. " +
                        "See features/2026/12/dedupe-php-plugin-test-classpath.md.",
                )
            }
        }

        // Run test classes across several JVMs. Each fork gets its own IDE
        // sandbox (system/config/log dirs) via ForkSandboxListener, otherwise
        // the forks contend on the shared index and cache storage and there is
        // no speedup. Override with -PtestForks=N. A single fork already keeps
        // about four cores busy and wants ~2 GB, so the default is one fork
        // per four cores: on the 4-core CI runner a second fork made the
        // suite 1.5x slower (see features/2026/09/parallel-tests.md).
        maxParallelForks = providers.gradleProperty("testForks")
            .map(String::toInt)
            .getOrElse((Runtime.getRuntime().availableProcessors() / 4).coerceIn(1, 3))
        // Extra JVM flags for the test forks, e.g. -PtestJvmArgs=-Dcaches.indexerThreadsCount=2
        providers.gradleProperty("testJvmArgs").orNull?.let { jvmArgs(it.split(' ')) }

        cakeReleases.keys.zip(fetchCakeVendors).forEach { (major, fetch) ->
            dependsOn(fetch)
            systemProperty(
                "chocolateCakePHP.vendor.cake$major",
                fetch.get().outputDir.get().asFile.absolutePath,
            )
        }
        // -PtestCake=N runs one CakePHP version's tests, so that CI can run each version as its
        // own job. The tests outside the version packages run with CakePHP 2, which has the
        // fewest tests of its own (see features/2026/12/ci-per-cake-version-jobs.md).
        providers.gradleProperty("testCake").orNull?.let { selected ->
            val major = selected.toIntOrNull()?.takeIf { it in cakeReleases.keys }
                ?: throw GradleException("-PtestCake must be one of ${cakeReleases.keys.sorted()}, not '$selected'")
            val testPackage = "com.daveme.chocolateCakePHP.test"
            filter {
                if (major == 2) {
                    cakeReleases.keys.filter { it != major }.forEach { excludeTestsMatching("$testPackage.cake$it.*") }
                } else {
                    includeTestsMatching("$testPackage.cake$major.*")
                }
            }
        }
        // Support 'setUp' like 'BasePlatformTestCase::setUp' as valid test structure
        testLogging {
            events("passed", "skipped", "failed")
        }
    }

    // ktlint runs only the rules that .editorconfig turns on. The scripts are named rather
    // than matched by a pattern, which could reach the checkouts under worktree/.
    val ktlintFiles = listOf("src/**/*.kt", "build.gradle.kts", "settings.gradle.kts")
    register<JavaExec>("ktlintCheck") {
        group = "verification"
        description = "Checks the imports and the formatting"
        classpath = ktlint
        mainClass = "io.github.ktlint.core.Main"
        args(ktlintFiles)
    }
    register<JavaExec>("ktlintFormat") {
        group = "formatting"
        description = "Corrects the imports and the formatting, where ktlint can"
        classpath = ktlint
        mainClass = "io.github.ktlint.core.Main"
        args(listOf("--format") + ktlintFiles)
    }

    // Note: patchPluginXml is now configured via intellijPlatform.pluginConfiguration block
    // We need to add the description and changeNotes to that block
    patchPluginXml {
        // Extract the <!-- Plugin description --> section from README.md and provide for the plugin's manifest
        pluginDescription = providers.fileContents(layout.projectDirectory.file("README.md")).asText.map {
            val start = "<!-- Plugin description -->"
            val end = "<!-- Plugin description end -->"

            with(it.lines()) {
                if (!containsAll(listOf(start, end))) {
                    throw GradleException("Plugin description section not found in README.md:\n$start ... $end")
                }
                subList(indexOf(start) + 1, indexOf(end)).joinToString("\n").let(::markdownToHTML)
            }
        }

        val changelog = project.changelog // local variable for configuration cache compatibility
        // Get the latest available change notes from the changelog file
        changeNotes = properties("pluginVersion").map { pluginVersion ->
            with(changelog) {
                renderItem(
                    (getOrNull(pluginVersion) ?: getUnreleased())
                        .withHeader(false)
                        .withEmptySections(false),
                    Changelog.OutputType.HTML,
                )
            }
        }
    }

    // Note: signPlugin and publishPlugin are now configured via intellijPlatform.signing and
    // intellijPlatform.publishing blocks
    publishPlugin {
        dependsOn("patchChangelog")
    }
}

/**
 * A CakePHP release, pinned by tag or by commit, and which part of its source tree is the framework.
 */
data class CakeRelease(
    val version: String,
    val sha256: String,
    val commit: String? = null,
    val sourceDir: String = "src",
    val excludedDirs: List<String> = emptyList(),
)

/**
 * A pinned release of the CakePHP framework source, unpacked for use as a test library.
 */
abstract class FetchCakePhpVendor @Inject constructor(
    private val archives: ArchiveOperations,
    private val files: FileSystemOperations,
) : DefaultTask() {
    @get:Input abstract val cakeVersion: Property<String>
    @get:Input abstract val commit: Property<String>
    @get:Input abstract val sha256: Property<String>
    @get:Input abstract val sourceDir: Property<String>
    @get:Input abstract val excludedDirs: ListProperty<String>
    @get:Internal abstract val downloadDir: Property<File>
    @get:OutputDirectory abstract val outputDir: DirectoryProperty

    @TaskAction
    fun fetch() {
        val version = cakeVersion.get()
        val ref = commit.get().ifEmpty { version }
        val zip = downloadDir.get().resolve("cakephp-$ref.zip")
        if (!zip.isFile || sha256Of(zip) != sha256.get()) {
            zip.parentFile.mkdirs()
            val path = if (commit.get().isEmpty()) "refs/tags/$version" else ref
            val url = URI("https://codeload.github.com/cakephp/cakephp/zip/$path").toURL()
            url.openStream().use { input -> zip.outputStream().use { input.copyTo(it) } }
            val actual = sha256Of(zip)
            if (actual != sha256.get()) {
                zip.delete()
                throw GradleException("Checksum mismatch for CakePHP $version: $actual")
            }
        }
        files.sync {
            from(archives.zipTree(zip)) {
                include("cakephp-$ref/${sourceDir.get()}/**")
                excludedDirs.get().forEach { exclude("cakephp-$ref/$it/**") }
                eachFile { relativePath = RelativePath(true, *relativePath.segments.drop(1).toTypedArray()) }
                includeEmptyDirs = false
            }
            into(outputDir)
        }
    }

    private fun sha256Of(file: File): String {
        val digest = MessageDigest.getInstance("SHA-256")
        file.inputStream().use { input ->
            val buffer = ByteArray(65536)
            while (true) {
                val read = input.read(buffer)
                if (read < 0) break
                digest.update(buffer, 0, read)
            }
        }
        return digest.digest().joinToString("") { "%02x".format(it) }
    }
}
