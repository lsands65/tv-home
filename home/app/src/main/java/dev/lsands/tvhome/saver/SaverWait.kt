package dev.lsands.tvhome.saver

/** How long Home is left alone before the screensaver starts. */
enum class SaverWait(val label: String, val millis: Long) {
    HALF_MINUTE("After 30 seconds", 30_000),
    MINUTE("After 1 minute", 60_000),
    FIVE_MINUTES("After 5 minutes", 300_000),
    NEVER("Never", 0),
}
