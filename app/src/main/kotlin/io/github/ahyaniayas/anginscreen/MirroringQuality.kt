package io.github.ahyaniayas.anginscreen

enum class MirroringQuality(
    val resolution: String,
    val maxFps: Int,
) {
    SMOOTH("854x480", 30),
    STANDARD("1280x720", 30),
    HIGH("1920x1080", 60),
}
