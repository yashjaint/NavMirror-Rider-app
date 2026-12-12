package com.navmirror.domain.mirror

import com.navmirror.domain.model.MirrorEnvelope
import com.navmirror.domain.model.MirrorMessage
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.util.concurrent.atomic.AtomicLong

/**
 * Serializes and deserializes versioned [MirrorEnvelope] JSON frames
 * exchanged over the WebSocket mirroring link.
 */
class MirrorProtocolCodec(
    private val json: Json = DefaultJson,
) {
    private val sequence = AtomicLong(0L)

    fun encode(message: MirrorMessage, timestampMs: Long = System.currentTimeMillis()): String {
        val envelope = MirrorEnvelope(
            protocolVersion = MirrorEnvelope.PROTOCOL_VERSION,
            seq = sequence.incrementAndGet(),
            timestampMs = timestampMs,
            payload = message,
        )
        return json.encodeToString(envelope)
    }

    fun decode(rawJson: String): Result<MirrorEnvelope> = runCatching {
        json.decodeFromString<MirrorEnvelope>(rawJson)
    }

    companion object {
        val DefaultJson: Json = Json {
            ignoreUnknownKeys = true
            encodeDefaults = true
        }
    }
}
