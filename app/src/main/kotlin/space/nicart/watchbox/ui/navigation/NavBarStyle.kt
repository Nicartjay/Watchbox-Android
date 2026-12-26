package space.nicart.watchbox.ui.navigation

/**
 * User-selectable bottom navigation bar styles offered in Appearance Settings.
 */
enum class NavBarStyle(
    val number: String,
    val label: String,
    val subtitle: String,
) {
    MINIMAL_CLEAN("01", "Minimal Clean", "Simple · Clean · Focused"),
    GLASSMORPHISM("02", "Glassmorphism", "Modern · Blurred · Aesthetic"),
    FLOATING_DETACHED("03", "Floating (Detached)", "Floating · Premium · Elevated"),
    NEUMORPHISM("04", "Neumorphism", "Soft · Subtle · Smooth"),
    PILL_HIGHLIGHT("05", "Pill Highlight", "Clear · Friendly · Usable"),
    CENTER_FAB("06", "Center FAB", "Action Focused · Bold · Creative"),
    GRADIENT_BOLD("07", "Gradient Bold", "Vibrant · Modern · Eye-catching"),
    OUTLINE_ICONS("08", "Outline Icons", "Light · Minimal · Elegant"),
    TAB_WITH_INDICATOR("09", "Tab with Indicator", "Indicator · Simple · Intuitive"),
    CURVED_BACKGROUND("10", "Curved Background", "Soft Curve · Different · Stylish"),
    DOCK_IOS("11", "Dock Style (iOS)", "iOS Look · Floating Dock · Smooth"),
    ;

    companion object {
        val Default = CENTER_FAB

        fun fromName(name: String?): NavBarStyle {
            if (name.isNullOrBlank()) return Default
            return entries.firstOrNull { it.name.equals(name, ignoreCase = true) } ?: Default
        }
    }
}
