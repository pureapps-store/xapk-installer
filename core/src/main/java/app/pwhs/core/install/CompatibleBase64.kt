package app.pwhs.core.install

import kotlin.io.encoding.Base64

/** Java's basic Base64 encoder/decoder is unavailable before Android 8. */
object CompatibleBase64 {
    class Encoder {
        fun encodeToString(bytes: ByteArray): String = Base64.Default.encode(bytes)
    }

    class Decoder {
        // Java accepts both padded and unpadded input and rejects non-alphabet characters.
        fun decode(value: String): ByteArray =
            Base64.Default.withPadding(Base64.PaddingOption.PRESENT_OPTIONAL).decode(value)
    }

    @JvmStatic fun getEncoder(): Encoder = Encoder()
    @JvmStatic fun getDecoder(): Decoder = Decoder()
}
