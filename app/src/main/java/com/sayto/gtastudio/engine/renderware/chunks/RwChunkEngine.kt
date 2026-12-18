package com.sayto.gtastudio.engine.renderware.chunks

import java.nio.ByteBuffer
import java.nio.ByteOrder

data class RwChunk(
    val type: Int,
    val size: Int,
    val libraryId: Int,
    val payload: ByteArray? = null,
    val children: List<RwChunk> = emptyList()
) {
    val isContainer: Boolean
        get() = children.isNotEmpty() || (payload == null && RenderWareConstants.isContainerChunk(type))

    val versionString: String
        get() = RenderWareConstants.unpackLibraryVersion(libraryId)

    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other !is RwChunk) return false
        return type == other.type &&
            size == other.size &&
            libraryId == other.libraryId &&
            (payload contentEquals other.payload) &&
            children == other.children
    }

    override fun hashCode(): Int {
        var result = type
        result = 31 * result + size
        result = 31 * result + libraryId
        result = 31 * result + (payload?.contentHashCode() ?: 0)
        result = 31 * result + children.hashCode()
        return result
    }
}

sealed class RwParseResult<out T> {
    data class Success<T>(val value: T) : RwParseResult<T>()
    data class Failure(val errorType: RwErrorType, val message: String) : RwParseResult<Nothing>()
}

enum class RwErrorType {
    TRUNCATED_FILE,
    INVALID_CHUNK_LENGTH,
    INVALID_NESTED_STRUCTURE,
    CORRUPTED_DATA,
    UNSUPPORTED_FORMAT
}

class RwChunkStreamParser(
    private val maxDepth: Int = 32,
    private val maxAllocationBytes: Int = 96 * 1024 * 1024
) {
    fun parseRoot(bytes: ByteArray): RwParseResult<RwChunk> {
        if (bytes.size < 12) {
            return RwParseResult.Failure(
                RwErrorType.TRUNCATED_FILE,
                "File smaller than 12-byte RenderWare chunk header (${bytes.size} bytes)."
            )
        }
        val buf = ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN)
        return readChunk(buf, bytes.size, depth = 0)
    }

    private fun readChunk(
        buf: ByteBuffer,
        parentEndOffset: Int,
        depth: Int
    ): RwParseResult<RwChunk> {
        if (depth > maxDepth) {
            return RwParseResult.Failure(
                RwErrorType.INVALID_NESTED_STRUCTURE,
                "RenderWare chunk nesting exceeded maximum safe depth ($maxDepth)."
            )
        }
        if (buf.position() + 12 > parentEndOffset) {
            return RwParseResult.Failure(
                RwErrorType.TRUNCATED_FILE,
                "Truncated RenderWare chunk header at offset ${buf.position()}."
            )
        }

        val type = buf.int
        val size = buf.int
        val libraryId = buf.int

        if (size < 0 || size > maxAllocationBytes) {
            return RwParseResult.Failure(
                RwErrorType.INVALID_CHUNK_LENGTH,
                "Invalid RenderWare chunk length $size for ${RenderWareConstants.chunkName(type)}."
            )
        }

        val chunkEndLong = buf.position().toLong() + size.toLong()
        if (chunkEndLong > parentEndOffset.toLong()) {
            return RwParseResult.Failure(
                RwErrorType.TRUNCATED_FILE,
                "Chunk ${RenderWareConstants.chunkName(type)} extends past boundary ($chunkEndLong > $parentEndOffset)."
            )
        }
        val chunkEnd = chunkEndLong.toInt()

        if (RenderWareConstants.isContainerChunk(type)) {
            val children = mutableListOf<RwChunk>()
            while (buf.position() < chunkEnd) {
                when (val childRes = readChunk(buf, chunkEnd, depth + 1)) {
                    is RwParseResult.Success -> children += childRes.value
                    is RwParseResult.Failure -> return childRes
                }
            }
            if (buf.position() != chunkEnd) {
                return RwParseResult.Failure(
                    RwErrorType.INVALID_NESTED_STRUCTURE,
                    "Container chunk ${RenderWareConstants.chunkName(type)} ended at ${buf.position()} instead of $chunkEnd."
                )
            }
            return RwParseResult.Success(
                RwChunk(
                    type = type,
                    size = size,
                    libraryId = libraryId,
                    payload = null,
                    children = children
                )
            )
        } else {
            val payload = ByteArray(size)
            buf.get(payload)
            return RwParseResult.Success(
                RwChunk(
                    type = type,
                    size = size,
                    libraryId = libraryId,
                    payload = payload,
                    children = emptyList()
                )
            )
        }
    }
}

class RwChunkStreamWriter {
    fun writeChunk(chunk: RwChunk): ByteArray {
        val bodyBytes = if (chunk.payload != null) {
            chunk.payload
        } else {
            val childArrays = chunk.children.map { writeChunk(it) }
            val totalLen = childArrays.sumOf { it.size }
            val combined = ByteArray(totalLen)
            var cursor = 0
            for (arr in childArrays) {
                System.arraycopy(arr, 0, combined, cursor, arr.size)
                cursor += arr.size
            }
            combined
        }

        val out = ByteBuffer.allocate(12 + bodyBytes.size).order(ByteOrder.LITTLE_ENDIAN)
        out.putInt(chunk.type)
        out.putInt(bodyBytes.size)
        out.putInt(chunk.libraryId)
        out.put(bodyBytes)
        return out.array()
    }
}
