package com.guardian.core.device

/**
 * Child setup-checklist items (v1.4.0). The child phone evaluates these
 * live and syncs the tick map in `device_status/{deviceId}.checklist`;
 * the parent Devices screen renders the same keys/labels. Order here is
 * the display order on both phones.
 */
object ChecklistKeys {
    const val NOTIFICATIONS = "notifications"
    const val LOCATION = "location"
    const val USAGE_ACCESS = "usageAccess"
    const val CAMERA = "camera"
    const val MICROPHONE = "microphone"
    const val MEDIA = "media"
    const val BATTERY_OPTIMIZATION = "batteryOptimization"
    /** Extra synced flag (not a checklist row): battery item was
     *  confirmed manually because the OEM hides the Android whitelist
     *  (Realme/Oppo "No restrictions" + autostart). Parent UI labels it
     *  honestly as "confirmed by you", never as a system-verified tick. */
    const val BATTERY_OPTIMIZATION_CONFIRMED = "batteryOptimizationConfirmed"
    const val BACKGROUND_CONNECTION = "backgroundConnection"
    const val FILTER_VPN = "filterVpn"
    const val DEVICE_ADMIN = "deviceAdmin"

    /** key -> (title, honest one-line explanation shown on both phones). */
    val ITEMS: List<Triple<String, String, String>> = listOf(
        Triple(
            NOTIFICATIONS, "Notifications",
            "Safenest alerts and call wake-ups can be shown."
        ),
        Triple(
            LOCATION, "Location permission",
            "Needed only while location sharing is on."
        ),
        Triple(
            USAGE_ACCESS, "Usage access",
            "Shows real screen time. Granted in Android Settings."
        ),
        Triple(
            CAMERA, "Camera permission",
            "Photo/video requests open the visible camera."
        ),
        Triple(
            MICROPHONE, "Microphone permission",
            "Voice calls and voice messages."
        ),
        Triple(
            MEDIA, "Photos & videos permission",
            "Gallery index/originals only when sharing is allowed."
        ),
        Triple(
            BATTERY_OPTIMIZATION, "Battery optimization off",
            "Lets requests arrive with the screen off. On Realme/Oppo: " +
                "choose No restrictions for Safenest and turn Background " +
                "autostart ON — if this tick still does not appear, tap " +
                "\"I did this\" to confirm it yourself."
        ),
        Triple(
            BACKGROUND_CONNECTION, "Background connection on",
            "Minimal silent notification; requests arrive instantly."
        ),
        Triple(
            FILTER_VPN, "Website filter running",
            "Only needed when the parent turned the filter on."
        ),
        Triple(
            DEVICE_ADMIN, "Uninstall protection",
            "Device admin makes uninstalling Safenest harder."
        )
    )
}
