package com.sayto.gtastudio.core.constants

object AppConstants {
    const val APP_NAME = "SAYTO GTA Studio"
    const val APP_ID = "com.sayto.gtastudio"
    const val DEV_VERSION = "0.1.0"
    const val TARGET_RELEASE_VERSION = "1.0.0"
    const val TARGET_DEVICE = "Samsung Galaxy A34"
    const val TARGET_ANDROID = "Android 16"
    const val TARGET_ABI = "ARM64 / arm64-v8a"
    const val TARGET_GAME = "Grand Theft Auto: San Andreas Android 2.10"

    const val PACKAGE_ROCKSTAR_GTASA = "com.rockstargames.gtasa"
    const val PACKAGE_SAYTO_GTASA = "com.sayto.gtasa"

    val KNOWN_GAME_PACKAGES = listOf(
        PACKAGE_ROCKSTAR_GTASA,
        PACKAGE_SAYTO_GTASA
    )

    val SUPPORTED_IMAGE_EXTENSIONS = setOf("png", "jpg", "jpeg", "bmp", "webp")
    val PLANNED_TEXTURE_EXTENSIONS = setOf("txd", "tga", "dds")
    val SUPPORTED_AUDIO_EXTENSIONS = setOf("wav", "mp3", "ogg", "m4a")
    val PLANNED_AUDIO_EXTENSIONS = setOf("osw", "idx")
    val ARCHIVE_EXTENSIONS = setOf("img", "obb")
    val MODEL_EXTENSIONS = setOf("dff", "col")
    val CONFIG_FILES = setOf("vehicles.ide", "handling.cfg", "carcols.dat", "carmods.dat")
}
