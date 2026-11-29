package com.amk.stickermaker.model

import kotlinx.serialization.Serializable

@Serializable
data class Sticker(
    val imageFileName: String,
    val emojis: List<String> = listOf("😀"),
    val size: Long = 0L,
    val isAnimated: Boolean = false,
    val isVideoStickerWithAudio: Boolean = false,
    val audioFileName: String? = null
)

@Serializable
data class StickerPack(
    val identifier: String,
    val name: String,
    val publisher: String,
    val trayImageFile: String,
    val publisherEmail: String = "",
    val publisherWebsite: String = "",
    val privacyPolicyWebsite: String = "",
    val licenseAgreementWebsite: String = "",
    val imageDataVersion: String = "1",
    val avoidCache: Boolean = false,
    val animatedStickerPack: Boolean = false,
    val stickers: MutableList<Sticker> = mutableListOf()
) {
    val totalSize: Long
        get() = stickers.sumOf { it.size }
}
