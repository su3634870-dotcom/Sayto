package com.sayto.gtastudio.engine.renderware.chunks

object RenderWareConstants {
    // Core RenderWare Section / Chunk IDs
    const val CHUNK_STRUCT = 0x0001
    const val CHUNK_STRING = 0x0002
    const val CHUNK_EXTENSION = 0x0003
    const val CHUNK_TEXTURE = 0x0006
    const val CHUNK_MATERIAL = 0x0007
    const val CHUNK_MATERIAL_LIST = 0x0008
    const val CHUNK_FRAME_LIST = 0x000E
    const val CHUNK_GEOMETRY = 0x000F
    const val CHUNK_CLUMP = 0x0010
    const val CHUNK_ATOMIC = 0x0014
    const val CHUNK_RASTER = 0x0015
    const val CHUNK_TEXTURE_DICTIONARY = 0x0016
    const val CHUNK_GEOMETRY_LIST = 0x001A

    // RenderWare / GTA SA Plugin Chunks
    const val CHUNK_SKIN_PLG = 0x0116
    const val CHUNK_HANIM_PLG = 0x011E
    const val CHUNK_MATERIAL_EFFECTS_PLG = 0x0120
    const val CHUNK_BIN_MESH_PLG = 0x050E
    const val CHUNK_NATIVE_DATA_PLG = 0x0510
    const val CHUNK_FRAME_NAME_PLG = 0x0253F2FE

    // Common GTA SA RenderWare 3.6 library stamp
    const val RW_GTASA_DEFAULT_LIB_ID = 0x1803FFFF

    // Geometry Flags (RpGeometryFlag)
    const val GEOM_TRISTRIP = 0x0001
    const val GEOM_POSITIONS = 0x0002
    const val GEOM_TEXTURED = 0x0004
    const val GEOM_PRELIT = 0x0008
    const val GEOM_NORMALS = 0x0010
    const val GEOM_LIGHT = 0x0020
    const val GEOM_MODULATE_MATERIAL_COLOR = 0x0040
    const val GEOM_TEXTURED2 = 0x0080
    const val GEOM_NATIVE = 0x01000000

    val CONTAINER_CHUNK_TYPES = setOf(
        CHUNK_EXTENSION,
        CHUNK_TEXTURE,
        CHUNK_MATERIAL,
        CHUNK_MATERIAL_LIST,
        CHUNK_FRAME_LIST,
        CHUNK_GEOMETRY,
        CHUNK_CLUMP,
        CHUNK_ATOMIC,
        CHUNK_RASTER,
        CHUNK_TEXTURE_DICTIONARY,
        CHUNK_GEOMETRY_LIST
    )

    fun isContainerChunk(type: Int): Boolean = type in CONTAINER_CHUNK_TYPES

    fun chunkName(type: Int): String = when (type) {
        CHUNK_STRUCT -> "Struct"
        CHUNK_STRING -> "String"
        CHUNK_EXTENSION -> "Extension"
        CHUNK_TEXTURE -> "Texture"
        CHUNK_MATERIAL -> "Material"
        CHUNK_MATERIAL_LIST -> "MaterialList"
        CHUNK_FRAME_LIST -> "FrameList"
        CHUNK_GEOMETRY -> "Geometry"
        CHUNK_CLUMP -> "Clump"
        CHUNK_ATOMIC -> "Atomic"
        CHUNK_RASTER -> "Raster"
        CHUNK_TEXTURE_DICTIONARY -> "TextureDictionary"
        CHUNK_GEOMETRY_LIST -> "GeometryList"
        CHUNK_SKIN_PLG -> "SkinPLG"
        CHUNK_HANIM_PLG -> "HAnimPLG"
        CHUNK_MATERIAL_EFFECTS_PLG -> "MatFXPLG"
        CHUNK_BIN_MESH_PLG -> "BinMeshPLG"
        CHUNK_NATIVE_DATA_PLG -> "NativeDataPLG"
        CHUNK_FRAME_NAME_PLG -> "NodeNamePLG"
        else -> "Unknown(0x${type.toUInt().toString(16).uppercase()})"
    }

    fun unpackLibraryVersion(libraryId: Int): String {
        val raw = if ((libraryId and 0xFFFF0000.toInt()) != 0) {
            ((libraryId ushr 14) and 0x3FF00) + 0x30000 or ((libraryId ushr 16) and 0x3F)
        } else {
            libraryId shl 8
        }
        val major = (raw ushr 16) and 0xFF
        val minor = (raw ushr 12) and 0x0F
        val rev = (raw ushr 8) and 0x0F
        val build = raw and 0xFF
        return "$major.$minor.$rev.$build"
    }
}
