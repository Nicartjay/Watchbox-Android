package space.nicart.watchbox.extension

import space.nicart.watchbox.data.local.AppSettings
import space.nicart.watchbox.extension.model.Extension
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class ExtensionAutoUpdateTest {

    private fun installed(
        pkgName: String,
        versionCode: Long,
        hasUpdate: Boolean,
        libVersion: Double = 14.0,
    ) = Extension.Installed(
        name = pkgName,
        pkgName = pkgName,
        versionName = "1.0.$versionCode",
        versionCode = versionCode,
        libVersion = libVersion,
        lang = "en",
        isNsfw = false,
        sources = emptyList(),
        hasUpdate = hasUpdate,
        isObsolete = false,
        icon = null,
    )

    private fun available(
        pkgName: String,
        versionCode: Long,
        libVersion: Double = 14.0,
    ) = Extension.Available(
        name = pkgName,
        pkgName = pkgName,
        versionName = "1.0.$versionCode",
        versionCode = versionCode,
        libVersion = libVersion,
        lang = "en",
        isNsfw = false,
        apkName = "$pkgName-$versionCode.apk",
        iconUrl = "",
        apkUrl = "https://example.com/$pkgName-$versionCode.apk",
        sources = emptyList(),
        repoUrl = "https://example.com/repo",
    )

    @Test
    fun `autoUpdateExtensions defaults to true for new installs`() {
        assertTrue(AppSettings().autoUpdateExtensions)
    }

    @Test
    fun `pendingExtensionUpdates selects only flagged newer updates and skips attempted versions`() {
        val inst = listOf(
            installed("pkg.update", versionCode = 1, hasUpdate = true),
            installed("pkg.current", versionCode = 2, hasUpdate = false),
            installed("pkg.attempted", versionCode = 1, hasUpdate = true),
        )
        val avail = listOf(
            available("pkg.update", versionCode = 2),
            available("pkg.current", versionCode = 2),
            available("pkg.attempted", versionCode = 3),
            available("pkg.uninstalled", versionCode = 5),
        )

        val firstPass = pendingExtensionUpdates(
            installed = inst,
            available = avail,
            attempted = setOf("pkg.attempted" to 3L),
        )
        assertEquals(listOf("pkg.update"), firstPass.map { it.pkgName })

        // When an even newer build (v4) appears for pkg.attempted, it becomes eligible again.
        val newerPass = pendingExtensionUpdates(
            installed = inst,
            available = avail.map { if (it.pkgName == "pkg.attempted") it.copy(versionCode = 4) else it },
            attempted = setOf("pkg.attempted" to 3L),
        )
        assertEquals(listOf("pkg.update", "pkg.attempted"), newerPass.map { it.pkgName })
    }
}
