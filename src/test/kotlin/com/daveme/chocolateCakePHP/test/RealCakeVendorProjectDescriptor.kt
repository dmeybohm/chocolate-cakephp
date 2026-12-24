package com.daveme.chocolateCakePHP.test

import com.daveme.chocolateCakePHP.core.Settings
import com.intellij.openapi.module.Module
import com.intellij.openapi.roots.ContentEntry
import com.intellij.openapi.roots.ModifiableRootModel
import com.intellij.openapi.roots.OrderRootType
import com.intellij.openapi.vfs.LocalFileSystem
import com.intellij.testFramework.LightProjectDescriptor
import java.io.File

/**
 * A light project with the real CakePHP framework source attached as a library.
 */
class RealCakeVendorProjectDescriptor(private val cakeMajorVersion: Int) : LightProjectDescriptor() {

    val vendorPath: String
        get() = System.getProperty("chocolateCakePHP.vendor.cake$cakeMajorVersion")
            ?: File("build/cakephp-vendor/$cakeMajorVersion").absolutePath

    override fun configureModule(module: Module, model: ModifiableRootModel, contentEntry: ContentEntry) {
        super.configureModule(module, model, contentEntry)
        enablePlugin(module)
        val root = LocalFileSystem.getInstance().refreshAndFindFileByPath(vendorPath)
            ?: error("CakePHP vendor directory not found: $vendorPath; run ./gradlew fetchCake${cakeMajorVersion}Vendor")
        val library = model.moduleLibraryTable.modifiableModel.createLibrary("cakephp/cakephp")
        library.modifiableModel.apply {
            addRoot(root, OrderRootType.CLASSES)
            addRoot(root, OrderRootType.SOURCES)
            commit()
        }
    }

    // The plugin's indexes record nothing while it is not enabled, and the library is indexed as
    // soon as it is attached, before any test has loaded its settings:
    private fun enablePlugin(module: Module) {
        val settings = Settings.getInstance(module.project)
        val state = settings.state.copy()
        state.cakeTwoForceEnabled = cakeMajorVersion == 2
        state.cakeThreeOrLaterForceEnabled = cakeMajorVersion >= 3
        settings.loadState(state)
    }

    override fun equals(other: Any?): Boolean =
        other is RealCakeVendorProjectDescriptor && other.cakeMajorVersion == cakeMajorVersion

    override fun hashCode(): Int = cakeMajorVersion

    companion object {
        private val descriptors = mutableMapOf<Int, RealCakeVendorProjectDescriptor>()

        fun forVersion(cakeMajorVersion: Int): RealCakeVendorProjectDescriptor =
            descriptors.getOrPut(cakeMajorVersion) { RealCakeVendorProjectDescriptor(cakeMajorVersion) }
    }
}
