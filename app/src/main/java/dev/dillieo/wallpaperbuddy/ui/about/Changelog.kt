package dev.dillieo.wallpaperbuddy.ui.about

/**
 * Human-friendly release history shown on the About screen.
 * Keep in sync with CHANGELOG.md at the repo root when releasing.
 */
data class Release(
    val version: String,
    val date: String,
    val highlights: List<String>,
)

val releases = listOf(
    Release(
        version = "1.5.0",
        date = "2026-12-14",
        highlights = listOf(
            "Try the sample wallpapers: an empty library now offers four photos to show off auto-fit and the smart crop",
            "A note from Sean on the About screen, with an optional Support my work link to Ko-fi",
            "Builds are now signed with a new key kept out of the source code. If you installed an earlier version, uninstall it once before installing this one",
        ),
    ),
    Release(
        version = "1.4.0",
        date = "2026-09-14",
        highlights = listOf(
            "Opening the app or restarting the device now runs a rotation that Android had postponed, instead of leaving the same wallpaper up for days",
            "A rotation that came due while the device was switched off runs at boot",
            "Rotation that was switched on but had lost its schedule entirely is now detected and restarted",
            "The activity log records how overdue each rotation was, so the real interval is visible",
        ),
    ),
    Release(
        version = "1.3.1",
        date = "2026-08-13",
        highlights = listOf(
            "Fixed a startup crash that unreadable settings could have caused, which would have stopped rotation entirely",
        ),
    ),
    Release(
        version = "1.3.0",
        date = "2026-08-03",
        highlights = listOf(
            "Diagnostics now has a logging level — keep it quiet day to day, turn it up to investigate",
        ),
    ),
    Release(
        version = "1.2.0",
        date = "2026-08-03",
        highlights = listOf(
            "New \"Background reliability\" setting: let rotations run on time instead of being postponed for hours",
            "Diagnostics record whether that exemption is active, so its effect is measurable",
        ),
    ),
    Release(
        version = "1.1.2",
        date = "2026-07-27",
        highlights = listOf(
            "The activity log now records when the system next plans to rotate, and how overdue it is",
        ),
    ),
    Release(
        version = "1.1.1",
        date = "2026-07-27",
        highlights = listOf(
            "Wallpapers are applied first thing in a rotation, so a background tick cut short no longer skips the change",
            "The activity log now records wallpaper state and time since boot to help track down resets to the default wallpaper",
        ),
    ),
    Release(
        version = "1.1.0",
        date = "2026-07-27",
        highlights = listOf(
            "New Diagnostics screen in Settings: see what the app did when applying or rotating a wallpaper",
            "Share the activity log to Drive, email, or anywhere else when something goes wrong",
        ),
    ),
    Release(
        version = "1.0.1",
        date = "2026-07-26",
        highlights = listOf(
            "Fixed a failed wallpaper change being treated as successful, which skipped that wallpaper instead of retrying",
            "Added diagnostics to help track down the wallpaper occasionally reverting to the system default",
        ),
    ),
    Release(
        version = "1.0.0",
        date = "2026-07-24",
        highlights = listOf(
            "New app icon and splash screen",
            "Added a credit on the About screen — Made with ❤️ by Dillie-O Digital",
        ),
    ),
    Release(
        version = "0.3.3",
        date = "2026-07-23",
        highlights = listOf(
            "Crop suggestions now refresh when the framing improves, instead of keeping a stale older result",
        ),
    ),
    Release(
        version = "0.3.2",
        date = "2026-07-22",
        highlights = listOf(
            "Crop suggestions favor the main subject instead of drifting toward busy background texture at the edges",
        ),
    ),
    Release(
        version = "0.3.1",
        date = "2026-07-22",
        highlights = listOf(
            "Fixed \"Suggest\" always centering for wallpapers added before the feature existed",
            "Crop suggestions now lock onto the subject more reliably over large smooth backgrounds",
        ),
    ),
    Release(
        version = "0.3.0",
        date = "2026-07-22",
        highlights = listOf(
            "Rotation and quick-apply now pick a smarter crop position instead of always centering",
            "New \"Suggest\" button in the crop editor to preview and tweak the suggested framing",
        ),
    ),
    Release(
        version = "0.2.3",
        date = "2026-07-22",
        highlights = listOf(
            "Fixed updates failing with a package conflict when sideloading new builds",
        ),
    ),
    Release(
        version = "0.2.2",
        date = "2026-07-22",
        highlights = listOf(
            "Start by watching a folder: the welcome screen now offers it next to import",
        ),
    ),
    Release(
        version = "0.2.1",
        date = "2026-07-22",
        highlights = listOf(
            "Added this About screen with version history",
        ),
    ),
    Release(
        version = "0.2.0",
        date = "2026-07-22",
        highlights = listOf(
            "Rotation can now go in order, not just shuffle",
            "Zoom out in the crop editor for letterboxed framing with black bars",
            "Preview button shows the exact wallpaper before you apply it",
            "Long-press to bulk select and delete wallpapers",
            "Duplicate images are detected and skipped on every import",
            "Folder sync no longer re-imports wallpapers you deleted",
        ),
    ),
    Release(
        version = "0.1.0",
        date = "2026-07-22",
        highlights = listOf(
            "First release!",
            "Import wallpapers and organize them with favorites",
            "One-tap auto-fit apply to home, lock, or both screens",
            "Pinch-and-drag crop editor sized to your exact screen",
            "Scheduled wallpaper rotation (15 minutes to daily)",
            "Watch a folder and auto-import new wallpapers",
        ),
    ),
)
