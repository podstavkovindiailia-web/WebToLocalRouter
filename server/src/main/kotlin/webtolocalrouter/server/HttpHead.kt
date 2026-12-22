package webtolocalrouter.server

import java.io.ByteArrayOutputStream
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream

/** Start line and headers of an HTTP/1.1 message. Everything the gateway does not change is passed on as it came. */
class HttpHead(val startLine: String, private val headers: List<String>) {

    fun header(name: String): String? =
        headers.firstOrNull { it.isHeader(name) }?.substringAfter(':')?.trim()

    fun withHeader(name: String, value: String) =
        HttpHead(startLine, headers.filterNot { it.isHeader(name) } + "$name: $value")

    /** Status code, when this is the head of a response. */
    val status: Int
        get() = startLine.split(' ').getOrNull(1)?.toIntOrNull() ?: throw IOException("Bad status line")

    fun writeTo(output: OutputStream) {
        val text = (listOf(startLine) + headers).joinToString("\r\n", postfix = "\r\n\r\n")
        output.write(text.toByteArray(Charsets.ISO_8859_1))
        output.flush()
    }

    private fun String.isHeader(name: String) = substringBefore(':').equals(name, ignoreCase = true)

    companion object {
        private const val MAX_SIZE = 64 * 1024

        /** Reads up to and including the empty line. [input] should be buffered. Returns null if it ends right away. */
        fun read(input: InputStream): HttpHead? {
            val lines = mutableListOf<String>()
            val line = ByteArrayOutputStream()
            var size = 0
            while (true) {
                val byte = input.read()
                if (byte < 0) {
                    if (size == 0) return null
                    throw IOException("Connection closed inside HTTP headers")
                }
                if (++size > MAX_SIZE) throw IOException("HTTP headers are too large")
                if (byte != '\n'.code) {
                    line.write(byte)
                    continue
                }
                val text = line.toString(Charsets.ISO_8859_1).removeSuffix("\r")
                line.reset()
                if (text.isNotEmpty()) lines += text
                else if (lines.isNotEmpty()) return HttpHead(lines.first(), lines.drop(1))
            }
        }
    }
}
