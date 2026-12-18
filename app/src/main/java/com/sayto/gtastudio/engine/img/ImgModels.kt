package com.sayto.gtastudio.engine.img

enum class ImgVersion(val label: String) {
    VER2("IMG v2 (VER2)"),
    VER1("IMG v1 (.dir + .img)"),
    UNKNOWN("Unknown")
}

data class ImgEntry(
    val index: Int,
    val name: String,
    val extension: String,
    val offsetSectors: Long,
    val sizeSectors: Int,
    val streamingSizeSectors: Int,
    val archiveSizeSectors: Int,
    val byteOffset: Long,
    val byteSize: Long,
    val isBoundsValid: Boolean
)

data class ImgArchive(
    val fileName: String,
    val uriString: String,
    val fileSizeBytes: Long,
    val version: ImgVersion,
    val entryCount: Int,
    val entries: List<ImgEntry>,
    val invalidEntryCount: Int,
    val warnings: List<String>
)

sealed interface PendingImgEdit {
    val entryName: String

    data class ReplaceOrAdd(
        override val entryName: String,
        val replacementUriString: String?,
        val inlineBytes: ByteArray? = null,
        val knownByteSize: Long = 0L
    ) : PendingImgEdit

    data class Remove(
        override val entryName: String
    ) : PendingImgEdit
}

data class ImgRebuildResult(
    val entryCount: Int,
    val outputByteSize: Long,
    val verifiedEntries: Int,
    val warnings: List<String>
)

object ImgConstants {
    const val SECTOR_SIZE = 2048L
    const val ENTRY_SIZE_BYTES = 32
    const val VER2_HEADER_BYTES = 8
    const val MAX_ENTRY_COUNT = 250_000
    val VER2_MAGIC = byteArrayOf('V'.code.toByte(), 'E'.code.toByte(), 'R'.code.toByte(), '2'.code.toByte())
}
