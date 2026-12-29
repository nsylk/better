@file:Suppress("ktlint:standard:max-line-length", "MaxLineLength")

// Собрано core/design/tools/generate_icons.py из design/icons. Руками не править.
package dev.better.core.design.icon

internal val HyperIcons: Map<BetterIcon, List<IconShape>> = mapOf(
    BetterIcon.ALERT to listOf(
        fill("M12 3.2L21.6 19A1.2 1.2 0 0 1 20.6 20.8H3.4A1.2 1.2 0 0 1 2.4 19ZM10.9 9.4V14.2H13.1V9.4ZM10.75 17A1.25 1.25 0 1 0 13.25 17A1.25 1.25 0 1 0 10.75 17Z"),
    ),
    BetterIcon.APP_CRASH to listOf(
        fill("M8.4 3.4H15.6A5 5 0 0 1 20.6 8.4V15.6A5 5 0 0 1 15.6 20.6H8.4A5 5 0 0 1 3.4 15.6V8.4A5 5 0 0 1 8.4 3.4ZM9.5 8.1L8.1 9.5L10.6 12L8.1 14.5L9.5 15.9L12 13.4L14.5 15.9L15.9 14.5L13.4 12L15.9 9.5L14.5 8.1L12 10.6Z"),
    ),
    BetterIcon.APPS to listOf(
        fill("M6.9 3.8H8.1A3.1 3.1 0 0 1 11.2 6.9V8.1A3.1 3.1 0 0 1 8.1 11.2H6.9A3.1 3.1 0 0 1 3.8 8.1V6.9A3.1 3.1 0 0 1 6.9 3.8Z"),
        fill("M15.9 3.8H17.1A3.1 3.1 0 0 1 20.2 6.9V8.1A3.1 3.1 0 0 1 17.1 11.2H15.9A3.1 3.1 0 0 1 12.8 8.1V6.9A3.1 3.1 0 0 1 15.9 3.8Z"),
        fill("M6.9 12.8H8.1A3.1 3.1 0 0 1 11.2 15.9V17.1A3.1 3.1 0 0 1 8.1 20.2H6.9A3.1 3.1 0 0 1 3.8 17.1V15.9A3.1 3.1 0 0 1 6.9 12.8Z"),
        fill("M15.9 12.8H17.1A3.1 3.1 0 0 1 20.2 15.9V17.1A3.1 3.1 0 0 1 17.1 20.2H15.9A3.1 3.1 0 0 1 12.8 17.1V15.9A3.1 3.1 0 0 1 15.9 12.8Z"),
    ),
    BetterIcon.BACK to listOf(
        stroke(2.2f, "M9 5.8L4 10.8L9 15.8"),
        stroke(2.2f, "M4 10.8H14.6A4.5 4.5 0 0 1 14.6 19.8H12"),
    ),
    BetterIcon.BATTERY to listOf(
        fill("M5.8 6.8H16.2A3.2 3.2 0 0 1 19.4 10V14A3.2 3.2 0 0 1 16.2 17.2H5.8A3.2 3.2 0 0 1 2.6 14V10A3.2 3.2 0 0 1 5.8 6.8Z"),
        stroke(2.2f, "M21.6 10.6V13.4"),
    ),
    BetterIcon.BELL to listOf(
        fill("M5.6 16.5V11A6.4 6.4 0 0 1 18.4 11V16.5L20 18.6H4Z"),
        stroke(2.2f, "M10.4 21H13.6"),
    ),
    BetterIcon.BLUETOOTH to listOf(
        stroke(2.2f, "M7 7.5L17 16.5L12 21V3L17 7.5L7 16.5"),
    ),
    BetterIcon.BLUETOOTH_OFF to listOf(
        stroke(2.2f, "M12 12V21L17 16.5L7 7.5M12 8V3L17 7.5L14.6 9.7M9.4 14.4L7 16.5"),
        stroke(2.2f, "M4.5 4.5L19.5 19.5"),
    ),
    BetterIcon.BOLT to listOf(
        fill("M13.2 2.8L5.6 13.6H10.7L9.8 21L17.9 9.7H12.6Z"),
        stroke(2.2f, "M13.2 2.8L5.6 13.6H10.7L9.8 21L17.9 9.7H12.6Z"),
    ),
    BetterIcon.CAMERA to listOf(
        fill("M5.8 6.4H12.6A3 3 0 0 1 15.6 9.4V14.6A3 3 0 0 1 12.6 17.6H5.8A3 3 0 0 1 2.8 14.6V9.4A3 3 0 0 1 5.8 6.4Z"),
        fill("M17 10.6L21.4 8V16L17 13.4Z"),
    ),
    BetterIcon.CAR to listOf(
        fill("M5.2 9.2A2.6 2.6 0 0 1 7.6 7.5H16.4A2.6 2.6 0 0 1 18.8 9.2L20.1 12.6C20.7 13 21 13.6 21 14.4V17.5A1 1 0 0 1 20 18.5H18.6A1 1 0 0 1 17.6 17.5V16.8H6.4V17.5A1 1 0 0 1 5.4 18.5H4A1 1 0 0 1 3 17.5V14.4C3 13.6 3.3 13 3.9 12.6ZM6.9 12L7.8 9.7H16.2L17.1 12ZM5.9 14.6A1 1 0 1 0 7.9 14.6A1 1 0 1 0 5.9 14.6ZM16.1 14.6A1 1 0 1 0 18.1 14.6A1 1 0 1 0 16.1 14.6Z"),
    ),
    BetterIcon.CAR_TOP to listOf(
        fill("M12 2.6C15.4 2.6 17 3.8 17.2 6.4L17.4 17.4C17.4 20.2 15.8 21.4 12 21.4C8.2 21.4 6.6 20.2 6.6 17.4L6.8 6.4C7 3.8 8.6 2.6 12 2.6ZM8.8 10.4L9.4 12H14.6L15.2 10.4C13.2 9.4 10.8 9.4 8.8 10.4ZM9.2 17.6C11 18.4 13 18.4 14.8 17.6L14.4 16.2H9.6Z"),
        stroke(2.2f, "M4.6 8.4L6.8 7.8M19.4 8.4L17.2 7.8"),
    ),
    BetterIcon.CAR_WINDOW to listOf(
        fill("M4 12V11.4A7.4 7.4 0 0 1 11.4 4H20V12ZM4 14.2H20V19.6H4Z"),
    ),
    BetterIcon.CHECK to listOf(
        stroke(2.2f, "M5 12.6L9.6 17.2L19 7.4"),
    ),
    BetterIcon.CHEVRON_LEFT to listOf(
        stroke(2.2f, "M14.5 6L8.5 12L14.5 18"),
    ),
    BetterIcon.CHEVRON_RIGHT to listOf(
        stroke(2.2f, "M9.5 6L15.5 12L9.5 18"),
    ),
    BetterIcon.CHIP to listOf(
        fill("M8.6 5.6H15.4A3 3 0 0 1 18.4 8.6V15.4A3 3 0 0 1 15.4 18.4H8.6A3 3 0 0 1 5.6 15.4V8.6A3 3 0 0 1 8.6 5.6ZM10.8 9.6H13.2A1.2 1.2 0 0 1 14.4 10.8V13.2A1.2 1.2 0 0 1 13.2 14.4H10.8A1.2 1.2 0 0 1 9.6 13.2V10.8A1.2 1.2 0 0 1 10.8 9.6Z"),
        stroke(2.2f, "M9.5 5V3.4M14.5 5V3.4M9.5 20.6V19M14.5 20.6V19M5 9.5H3.4M5 14.5H3.4M20.6 9.5H19M20.6 14.5H19"),
    ),
    BetterIcon.CLOCK to listOf(
        fill("M3 12A9 9 0 1 0 21 12A9 9 0 1 0 3 12ZM11 6.8V12.6L15 15.2L16.1 13.5L13 11.5V6.8Z"),
    ),
    BetterIcon.CLOSE to listOf(
        stroke(2.2f, "M6 6L18 18M18 6L6 18"),
    ),
    BetterIcon.CLOUD to listOf(
        fill("M7.5 18.5H16.5A3.6 3.6 0 0 0 16.9 11.3A5.4 5.4 0 0 0 6.5 12.5A3.05 3.05 0 0 0 7.5 18.5Z"),
        stroke(2.2f, "M7.5 18.5H16.5A3.6 3.6 0 0 0 16.9 11.3A5.4 5.4 0 0 0 6.5 12.5A3.05 3.05 0 0 0 7.5 18.5Z"),
    ),
    BetterIcon.CLOUD_SUN to listOf(
        fill("M7.5 18.5H16.5A3.6 3.6 0 0 0 16.9 11.3A5.4 5.4 0 0 0 6.5 12.5A3.05 3.05 0 0 0 7.5 18.5Z"),
        stroke(2.2f, "M7.5 18.5H16.5A3.6 3.6 0 0 0 16.9 11.3A5.4 5.4 0 0 0 6.5 12.5A3.05 3.05 0 0 0 7.5 18.5Z"),
        stroke(2.2f, "M8.2 5.6A3.8 3.8 0 0 0 4.4 9M8.6 2.4V2.8M3.6 4.4L4 4.8M1.8 9.2H2.2"),
    ),
    BetterIcon.COLLAPSE to listOf(
        stroke(2.2f, "M4.5 9H7.5A1.5 1.5 0 0 0 9 7.5V4.5M19.5 9H16.5A1.5 1.5 0 0 1 15 7.5V4.5M4.5 15H7.5A1.5 1.5 0 0 1 9 16.5V19.5M19.5 15H16.5A1.5 1.5 0 0 0 15 16.5V19.5"),
    ),
    BetterIcon.DATA to listOf(
        fill("M3 12A9 9 0 1 0 21 12A9 9 0 1 0 3 12ZM12.9 13L16.9 9.4L15.4 7.8L11.3 11.3A1.3 1.3 0 0 0 12.9 13ZM5.8 13.4H7.6A4.6 4.6 0 0 1 12 7.4V5.6A6.4 6.4 0 0 0 5.8 13.4Z"),
    ),
    BetterIcon.EXPAND to listOf(
        stroke(2.2f, "M9 4.5H6A1.5 1.5 0 0 0 4.5 6V9M15 4.5H18A1.5 1.5 0 0 1 19.5 6V9M9 19.5H6A1.5 1.5 0 0 1 4.5 18V15M15 19.5H18A1.5 1.5 0 0 0 19.5 18V15"),
    ),
    BetterIcon.EXTERNAL to listOf(
        stroke(2.2f, "M13.5 4.5H19.5V10.5M19.5 4.5L11 13"),
        stroke(2.2f, "M10 6H6.5A2 2 0 0 0 4.5 8V17.5A2 2 0 0 0 6.5 19.5H16A2 2 0 0 0 18 17.5V14"),
    ),
    BetterIcon.FOG to listOf(
        fill("M7.5 12.5H16.5A3.6 3.6 0 0 0 16.9 5.6A5.4 5.4 0 0 0 6.5 6.8A2.9 2.9 0 0 0 7.5 12.5Z"),
        stroke(2.2f, "M5 16.4H19M7.5 20H16.5"),
    ),
    BetterIcon.GRIP to listOf(
        fill("M7.5 6A1.5 1.5 0 1 0 10.5 6A1.5 1.5 0 1 0 7.5 6ZM13.5 6A1.5 1.5 0 1 0 16.5 6A1.5 1.5 0 1 0 13.5 6ZM7.5 12A1.5 1.5 0 1 0 10.5 12A1.5 1.5 0 1 0 7.5 12ZM13.5 12A1.5 1.5 0 1 0 16.5 12A1.5 1.5 0 1 0 13.5 12ZM7.5 18A1.5 1.5 0 1 0 10.5 18A1.5 1.5 0 1 0 7.5 18ZM13.5 18A1.5 1.5 0 1 0 16.5 18A1.5 1.5 0 1 0 13.5 18Z"),
    ),
    BetterIcon.HAND to listOf(
        fill("M9 13.6V5.6A1.7 1.7 0 0 1 12.4 5.6V9.4A1.7 1.7 0 0 1 15.4 10.4A1.7 1.7 0 0 1 18.6 11.6V15.4A5.4 5.4 0 0 1 13.2 20.8H12.2A5.4 5.4 0 0 1 8 18.8L4.9 14.8A1.7 1.7 0 0 1 7.5 12.5Z"),
    ),
    BetterIcon.HOME to listOf(
        fill("M4 11.2L12 4.5L20 11.2V18.5A1.5 1.5 0 0 1 18.5 20H14.6V15H9.4V20H5.5A1.5 1.5 0 0 1 4 18.5Z"),
        stroke(2.2f, "M3.6 11.4L12 4.4L20.4 11.4"),
    ),
    BetterIcon.ICON_PACK to listOf(
        fill("M12 3.2L21 8.2L12 13.2L3 8.2Z"),
        stroke(2.2f, "M3.8 12.6L12 17L20.2 12.6"),
        stroke(2.2f, "M3.8 16.6L12 21L20.2 16.6"),
    ),
    BetterIcon.IMAGE to listOf(
        fill("M6 4.5H18A2.8 2.8 0 0 1 20.8 7.3V16.7A2.8 2.8 0 0 1 18 19.5H6A2.8 2.8 0 0 1 3.2 16.7V7.3A2.8 2.8 0 0 1 6 4.5ZM13.8 9.2A1.6 1.6 0 1 0 17 9.2A1.6 1.6 0 1 0 13.8 9.2ZM5.6 16.8L9 12.6L12 15.4L14.2 13.4L18.4 16.8Z"),
    ),
    BetterIcon.KEY to listOf(
        fill("M3 15.4A5 5 0 1 0 13 15.4A5 5 0 1 0 3 15.4ZM6.2 15.4A1.8 1.8 0 1 0 9.8 15.4A1.8 1.8 0 1 0 6.2 15.4Z"),
        stroke(2.2f, "M11.4 12L19.4 4M15.6 7.9L18.4 10.7"),
    ),
    BetterIcon.LAYOUT to listOf(
        fill("M6 4.5H8.2V19.5H6A2.8 2.8 0 0 1 3.2 16.7V7.3A2.8 2.8 0 0 1 6 4.5ZM10.2 4.5H18A2.8 2.8 0 0 1 20.8 7.3V16.7A2.8 2.8 0 0 1 18 19.5H10.2Z"),
    ),
    BetterIcon.LOCK to listOf(
        fill("M8 10.2H16A3 3 0 0 1 19 13.2V17.5A3 3 0 0 1 16 20.5H8A3 3 0 0 1 5 17.5V13.2A3 3 0 0 1 8 10.2Z"),
        stroke(2.2f, "M8.4 10.4V8A3.6 3.6 0 0 1 15.6 8V10.4"),
    ),
    BetterIcon.MAP to listOf(
        fill("M8 4.4L3.6 6.1A1 1 0 0 0 3 7V18.6A1 1 0 0 0 4.3 19.6L8 18.2ZM10 4.4V18.2L14 19.6V5.8ZM16 5.8V19.6L20.4 17.9A1 1 0 0 0 21 17V5.4A1 1 0 0 0 19.7 4.4Z"),
    ),
    BetterIcon.MINUS to listOf(
        stroke(2.2f, "M5 12H19"),
    ),
    BetterIcon.MONOCHROME to listOf(
        stroke(2.2f, "M4 12A8 8 0 1 0 20 12A8 8 0 1 0 4 12Z"),
        fill("M12 4A8 8 0 0 1 12 20Z"),
    ),
    BetterIcon.MOON to listOf(
        fill("M19 14.5A7.5 7.5 0 0 1 9.5 5A7.5 7.5 0 1 0 19 14.5Z"),
        stroke(2.2f, "M19 14.5A7.5 7.5 0 0 1 9.5 5A7.5 7.5 0 1 0 19 14.5Z"),
    ),
    BetterIcon.MUSIC to listOf(
        fill("M3.4 17.6A3 3 0 1 0 9.4 17.6A3 3 0 1 0 3.4 17.6Z"),
        fill("M13.4 15.6A3 3 0 1 0 19.4 15.6A3 3 0 1 0 13.4 15.6Z"),
        stroke(2.2f, "M9.2 17.4V6.4L19.2 4.4V15.4"),
    ),
    BetterIcon.NETWORKS to listOf(
        stroke(2.2f, "M2.8 8.4A9 9 0 0 1 14 8.4"),
        stroke(2.2f, "M5.4 11.5A5 5 0 0 1 11.4 11.5"),
        stroke(2.2f, "M14.4 12.6L20.4 18L17.4 20.8V9.8L20.4 12.6L14.4 18"),
        fill("M7.1 14.8A1.3 1.3 0 1 0 9.7 14.8A1.3 1.3 0 1 0 7.1 14.8Z"),
    ),
    BetterIcon.NEXT to listOf(
        fill("M6 6.3C6 5.6 6.8 5.2 7.4 5.6L15 11.1C15.6 11.5 15.6 12.5 15 12.9L7.4 18.4C6.8 18.8 6 18.4 6 17.7Z"),
        stroke(2.2f, "M18 5.8V18.2"),
    ),
    BetterIcon.NO_DATA to listOf(
        stroke(2.2f, "M9 17.5H7.5A3.05 3.05 0 0 1 6.5 11.5C6.6 10.9 6.7 10.3 7 9.8M9.6 7.4A5.4 5.4 0 0 1 16.9 10.3A3.6 3.6 0 0 1 19.2 15.9"),
        stroke(2.2f, "M4.5 4.5L19.5 19.5"),
        stroke(2.2f, "M12 17.5H15.4"),
    ),
    BetterIcon.PALETTE to listOf(
        fill("M12 3S18.6 9.6 18.6 14A6.6 6.6 0 0 1 5.4 14C5.4 9.6 12 3 12 3ZM8.4 14A3.6 3.6 0 0 0 12 17.6V15.8A1.8 1.8 0 0 1 10.2 14Z"),
    ),
    BetterIcon.PAUSE to listOf(
        fill("M7.8 5H9.2A1.3 1.3 0 0 1 10.5 6.3V17.7A1.3 1.3 0 0 1 9.2 19H7.8A1.3 1.3 0 0 1 6.5 17.7V6.3A1.3 1.3 0 0 1 7.8 5ZM14.8 5H16.2A1.3 1.3 0 0 1 17.5 6.3V17.7A1.3 1.3 0 0 1 16.2 19H14.8A1.3 1.3 0 0 1 13.5 17.7V6.3A1.3 1.3 0 0 1 14.8 5Z"),
    ),
    BetterIcon.PENCIL to listOf(
        fill("M4.5 19.5L5.4 15.4L15.6 5.2A1.7 1.7 0 0 1 18 5.2L18.8 6A1.7 1.7 0 0 1 18.8 8.4L8.6 18.6Z"),
        stroke(2.2f, "M4.5 19.5L5.4 15.4L15.6 5.2A1.7 1.7 0 0 1 18 5.2L18.8 6A1.7 1.7 0 0 1 18.8 8.4L8.6 18.6Z"),
    ),
    BetterIcon.PHONE to listOf(
        fill("M6 4H9L10.5 8L8.5 9.5A11 11 0 0 0 14.5 15.5L16 13.5L20 15V18A2 2 0 0 1 18 20A15 15 0 0 1 4 6A2 2 0 0 1 6 4Z"),
        stroke(2.2f, "M6 4H9L10.5 8L8.5 9.5A11 11 0 0 0 14.5 15.5L16 13.5L20 15V18A2 2 0 0 1 18 20A15 15 0 0 1 4 6A2 2 0 0 1 6 4Z"),
    ),
    BetterIcon.PIN to listOf(
        fill("M8.6 3.4H15.4L14.8 10L18.4 14.2H5.6L9.2 10Z"),
        stroke(2.2f, "M12 14.4V20.6"),
    ),
    BetterIcon.PLACE to listOf(
        fill("M12 21S18 15.5 18 10.5A6 6 0 1 0 6 10.5C6 15.5 12 21 12 21ZM9.6 10.5A2.4 2.4 0 1 0 14.4 10.5A2.4 2.4 0 1 0 9.6 10.5Z"),
    ),
    BetterIcon.PLAY to listOf(
        fill("M8 5.4C8 4.6 8.8 4.2 9.5 4.6L19 10.9C19.8 11.4 19.8 12.6 19 13.1L9.5 19.4C8.8 19.8 8 19.4 8 18.6Z"),
    ),
    BetterIcon.PLUS to listOf(
        stroke(2.2f, "M12 5V19M5 12H19"),
    ),
    BetterIcon.PREV to listOf(
        fill("M18 6.3C18 5.6 17.2 5.2 16.6 5.6L9 11.1C8.4 11.5 8.4 12.5 9 12.9L16.6 18.4C17.2 18.8 18 18.4 18 17.7Z"),
        stroke(2.2f, "M6 5.8V18.2"),
    ),
    BetterIcon.RAIN to listOf(
        fill("M7.5 15.5H16.5A3.6 3.6 0 0 0 16.9 8.3A5.4 5.4 0 0 0 6.5 9.5A3.05 3.05 0 0 0 7.5 15.5Z"),
        stroke(2.2f, "M7.5 15.5H16.5A3.6 3.6 0 0 0 16.9 8.3A5.4 5.4 0 0 0 6.5 9.5A3.05 3.05 0 0 0 7.5 15.5Z"),
        stroke(2.2f, "M8.8 19.2L8.2 21.2M12.6 19.2L12 21.2M16.4 19.2L15.8 21.2"),
    ),
    BetterIcon.RESET to listOf(
        stroke(2.2f, "M4 9.5H14.5A5 5 0 0 1 14.5 19.5H8"),
        stroke(2.2f, "M8 5.5L4 9.5L8 13.5"),
    ),
    BetterIcon.RESTART to listOf(
        stroke(2.2f, "M19 12A7 7 0 1 1 16.8 6.9M19 4V8H15"),
    ),
    BetterIcon.ROUTE to listOf(
        fill("M12 3.5L18.6 19.5L12 15.7L5.4 19.5Z"),
        stroke(2.2f, "M12 3.5L18.6 19.5L12 15.7L5.4 19.5Z"),
    ),
    BetterIcon.SCREEN_OFF to listOf(
        fill("M6 4.4H18A3 3 0 0 1 21 7.4V14.4A3 3 0 0 1 18 17.4H6A3 3 0 0 1 3 14.4V7.4A3 3 0 0 1 6 4.4ZM9.7 7.9L8.8 8.8L11.1 11L8.8 13.2L9.7 14.1L12 11.9L14.3 14.1L15.2 13.2L12.9 11L15.2 8.8L14.3 7.9L12 10.1Z"),
        stroke(2.2f, "M9 20.6H15"),
    ),
    BetterIcon.SEARCH to listOf(
        stroke(2.2f, "M4.5 11A6.5 6.5 0 1 0 17.5 11A6.5 6.5 0 1 0 4.5 11Z"),
        stroke(2.2f, "M16 16L20 20"),
    ),
    BetterIcon.SEAT_HEAT to listOf(
        stroke(3.74f, "M7.2 4.5C6.2 4.7 5.7 5.5 5.9 6.5L7.4 13.4A2 2 0 0 0 9.4 15H15.5A1.8 1.8 0 0 1 15.5 18.6H8.5"),
        stroke(2.2f, "M12.6 4C11.4 5.4 13.8 6.7 12.6 8.1M16.8 4C15.6 5.4 18 6.7 16.8 8.1"),
    ),
    BetterIcon.SETTINGS to listOf(
        stroke(2.2f, "M4 7H11M19 7H20M4 12H5M13 12H20M4 17H13"),
        fill("M12.1 7A2.9 2.9 0 1 0 17.9 7A2.9 2.9 0 1 0 12.1 7Z"),
        fill("M6.1 12A2.9 2.9 0 1 0 11.9 12A2.9 2.9 0 1 0 6.1 12Z"),
        fill("M14.1 17A2.9 2.9 0 1 0 19.9 17A2.9 2.9 0 1 0 14.1 17Z"),
    ),
    BetterIcon.SHADE to listOf(
        fill("M5 4H19A1.4 1.4 0 0 1 20.4 5.4V6.2A1.4 1.4 0 0 1 19 7.6H5A1.4 1.4 0 0 1 3.6 6.2V5.4A1.4 1.4 0 0 1 5 4ZM5 8.8H19A1.4 1.4 0 0 1 20.4 10.2V11A1.4 1.4 0 0 1 19 12.4H5A1.4 1.4 0 0 1 3.6 11V10.2A1.4 1.4 0 0 1 5 8.8ZM5 13.6H19A1.4 1.4 0 0 1 20.4 15V15.8A1.4 1.4 0 0 1 19 17.2H5A1.4 1.4 0 0 1 3.6 15.8V15A1.4 1.4 0 0 1 5 13.6Z"),
        stroke(2.2f, "M12 17.6V21"),
    ),
    BetterIcon.SNOW to listOf(
        fill("M7.5 15.5H16.5A3.6 3.6 0 0 0 16.9 8.3A5.4 5.4 0 0 0 6.5 9.5A3.05 3.05 0 0 0 7.5 15.5Z"),
        stroke(2.2f, "M7.5 15.5H16.5A3.6 3.6 0 0 0 16.9 8.3A5.4 5.4 0 0 0 6.5 9.5A3.05 3.05 0 0 0 7.5 15.5Z"),
        fill("M7.1 19.6A1.4 1.4 0 1 0 9.9 19.6A1.4 1.4 0 1 0 7.1 19.6ZM10.6 21A1.4 1.4 0 1 0 13.4 21A1.4 1.4 0 1 0 10.6 21ZM14.1 19.6A1.4 1.4 0 1 0 16.9 19.6A1.4 1.4 0 1 0 14.1 19.6Z"),
    ),
    BetterIcon.SPLIT to listOf(
        fill("M6 4.5H11V19.5H6A2.8 2.8 0 0 1 3.2 16.7V7.3A2.8 2.8 0 0 1 6 4.5ZM13 4.5H18A2.8 2.8 0 0 1 20.8 7.3V16.7A2.8 2.8 0 0 1 18 19.5H13Z"),
    ),
    BetterIcon.STATION to listOf(
        fill("M6 3.6H11A2.2 2.2 0 0 1 13.2 5.8V19H14.2A1 1 0 0 1 14.2 21H2.8A1 1 0 0 1 2.8 19H3.8V5.8A2.2 2.2 0 0 1 6 3.6ZM9.6 7L6 12.4H8.3L7.5 16.4L11.1 11H8.8Z"),
        stroke(2.2f, "M13.4 10.5H14.6A1.9 1.9 0 0 1 16.5 12.4V16A1.75 1.75 0 0 0 20 16V9.6L17.4 7"),
    ),
    BetterIcon.STEERING_HEAT to listOf(
        stroke(2.97f, "M5 13.2A7 7 0 1 0 19 13.2A7 7 0 1 0 5 13.2Z"),
        fill("M9.3 13.2A2.7 2.7 0 1 0 14.7 13.2A2.7 2.7 0 1 0 9.3 13.2Z"),
        stroke(2.2f, "M5.6 12H9.6M14.4 12H18.4M12 15.8V19.8"),
        stroke(2.2f, "M9.6 1.4C8.6 2.3 10.6 2.8 9.6 3.7M14.4 1.4C13.4 2.3 15.4 2.8 14.4 3.7"),
    ),
    BetterIcon.STORM to listOf(
        fill("M7.5 15.5H16.5A3.6 3.6 0 0 0 16.9 8.3A5.4 5.4 0 0 0 6.5 9.5A3.05 3.05 0 0 0 7.5 15.5Z"),
        stroke(2.2f, "M7.5 15.5H16.5A3.6 3.6 0 0 0 16.9 8.3A5.4 5.4 0 0 0 6.5 9.5A3.05 3.05 0 0 0 7.5 15.5Z"),
        stroke(2.2f, "M12.6 18.2L11.4 20.2H13.4L12.2 22"),
    ),
    BetterIcon.SUN to listOf(
        fill("M7.2 12A4.8 4.8 0 1 0 16.8 12A4.8 4.8 0 1 0 7.2 12Z"),
        stroke(2.2f, "M12 3V4.4M12 19.6V21M3 12H4.4M19.6 12H21M5.6 5.6L6.6 6.6M17.4 17.4L18.4 18.4M5.6 18.4L6.6 17.4M17.4 6.6L18.4 5.6"),
    ),
    BetterIcon.SWAP_SIDES to listOf(
        stroke(2.2f, "M4 8.5H18.5M15 5L18.5 8.5L15 12"),
        stroke(2.2f, "M20 15.5H5.5M9 12L5.5 15.5L9 19"),
    ),
    BetterIcon.TERMINAL to listOf(
        fill("M6.2 4.4H17.8A3.2 3.2 0 0 1 21 7.6V16.4A3.2 3.2 0 0 1 17.8 19.6H6.2A3.2 3.2 0 0 1 3 16.4V7.6A3.2 3.2 0 0 1 6.2 4.4ZM7.6 8.2L6.4 9.6L9.2 12L6.4 14.4L7.6 15.8L12 12ZM12.6 13.8V15.7H17V13.8Z"),
    ),
    BetterIcon.TRASH to listOf(
        fill("M6 8.4H18L17.2 18.4A2.2 2.2 0 0 1 15 20.4H9A2.2 2.2 0 0 1 6.8 18.4Z"),
        stroke(2.2f, "M4.5 6H19.5M9.8 4H14.2"),
    ),
    BetterIcon.TRIP to listOf(
        fill("M3.5 18A3 3 0 1 0 9.5 18A3 3 0 1 0 3.5 18Z"),
        fill("M14.5 6A3 3 0 1 0 20.5 6A3 3 0 1 0 14.5 6Z"),
        stroke(2.2f, "M9.2 18H15.4A3 3 0 0 0 15.4 12H8.6A3 3 0 0 1 8.6 6H14.8"),
    ),
    BetterIcon.TRUNK to listOf(
        fill("M3 17V13.2L5 8.6H12.8L16.8 12.6L21 13.8V17Z"),
        stroke(2.2f, "M12.8 8.4L16.6 4.2"),
        fill("M5.1 17.6A2.3 2.3 0 1 0 9.7 17.6A2.3 2.3 0 1 0 5.1 17.6Z"),
        fill("M14.1 17.6A2.3 2.3 0 1 0 18.7 17.6A2.3 2.3 0 1 0 14.1 17.6Z"),
    ),
    BetterIcon.TYRE to listOf(
        fill("M3 12A9 9 0 1 0 21 12A9 9 0 1 0 3 12ZM8 12A4 4 0 1 0 16 12A4 4 0 1 0 8 12Z"),
    ),
    BetterIcon.UNPLUGGED to listOf(
        fill("M4.8 7H17.2V10.4A6.2 6.2 0 0 1 11 16.6A6.2 6.2 0 0 1 4.8 10.4Z"),
        stroke(2.2f, "M8 3.4V7M14 3.4V7M11 16.4V20.6"),
        stroke(2.2f, "M17.4 16L21 19.6M21 16L17.4 19.6"),
    ),
    BetterIcon.WIDGET to listOf(
        fill("M6.2 3.6H8.6A2.6 2.6 0 0 1 11.2 6.2V8.6A2.6 2.6 0 0 1 8.6 11.2H6.2A2.6 2.6 0 0 1 3.6 8.6V6.2A2.6 2.6 0 0 1 6.2 3.6Z"),
        fill("M14.8 3.6H18.4A2 2 0 0 1 20.4 5.6V6.4A2 2 0 0 1 18.4 8.4H14.8A2 2 0 0 1 12.8 6.4V5.6A2 2 0 0 1 14.8 3.6Z"),
        fill("M15.4 10.6H17.8A2.6 2.6 0 0 1 20.4 13.2V17.8A2.6 2.6 0 0 1 17.8 20.4H15.4A2.6 2.6 0 0 1 12.8 17.8V13.2A2.6 2.6 0 0 1 15.4 10.6Z"),
        fill("M6.2 13.6H8.6A2.6 2.6 0 0 1 11.2 16.2V17.8A2.6 2.6 0 0 1 8.6 20.4H6.2A2.6 2.6 0 0 1 3.6 17.8V16.2A2.6 2.6 0 0 1 6.2 13.6Z"),
    ),
    BetterIcon.WIFI to listOf(
        stroke(2.68f, "M3.2 9.6A12.4 12.4 0 0 1 20.8 9.6"),
        stroke(2.68f, "M6.4 13A7.9 7.9 0 0 1 17.6 13"),
        fill("M12 20.2L8.7 16.5A4.6 4.6 0 0 1 15.3 16.5Z"),
    ),
    BetterIcon.WIFI_OFF to listOf(
        stroke(2.68f, "M3.2 9.6A12.4 12.4 0 0 1 20.8 9.6"),
        stroke(2.68f, "M6.4 13A7.9 7.9 0 0 1 17.6 13"),
        stroke(2.2f, "M4.5 4.5L19.5 19.5"),
        fill("M12 20.2L8.7 16.5A4.6 4.6 0 0 1 15.3 16.5Z"),
    ),
    BetterIcon.WIND to listOf(
        stroke(2.2f, "M3 9.2H13.4A2.5 2.5 0 1 0 10.9 6.7M3 13H17.9A2.5 2.5 0 1 1 15.4 15.5M3 16.8H9.8"),
    ),
    BetterIcon.WINDOW to listOf(
        fill("M6 4.5H18A2.8 2.8 0 0 1 20.8 7.3V16.7A2.8 2.8 0 0 1 18 19.5H6A2.8 2.8 0 0 1 3.2 16.7V7.3A2.8 2.8 0 0 1 6 4.5ZM5.2 9.6V16.7A0.8 0.8 0 0 0 6 17.5H18A0.8 0.8 0 0 0 18.8 16.7V9.6Z"),
    ),
)
