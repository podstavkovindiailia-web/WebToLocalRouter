package webtolocalrouter.tunnel

import java.nio.ByteBuffer

/** The order is part of the wire format: append new types at the end. */
enum class FrameType {
    /** Opens a stream. Payload: target as `host:port`. */
    OPEN,

    DATA,

    /** The sender will send no more DATA on this stream. */
    FIN,

    /** The stream is over in both directions. Payload: reason. */
    RESET,

    /** The receiver consumed this many bytes and can accept as many more. Payload: int. */
    WINDOW,

    /** Keep-alive for the whole connection; stream id is 0. */
    PING,
    PONG,
}

/** One binary WebSocket message: type (1 byte), stream id (4 bytes), payload. */
class Frame(val type: FrameType, val streamId: Int, val payload: ByteArray = EMPTY) {

    fun encode(): ByteBuffer =
        ByteBuffer.allocate(HEADER_SIZE + payload.size).put(type.ordinal.toByte()).putInt(streamId).put(payload).flip()

    companion object {
        const val HEADER_SIZE = 5
        const val MAX_PAYLOAD = 32 * 1024
        const val MAX_SIZE = HEADER_SIZE + MAX_PAYLOAD
        private val EMPTY = ByteArray(0)

        fun decode(buffer: ByteBuffer): Frame {
            require(buffer.remaining() in HEADER_SIZE..MAX_SIZE) { "Bad frame size: ${buffer.remaining()}" }
            val typeIndex = buffer.get().toInt()
            val type = requireNotNull(FrameType.entries.getOrNull(typeIndex)) { "Unknown frame type: $typeIndex" }
            val streamId = buffer.getInt()
            val payload = ByteArray(buffer.remaining()).also { buffer.get(it) }
            require(type != FrameType.WINDOW || payload.size == Int.SIZE_BYTES) { "Bad WINDOW frame" }
            return Frame(type, streamId, payload)
        }
    }
}
