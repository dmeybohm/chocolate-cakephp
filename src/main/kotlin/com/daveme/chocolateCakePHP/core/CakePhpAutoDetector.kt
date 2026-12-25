package com.daveme.chocolateCakePHP.core

import com.intellij.openapi.components.Service
import com.intellij.openapi.project.Project
import com.intellij.openapi.vfs.VirtualFile
import com.intellij.psi.util.CachedValueProvider
import com.intellij.psi.util.CachedValuesManager
import java.nio.charset.StandardCharsets

/**
 * What the project's files say of its CakePHP app: the versions, the namespace and the app directory.
 */
data class CakeAutoDetectedValues(
    val cakeTwoPresent: Boolean = false,
    val cakeThreeOrLaterPresent: Boolean = false,
    // The highest CakePHP 3+ major version composer.json allows, or null when its constraint
    // has no upper bound:
    val cakeThreeOrLaterMajorVersion: Int? = null,
    val namespace: String = DEFAULT_NAMESPACE,
    val appDirectory: String = DEFAULT_APP_DIRECTORY,
)

/**
 * Reads the CakePHP versions and the app directory from `composer.json`, and the namespace from
 * `config/app.php`.
 */
@Service(Service.Level.PROJECT)
class CakePhpAutoDetector(val project: Project) {
    val autoDetectedValues: CakeAutoDetectedValues
        get() = CachedValuesManager.getManager(project).getCachedValue(project) {
            val result = autodetectCakePhp()
            val tracker = project.getService(CakePhpFilesModificationTracker::class.java)
            val settingsTracker = Settings.getInstance(project).modificationTracker
            CachedValueProvider.Result.create(result, tracker, settingsTracker)
        }

    private fun autodetectCakePhp(): CakeAutoDetectedValues {
        val composerJson = Settings.getInstance(project).composerJsonFile
            ?: return CakeAutoDetectedValues()
        val rootDir = composerJson.parent ?: return CakeAutoDetectedValues()

        val composerContents = try {
            String(composerJson.contentsToByteArray(), StandardCharsets.UTF_8)
        } catch (e: Exception) {
            return CakeAutoDetectedValues()
        }

        val namespace = checkNamespaceInAppConfig(rootDir)

        val composerInfo = parseComposerJson(composerContents, namespace)

        val majorVersions = composerInfo.cakePhpMajorVersions

        return CakeAutoDetectedValues(
            cakeTwoPresent = majorVersions?.contains(2) == true,
            // An alternative with no version, such as a branch, is taken as CakePHP 3+:
            cakeThreeOrLaterPresent = majorVersions != null &&
                (composerInfo.cakePhpUnversionedAlternative || majorVersions.any { it >= 3 }),
            cakeThreeOrLaterMajorVersion = composerInfo.cakePhpSpecificMajorVersion?.takeIf { it >= 3 },
            namespace = namespace,
            appDirectory = composerInfo.appDirectory ?: DEFAULT_APP_DIRECTORY,
        )
    }

    private fun checkNamespaceInAppConfig(rootDir: VirtualFile): String {
        val appConfig = rootDir.findFileByRelativePath("config/app.php") ?: return DEFAULT_NAMESPACE

        val contents = try {
            String(appConfig.contentsToByteArray(), StandardCharsets.UTF_8)
        } catch (e: Exception) {
            return DEFAULT_NAMESPACE
        }

        // More robust quote handling:
        val regex = Regex("""^\s*['"]namespace['"]\s*=>\s*(['"])(.*?)\1\s*,\s*$""")
        contents.lineSequence().forEach { line ->
            regex.find(line)?.groupValues?.getOrNull(2)?.let { raw ->
                return raw.replace("\\\\", "\\")
            }
        }
        return DEFAULT_NAMESPACE
    }
}
