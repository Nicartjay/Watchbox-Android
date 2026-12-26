package space.nicart.watchbox.extension

import eu.kanade.tachiyomi.animesource.AnimeCatalogueSource
import space.nicart.watchbox.extension.model.Extension

/** Resolved Rentaro catalogue source reference for TMDB-exclusive Home navigation. */
data class RentaroSourceRef(
    val sourceId: Long,
    val sourceName: String,
)

private const val RENTARO_PKG_SUFFIX = ".rentaro"
private const val RENTARO_NAME = "Rentaro"

/**
 * True when [extension] is the Rentaro TMDB-backed extension.
 *
 * Matches by package name (`eu.kanade.tachiyomi.animeextension.en.rentaro` / `*.rentaro`),
 * extension display name, or exposed source name so custom-packaged forks still qualify.
 */
fun isRentaroExtension(extension: Extension.Installed): Boolean =
    extension.pkgName.endsWith(RENTARO_PKG_SUFFIX, ignoreCase = true) ||
        extension.name.equals(RENTARO_NAME, ignoreCase = true) ||
        extension.sources.any { it.name.equals(RENTARO_NAME, ignoreCase = true) }

/**
 * Finds the installed Rentaro catalogue source, or null when the Rentaro extension is not installed.
 */
fun findRentaroSource(installed: List<Extension.Installed>): RentaroSourceRef? {
    val ext = installed.firstOrNull(::isRentaroExtension) ?: return null
    val source = ext.sources
        .filterIsInstance<AnimeCatalogueSource>()
        .firstOrNull { it.name.equals(RENTARO_NAME, ignoreCase = true) }
        ?: ext.sources.filterIsInstance<AnimeCatalogueSource>().firstOrNull()
        ?: return null
    return RentaroSourceRef(sourceId = source.id, sourceName = source.name)
}

/**
 * True only when the user enabled the TMDB Exclusive Home setting AND Rentaro is installed.
 */
fun isTmdbExclusiveHomeActive(
    settingEnabled: Boolean,
    installed: List<Extension.Installed>,
): Boolean = settingEnabled && findRentaroSource(installed) != null
