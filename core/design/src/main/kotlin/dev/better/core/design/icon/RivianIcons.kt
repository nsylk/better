@file:Suppress("ktlint:standard:max-line-length", "MaxLineLength")

// Собрано core/design/tools/generate_icons.py из design/icons. Руками не править.
package dev.better.core.design.icon

internal val RivianIcons: Map<BetterIcon, List<IconShape>> = mapOf(
    BetterIcon.ALERT to listOf(
        stroke(1.8f, "M12 4.2L20.6 18.6A1 1 0 0 1 19.7 20H4.3A1 1 0 0 1 3.4 18.6Z"),
        stroke(1.8f, "M12 9.8V13.8"),
        fill("M10.85 16.8A1.15 1.15 0 1 0 13.15 16.8A1.15 1.15 0 1 0 10.85 16.8Z"),
    ),
    BetterIcon.APP_CRASH to listOf(
        stroke(1.8f, "M8.4 4H15.6A4.4 4.4 0 0 1 20 8.4V15.6A4.4 4.4 0 0 1 15.6 20H8.4A4.4 4.4 0 0 1 4 15.6V8.4A4.4 4.4 0 0 1 8.4 4Z"),
        stroke(1.8f, "M9.4 9.4L14.6 14.6M14.6 9.4L9.4 14.6"),
    ),
    BetterIcon.APPS to listOf(
        stroke(1.8f, "M6.1 4.3H8.9A1.8 1.8 0 0 1 10.7 6.1V8.9A1.8 1.8 0 0 1 8.9 10.7H6.1A1.8 1.8 0 0 1 4.3 8.9V6.1A1.8 1.8 0 0 1 6.1 4.3Z"),
        stroke(1.8f, "M15.1 4.3H17.9A1.8 1.8 0 0 1 19.7 6.1V8.9A1.8 1.8 0 0 1 17.9 10.7H15.1A1.8 1.8 0 0 1 13.3 8.9V6.1A1.8 1.8 0 0 1 15.1 4.3Z"),
        stroke(1.8f, "M6.1 13.3H8.9A1.8 1.8 0 0 1 10.7 15.1V17.9A1.8 1.8 0 0 1 8.9 19.7H6.1A1.8 1.8 0 0 1 4.3 17.9V15.1A1.8 1.8 0 0 1 6.1 13.3Z"),
        stroke(1.8f, "M15.1 13.3H17.9A1.8 1.8 0 0 1 19.7 15.1V17.9A1.8 1.8 0 0 1 17.9 19.7H15.1A1.8 1.8 0 0 1 13.3 17.9V15.1A1.8 1.8 0 0 1 15.1 13.3Z"),
    ),
    BetterIcon.BACK to listOf(
        stroke(1.8f, "M9 5.8L4 10.8L9 15.8"),
        stroke(1.8f, "M4 10.8H14.6A4.5 4.5 0 0 1 14.6 19.8H12"),
    ),
    BetterIcon.BATTERY to listOf(
        stroke(1.8f, "M5.4 7.5H16.6A2.4 2.4 0 0 1 19 9.9V14.1A2.4 2.4 0 0 1 16.6 16.5H5.4A2.4 2.4 0 0 1 3 14.1V9.9A2.4 2.4 0 0 1 5.4 7.5Z"),
        stroke(1.8f, "M21.4 10.8V13.2"),
        stroke(1.8f, "M6.4 10.6V13.4M9.6 10.6V13.4"),
    ),
    BetterIcon.BELL to listOf(
        stroke(1.8f, "M6 16.5V11A6 6 0 0 1 18 11V16.5L19.4 18.2H4.6Z"),
        stroke(1.8f, "M10.2 20.8H13.8"),
    ),
    BetterIcon.BLUETOOTH to listOf(
        stroke(1.8f, "M7 7.5L17 16.5L12 21V3L17 7.5L7 16.5"),
    ),
    BetterIcon.BLUETOOTH_OFF to listOf(
        stroke(1.8f, "M12 12V21L17 16.5L7 7.5M12 8V3L17 7.5L14.6 9.7M9.4 14.4L7 16.5"),
        stroke(1.8f, "M4.5 4.5L19.5 19.5"),
    ),
    BetterIcon.BOLT to listOf(
        stroke(1.8f, "M13.2 2.8L5.6 13.6H10.7L9.8 21L17.9 9.7H12.6Z"),
    ),
    BetterIcon.CAMERA to listOf(
        stroke(1.8f, "M5.7 7H13.3A2.2 2.2 0 0 1 15.5 9.2V14.8A2.2 2.2 0 0 1 13.3 17H5.7A2.2 2.2 0 0 1 3.5 14.8V9.2A2.2 2.2 0 0 1 5.7 7Z"),
        stroke(1.8f, "M15.5 10.8L20.5 8V16L15.5 13.2"),
    ),
    BetterIcon.CAR to listOf(
        stroke(1.8f, "M5.2 9.2A2.6 2.6 0 0 1 7.6 7.5H16.4A2.6 2.6 0 0 1 18.8 9.2L20.1 12.6C20.7 13 21 13.6 21 14.4V17.5A1 1 0 0 1 20 18.5H18.6A1 1 0 0 1 17.6 17.5V16.8H6.4V17.5A1 1 0 0 1 5.4 18.5H4A1 1 0 0 1 3 17.5V14.4C3 13.6 3.3 13 3.9 12.6Z"),
        stroke(1.8f, "M4.6 12.4H19.4"),
        stroke(1.8f, "M6.8 15.1H8.2M15.8 15.1H17.2"),
    ),
    BetterIcon.CAR_TOP to listOf(
        stroke(1.8f, "M12 3C15 3 16.6 4 16.8 6.4L17 17.4C17 20 15.6 21 12 21C8.4 21 7 20 7 17.4L7.2 6.4C7.4 4 9 3 12 3Z"),
        stroke(1.8f, "M8.6 9C10.6 8 13.4 8 15.4 9M8.8 16.6C10.8 17.4 13.2 17.4 15.2 16.6"),
        stroke(1.8f, "M4.8 8.6L7 8M19.2 8.6L17 8"),
    ),
    BetterIcon.CAR_WINDOW to listOf(
        stroke(1.8f, "M4.5 19V11.5A7 7 0 0 1 11.5 4.5H19.5V19Z"),
        stroke(1.8f, "M4.5 13H19.5"),
        stroke(1.8f, "M12 7V10.6M10.4 9.2L12 10.8L13.6 9.2"),
    ),
    BetterIcon.CHECK to listOf(
        stroke(1.8f, "M5 12.6L9.6 17.2L19 7.4"),
    ),
    BetterIcon.CHEVRON_LEFT to listOf(
        stroke(1.8f, "M14.5 6L8.5 12L14.5 18"),
    ),
    BetterIcon.CHEVRON_RIGHT to listOf(
        stroke(1.8f, "M9.5 6L15.5 12L9.5 18"),
    ),
    BetterIcon.CHIP to listOf(
        stroke(1.8f, "M8.7 6.5H15.3A2.2 2.2 0 0 1 17.5 8.7V15.3A2.2 2.2 0 0 1 15.3 17.5H8.7A2.2 2.2 0 0 1 6.5 15.3V8.7A2.2 2.2 0 0 1 8.7 6.5Z"),
        stroke(1.8f, "M10.8 10H13.2A0.8 0.8 0 0 1 14 10.8V13.2A0.8 0.8 0 0 1 13.2 14H10.8A0.8 0.8 0 0 1 10 13.2V10.8A0.8 0.8 0 0 1 10.8 10Z"),
        stroke(1.8f, "M9.5 6.5V3.5M14.5 6.5V3.5M9.5 20.5V17.5M14.5 20.5V17.5M6.5 9.5H3.5M6.5 14.5H3.5M20.5 9.5H17.5M20.5 14.5H17.5"),
    ),
    BetterIcon.CLOCK to listOf(
        stroke(1.8f, "M3.8 12A8.2 8.2 0 1 0 20.2 12A8.2 8.2 0 1 0 3.8 12Z"),
        stroke(1.8f, "M12 7.4V12L15 14"),
    ),
    BetterIcon.CLOSE to listOf(
        stroke(1.8f, "M6 6L18 18M18 6L6 18"),
    ),
    BetterIcon.CLOUD to listOf(
        stroke(1.8f, "M7.5 18.5H16.5A3.6 3.6 0 0 0 16.9 11.3A5.4 5.4 0 0 0 6.5 12.5A3.05 3.05 0 0 0 7.5 18.5Z"),
    ),
    BetterIcon.CLOUD_SUN to listOf(
        stroke(1.8f, "M7.5 18.5H16.5A3.6 3.6 0 0 0 16.9 11.3A5.4 5.4 0 0 0 6.5 12.5A3.05 3.05 0 0 0 7.5 18.5Z"),
        stroke(1.8f, "M8.4 6.2A3.6 3.6 0 0 0 5 9.6M8.6 3V3.6M4.2 5L4.7 5.4M2.6 9.4H3.2M13 5L12.5 5.4"),
    ),
    BetterIcon.COLLAPSE to listOf(
        stroke(1.8f, "M4.5 9H7.5A1.5 1.5 0 0 0 9 7.5V4.5M19.5 9H16.5A1.5 1.5 0 0 1 15 7.5V4.5M4.5 15H7.5A1.5 1.5 0 0 1 9 16.5V19.5M19.5 15H16.5A1.5 1.5 0 0 0 15 16.5V19.5"),
    ),
    BetterIcon.DATA to listOf(
        stroke(1.8f, "M3.8 12A8.2 8.2 0 1 0 20.2 12A8.2 8.2 0 1 0 3.8 12Z"),
        stroke(1.8f, "M12 12L15.8 8.6"),
        stroke(1.8f, "M6.8 14.6A5.6 5.6 0 0 1 12 6.6"),
    ),
    BetterIcon.EXPAND to listOf(
        stroke(1.8f, "M9 4.5H6A1.5 1.5 0 0 0 4.5 6V9M15 4.5H18A1.5 1.5 0 0 1 19.5 6V9M9 19.5H6A1.5 1.5 0 0 1 4.5 18V15M15 19.5H18A1.5 1.5 0 0 0 19.5 18V15"),
    ),
    BetterIcon.EXTERNAL to listOf(
        stroke(1.8f, "M13.5 4.5H19.5V10.5M19.5 4.5L11 13"),
        stroke(1.8f, "M10 6H6.5A2 2 0 0 0 4.5 8V17.5A2 2 0 0 0 6.5 19.5H16A2 2 0 0 0 18 17.5V14"),
    ),
    BetterIcon.FOG to listOf(
        stroke(1.8f, "M7.5 12.5H16.5A3.6 3.6 0 0 0 16.9 5.6A5.4 5.4 0 0 0 6.5 6.8A2.9 2.9 0 0 0 7.5 12.5Z"),
        stroke(1.8f, "M5 16.2H19M7.5 19.8H16.5"),
    ),
    BetterIcon.GRIP to listOf(
        fill("M7.5 6A1.5 1.5 0 1 0 10.5 6A1.5 1.5 0 1 0 7.5 6ZM13.5 6A1.5 1.5 0 1 0 16.5 6A1.5 1.5 0 1 0 13.5 6ZM7.5 12A1.5 1.5 0 1 0 10.5 12A1.5 1.5 0 1 0 7.5 12ZM13.5 12A1.5 1.5 0 1 0 16.5 12A1.5 1.5 0 1 0 13.5 12ZM7.5 18A1.5 1.5 0 1 0 10.5 18A1.5 1.5 0 1 0 7.5 18ZM13.5 18A1.5 1.5 0 1 0 16.5 18A1.5 1.5 0 1 0 13.5 18Z"),
    ),
    BetterIcon.HAND to listOf(
        stroke(1.8f, "M9 12.5V6A1.5 1.5 0 0 1 12 6V11M12 10.6A1.5 1.5 0 0 1 15 10.6V12M15 11.8A1.5 1.5 0 0 1 18 11.8V15.5A5 5 0 0 1 13 20.5H12.2A5 5 0 0 1 8.3 18.6L5.2 14.6A1.5 1.5 0 0 1 7.5 12.7L9 14.2"),
    ),
    BetterIcon.HOME to listOf(
        stroke(1.8f, "M4 11.2L12 4.5L20 11.2V18.5A1.5 1.5 0 0 1 18.5 20H5.5A1.5 1.5 0 0 1 4 18.5Z"),
        stroke(1.8f, "M9.5 20V14.5H14.5V20"),
    ),
    BetterIcon.ICON_PACK to listOf(
        stroke(1.8f, "M12 3.8L20.5 8.4L12 13L3.5 8.4Z"),
        stroke(1.8f, "M3.8 12.4L12 16.8L20.2 12.4"),
        stroke(1.8f, "M3.8 16.2L12 20.6L20.2 16.2"),
    ),
    BetterIcon.IMAGE to listOf(
        stroke(1.8f, "M6 5H18A2.5 2.5 0 0 1 20.5 7.5V16.5A2.5 2.5 0 0 1 18 19H6A2.5 2.5 0 0 1 3.5 16.5V7.5A2.5 2.5 0 0 1 6 5Z"),
        stroke(1.8f, "M4 16.5L8.8 12L12.2 15L15 12.6L20 16.8"),
        fill("M14 9.2A1.4 1.4 0 1 0 16.8 9.2A1.4 1.4 0 1 0 14 9.2Z"),
    ),
    BetterIcon.KEY to listOf(
        stroke(1.8f, "M4 15.5A4 4 0 1 0 12 15.5A4 4 0 1 0 4 15.5Z"),
        stroke(1.8f, "M10.9 12.6L19.5 4M15.4 8.1L18.4 11.1"),
    ),
    BetterIcon.LAYOUT to listOf(
        stroke(1.8f, "M6 5H18A2.5 2.5 0 0 1 20.5 7.5V16.5A2.5 2.5 0 0 1 18 19H6A2.5 2.5 0 0 1 3.5 16.5V7.5A2.5 2.5 0 0 1 6 5Z"),
        stroke(1.8f, "M9.2 5V19"),
    ),
    BetterIcon.LOCK to listOf(
        stroke(1.8f, "M7.9 10.5H16.1A2.4 2.4 0 0 1 18.5 12.9V17.6A2.4 2.4 0 0 1 16.1 20H7.9A2.4 2.4 0 0 1 5.5 17.6V12.9A2.4 2.4 0 0 1 7.9 10.5Z"),
        stroke(1.8f, "M8.5 10.5V8A3.5 3.5 0 0 1 15.5 8V10.5"),
    ),
    BetterIcon.MAP to listOf(
        stroke(1.8f, "M9 5L3.8 7V19.4L9 17.4L15 19.4L20.2 17.4V5L15 7Z"),
        stroke(1.8f, "M9 5V17.4M15 7V19.4"),
    ),
    BetterIcon.MINUS to listOf(
        stroke(1.8f, "M5 12H19"),
    ),
    BetterIcon.MONOCHROME to listOf(
        stroke(1.8f, "M4 12A8 8 0 1 0 20 12A8 8 0 1 0 4 12Z"),
        fill("M12 4A8 8 0 0 1 12 20Z"),
    ),
    BetterIcon.MOON to listOf(
        stroke(1.8f, "M19 14.5A7.5 7.5 0 0 1 9.5 5A7.5 7.5 0 1 0 19 14.5Z"),
    ),
    BetterIcon.MUSIC to listOf(
        stroke(1.8f, "M9 17.6V6.4L19 4.4V15.6"),
        stroke(1.8f, "M4.2 17.6A2.4 2.4 0 1 0 9 17.6A2.4 2.4 0 1 0 4.2 17.6Z"),
        stroke(1.8f, "M14.2 15.6A2.4 2.4 0 1 0 19 15.6A2.4 2.4 0 1 0 14.2 15.6Z"),
    ),
    BetterIcon.NETWORKS to listOf(
        stroke(1.8f, "M2.8 8.4A9 9 0 0 1 14 8.4"),
        stroke(1.8f, "M5.4 11.5A5 5 0 0 1 11.4 11.5"),
        stroke(1.8f, "M14.4 12.6L20.4 18L17.4 20.8V9.8L20.4 12.6L14.4 18"),
        fill("M7.1 14.8A1.3 1.3 0 1 0 9.7 14.8A1.3 1.3 0 1 0 7.1 14.8Z"),
    ),
    BetterIcon.NEXT to listOf(
        fill("M6 6.3C6 5.6 6.8 5.2 7.4 5.6L15 11.1C15.6 11.5 15.6 12.5 15 12.9L7.4 18.4C6.8 18.8 6 18.4 6 17.7Z"),
        stroke(1.8f, "M18 5.8V18.2"),
    ),
    BetterIcon.NO_DATA to listOf(
        stroke(1.8f, "M9 17.5H7.5A3.05 3.05 0 0 1 6.5 11.5C6.6 10.9 6.7 10.3 7 9.8M9.6 7.4A5.4 5.4 0 0 1 16.9 10.3A3.6 3.6 0 0 1 19.2 15.9"),
        stroke(1.8f, "M4.5 4.5L19.5 19.5"),
        stroke(1.8f, "M12 17.5H15.4"),
    ),
    BetterIcon.PALETTE to listOf(
        stroke(1.8f, "M12 3.5S18.2 9.8 18.2 14A6.2 6.2 0 0 1 5.8 14C5.8 9.8 12 3.5 12 3.5Z"),
        stroke(1.8f, "M9 14A3 3 0 0 0 12 17"),
    ),
    BetterIcon.PAUSE to listOf(
        fill("M7.8 5H9.2A1.3 1.3 0 0 1 10.5 6.3V17.7A1.3 1.3 0 0 1 9.2 19H7.8A1.3 1.3 0 0 1 6.5 17.7V6.3A1.3 1.3 0 0 1 7.8 5ZM14.8 5H16.2A1.3 1.3 0 0 1 17.5 6.3V17.7A1.3 1.3 0 0 1 16.2 19H14.8A1.3 1.3 0 0 1 13.5 17.7V6.3A1.3 1.3 0 0 1 14.8 5Z"),
    ),
    BetterIcon.PENCIL to listOf(
        stroke(1.8f, "M4.5 19.5L5.4 15.4L15.6 5.2A1.7 1.7 0 0 1 18 5.2L18.8 6A1.7 1.7 0 0 1 18.8 8.4L8.6 18.6Z"),
        stroke(1.8f, "M13.4 7.4L16.6 10.6"),
    ),
    BetterIcon.PHONE to listOf(
        stroke(1.8f, "M6 4H9L10.5 8L8.5 9.5A11 11 0 0 0 14.5 15.5L16 13.5L20 15V18A2 2 0 0 1 18 20A15 15 0 0 1 4 6A2 2 0 0 1 6 4Z"),
    ),
    BetterIcon.PIN to listOf(
        stroke(1.8f, "M9 4H15L14.4 10L17.5 13.5H6.5L9.6 10Z"),
        stroke(1.8f, "M12 13.5V20.5"),
    ),
    BetterIcon.PLACE to listOf(
        stroke(1.8f, "M12 21S18 15.5 18 10.5A6 6 0 1 0 6 10.5C6 15.5 12 21 12 21Z"),
        stroke(1.8f, "M9.8 10.5A2.2 2.2 0 1 0 14.2 10.5A2.2 2.2 0 1 0 9.8 10.5Z"),
    ),
    BetterIcon.PLAY to listOf(
        fill("M8 5.4C8 4.6 8.8 4.2 9.5 4.6L19 10.9C19.8 11.4 19.8 12.6 19 13.1L9.5 19.4C8.8 19.8 8 19.4 8 18.6Z"),
    ),
    BetterIcon.PLUS to listOf(
        stroke(1.8f, "M12 5V19M5 12H19"),
    ),
    BetterIcon.PREV to listOf(
        fill("M18 6.3C18 5.6 17.2 5.2 16.6 5.6L9 11.1C8.4 11.5 8.4 12.5 9 12.9L16.6 18.4C17.2 18.8 18 18.4 18 17.7Z"),
        stroke(1.8f, "M6 5.8V18.2"),
    ),
    BetterIcon.RAIN to listOf(
        stroke(1.8f, "M7.5 15.5H16.5A3.6 3.6 0 0 0 16.9 8.3A5.4 5.4 0 0 0 6.5 9.5A3.05 3.05 0 0 0 7.5 15.5Z"),
        stroke(1.8f, "M8.8 18.4L8 20.8M12.6 18.4L11.8 20.8M16.4 18.4L15.6 20.8"),
    ),
    BetterIcon.RESET to listOf(
        stroke(1.8f, "M4 9.5H14.5A5 5 0 0 1 14.5 19.5H8"),
        stroke(1.8f, "M8 5.5L4 9.5L8 13.5"),
    ),
    BetterIcon.RESTART to listOf(
        stroke(1.8f, "M19 12A7 7 0 1 1 16.8 6.9M19 4V8H15"),
    ),
    BetterIcon.ROUTE to listOf(
        stroke(1.8f, "M12 3.5L18.6 19.5L12 15.7L5.4 19.5Z"),
    ),
    BetterIcon.SCREEN_OFF to listOf(
        stroke(1.8f, "M5.9 5H18.1A2.4 2.4 0 0 1 20.5 7.4V14.6A2.4 2.4 0 0 1 18.1 17H5.9A2.4 2.4 0 0 1 3.5 14.6V7.4A2.4 2.4 0 0 1 5.9 5Z"),
        stroke(1.8f, "M9 20.5H15"),
        stroke(1.8f, "M9.6 8.6L14.4 13.4M14.4 8.6L9.6 13.4"),
    ),
    BetterIcon.SEARCH to listOf(
        stroke(1.8f, "M4.5 11A6.5 6.5 0 1 0 17.5 11A6.5 6.5 0 1 0 4.5 11Z"),
        stroke(1.8f, "M16 16L20 20"),
    ),
    BetterIcon.SEAT_HEAT to listOf(
        stroke(1.8f, "M7.2 4.5C6.2 4.7 5.7 5.5 5.9 6.5L7.4 13.4A2 2 0 0 0 9.4 15H15.5A1.8 1.8 0 0 1 15.5 18.6H8.5"),
        stroke(1.8f, "M12.4 4.2C11.2 5.6 13.6 6.9 12.4 8.3M16.4 4.2C15.2 5.6 17.6 6.9 16.4 8.3"),
    ),
    BetterIcon.SETTINGS to listOf(
        stroke(1.8f, "M4 7H12.8M17.2 7H20M4 12H6.8M11.2 12H20M4 17H14.8M19.2 17H20"),
        stroke(1.8f, "M12.8 7A2.2 2.2 0 1 0 17.2 7A2.2 2.2 0 1 0 12.8 7Z"),
        stroke(1.8f, "M6.8 12A2.2 2.2 0 1 0 11.2 12A2.2 2.2 0 1 0 6.8 12Z"),
        stroke(1.8f, "M14.8 17A2.2 2.2 0 1 0 19.2 17A2.2 2.2 0 1 0 14.8 17Z"),
    ),
    BetterIcon.SHADE to listOf(
        stroke(1.8f, "M6 4.5H18A2 2 0 0 1 20 6.5V15A2 2 0 0 1 18 17H6A2 2 0 0 1 4 15V6.5A2 2 0 0 1 6 4.5Z"),
        stroke(1.8f, "M4 8.6H20M4 12.8H20M12 17V20.4"),
    ),
    BetterIcon.SNOW to listOf(
        stroke(1.8f, "M7.5 15.5H16.5A3.6 3.6 0 0 0 16.9 8.3A5.4 5.4 0 0 0 6.5 9.5A3.05 3.05 0 0 0 7.5 15.5Z"),
        fill("M7.25 19A1.25 1.25 0 1 0 9.75 19A1.25 1.25 0 1 0 7.25 19ZM10.75 20.4A1.25 1.25 0 1 0 13.25 20.4A1.25 1.25 0 1 0 10.75 20.4ZM14.25 19A1.25 1.25 0 1 0 16.75 19A1.25 1.25 0 1 0 14.25 19Z"),
    ),
    BetterIcon.SPLIT to listOf(
        stroke(1.8f, "M6 5H18A2.5 2.5 0 0 1 20.5 7.5V16.5A2.5 2.5 0 0 1 18 19H6A2.5 2.5 0 0 1 3.5 16.5V7.5A2.5 2.5 0 0 1 6 5Z"),
        stroke(1.8f, "M12 5V19"),
    ),
    BetterIcon.STATION to listOf(
        stroke(1.8f, "M6 4H11A2 2 0 0 1 13 6V18A2 2 0 0 1 11 20H6A2 2 0 0 1 4 18V6A2 2 0 0 1 6 4Z"),
        stroke(1.8f, "M2.8 20H14.2"),
        stroke(1.8f, "M13 10.5H14.6A1.9 1.9 0 0 1 16.5 12.4V16A1.75 1.75 0 0 0 20 16V9.6L17.4 7"),
        stroke(1.8f, "M9.1 7.8L7 11.6H10L7.9 15.4"),
    ),
    BetterIcon.STEERING_HEAT to listOf(
        stroke(1.8f, "M4.6 13A7.4 7.4 0 1 0 19.4 13A7.4 7.4 0 1 0 4.6 13Z"),
        stroke(1.8f, "M9.9 13A2.1 2.1 0 1 0 14.1 13A2.1 2.1 0 1 0 9.9 13Z"),
        stroke(1.8f, "M4.9 11.6H10M14 11.6H19.1M12 15.1V20.4"),
        stroke(1.8f, "M9.6 1.6C8.6 2.6 10.6 3.2 9.6 4.2M14.4 1.6C13.4 2.6 15.4 3.2 14.4 4.2"),
    ),
    BetterIcon.STORM to listOf(
        stroke(1.8f, "M7.5 15.5H16.5A3.6 3.6 0 0 0 16.9 8.3A5.4 5.4 0 0 0 6.5 9.5A3.05 3.05 0 0 0 7.5 15.5Z"),
        stroke(1.8f, "M12.8 13L10.4 17H13.6L11.2 21"),
    ),
    BetterIcon.SUN to listOf(
        stroke(1.8f, "M8 12A4 4 0 1 0 16 12A4 4 0 1 0 8 12Z"),
        stroke(1.8f, "M12 3V5M12 19V21M3 12H5M19 12H21M5.6 5.6L7 7M17 17L18.4 18.4M5.6 18.4L7 17M17 7L18.4 5.6"),
    ),
    BetterIcon.SWAP_SIDES to listOf(
        stroke(1.8f, "M4 8.5H18.5M15 5L18.5 8.5L15 12"),
        stroke(1.8f, "M20 15.5H5.5M9 12L5.5 15.5L9 19"),
    ),
    BetterIcon.TERMINAL to listOf(
        stroke(1.8f, "M6 5H18A2.5 2.5 0 0 1 20.5 7.5V16.5A2.5 2.5 0 0 1 18 19H6A2.5 2.5 0 0 1 3.5 16.5V7.5A2.5 2.5 0 0 1 6 5Z"),
        stroke(1.8f, "M7.4 9.6L10.4 12L7.4 14.4M12.8 14.6H16.4"),
    ),
    BetterIcon.TRASH to listOf(
        stroke(1.8f, "M4.5 7H19.5M9.5 7V4.8H14.5V7"),
        stroke(1.8f, "M6.5 7L7.3 18.2A1.8 1.8 0 0 0 9.1 19.8H14.9A1.8 1.8 0 0 0 16.7 18.2L17.5 7"),
    ),
    BetterIcon.TRIP to listOf(
        stroke(1.8f, "M4.2 18A2.3 2.3 0 1 0 8.8 18A2.3 2.3 0 1 0 4.2 18Z"),
        stroke(1.8f, "M15.2 6A2.3 2.3 0 1 0 19.8 6A2.3 2.3 0 1 0 15.2 6Z"),
        stroke(1.8f, "M8.8 18H15.4A3 3 0 0 0 15.4 12H8.6A3 3 0 0 1 8.6 6H15.2"),
    ),
    BetterIcon.TRUNK to listOf(
        stroke(1.8f, "M3.5 16.8V13.4L5.4 9H12.6L16.6 13L20 14V16.8Z"),
        stroke(1.8f, "M12.6 9L16.4 4.6"),
        stroke(1.8f, "M5.5 17.2A1.9 1.9 0 1 0 9.3 17.2A1.9 1.9 0 1 0 5.5 17.2Z"),
        stroke(1.8f, "M14.5 17.2A1.9 1.9 0 1 0 18.3 17.2A1.9 1.9 0 1 0 14.5 17.2Z"),
    ),
    BetterIcon.TYRE to listOf(
        stroke(1.8f, "M3.8 12A8.2 8.2 0 1 0 20.2 12A8.2 8.2 0 1 0 3.8 12Z"),
        stroke(1.8f, "M8.4 12A3.6 3.6 0 1 0 15.6 12A3.6 3.6 0 1 0 8.4 12Z"),
    ),
    BetterIcon.UNPLUGGED to listOf(
        stroke(1.8f, "M8 3.5V7.5M14 3.5V7.5"),
        stroke(1.8f, "M5.5 7.5H16.5V10.5A5.5 5.5 0 0 1 11 16A5.5 5.5 0 0 1 5.5 10.5Z"),
        stroke(1.8f, "M11 16V20.5"),
        stroke(1.8f, "M17 16L21 20M21 16L17 20"),
    ),
    BetterIcon.WIDGET to listOf(
        stroke(1.8f, "M5.9 4H9.1A1.9 1.9 0 0 1 11 5.9V9.1A1.9 1.9 0 0 1 9.1 11H5.9A1.9 1.9 0 0 1 4 9.1V5.9A1.9 1.9 0 0 1 5.9 4Z"),
        stroke(1.8f, "M14.5 4H18.5A1.5 1.5 0 0 1 20 5.5V6.5A1.5 1.5 0 0 1 18.5 8H14.5A1.5 1.5 0 0 1 13 6.5V5.5A1.5 1.5 0 0 1 14.5 4Z"),
        stroke(1.8f, "M14.9 11H18.1A1.9 1.9 0 0 1 20 12.9V18.1A1.9 1.9 0 0 1 18.1 20H14.9A1.9 1.9 0 0 1 13 18.1V12.9A1.9 1.9 0 0 1 14.9 11Z"),
        stroke(1.8f, "M5.9 14H9.1A1.9 1.9 0 0 1 11 15.9V18.1A1.9 1.9 0 0 1 9.1 20H5.9A1.9 1.9 0 0 1 4 18.1V15.9A1.9 1.9 0 0 1 5.9 14Z"),
    ),
    BetterIcon.WIFI to listOf(
        stroke(1.8f, "M3.2 9.6A12.4 12.4 0 0 1 20.8 9.6"),
        stroke(1.8f, "M6.4 13A7.9 7.9 0 0 1 17.6 13"),
        stroke(1.8f, "M9.6 16.3A3.4 3.4 0 0 1 14.4 16.3"),
        fill("M10.7 19.4A1.3 1.3 0 1 0 13.3 19.4A1.3 1.3 0 1 0 10.7 19.4Z"),
    ),
    BetterIcon.WIFI_OFF to listOf(
        stroke(1.8f, "M3.2 9.6A12.4 12.4 0 0 1 20.8 9.6"),
        stroke(1.8f, "M6.4 13A7.9 7.9 0 0 1 17.6 13"),
        stroke(1.8f, "M9.6 16.3A3.4 3.4 0 0 1 14.4 16.3"),
        stroke(1.8f, "M4.5 4.5L19.5 19.5"),
        fill("M10.7 19.4A1.3 1.3 0 1 0 13.3 19.4A1.3 1.3 0 1 0 10.7 19.4Z"),
    ),
    BetterIcon.WIND to listOf(
        stroke(1.8f, "M3 9.2H13.4A2.5 2.5 0 1 0 10.9 6.7M3 13H17.9A2.5 2.5 0 1 1 15.4 15.5M3 16.8H9.8"),
    ),
    BetterIcon.WINDOW to listOf(
        stroke(1.8f, "M6 5H18A2.5 2.5 0 0 1 20.5 7.5V16.5A2.5 2.5 0 0 1 18 19H6A2.5 2.5 0 0 1 3.5 16.5V7.5A2.5 2.5 0 0 1 6 5Z"),
        stroke(1.8f, "M3.5 9.2H20.5"),
    ),
)
