import java.io.BufferedInputStream
import java.io.DataInputStream
import java.io.EOFException
import java.net.Socket

fun handleRequest(socket: Socket) {
    socket.use { s ->
        val input = DataInputStream(BufferedInputStream(s.getInputStream()))
        val out = s.getOutputStream()

        while (true) {
            val args = readCommand(input) ?: break // Client disconnected
            if (args.isEmpty()) continue

            val response = when (args[0].uppercase()) {
                "PING" -> "+PONG\r\n"
                "ECHO" -> {
                    val msg = args.getOrElse(1) { "" }
                    "$${msg.toByteArray().size}\r\n$msg\r\n"
                }
                else -> "-ERR unknown command '${args[0]}'\r\n"
            }

            out.write(response.toByteArray())
            out.flush()
        }
    }
}

fun readCommand(input: DataInputStream): List<String>? {
    // 1. Read the array header (e.g., "*2\r\n")
    val header = input.readRespLine() ?: return null
    if (!header.startsWith("*")) error("Expected array, got: $header")

    val count = header.drop(1).toInt()

    // 2. Read each bulk string argument
    return List(count) {
        val lenLine = input.readRespLine() ?: throw EOFException()
        val length = lenLine.drop(1).toInt() // Strip '$'

        val bytes = ByteArray(length)
        input.readFully(bytes) // Reads exact byte count cleanly
        input.readRespLine()   // Consume trailing \r\n

        String(bytes, Charsets.UTF_8)
    }
}

// Reads bytes up to \r\n without over-buffering
fun DataInputStream.readRespLine(): String? {
    val sb = StringBuilder()
    while (true) {
        val b = read()
        if (b == -1) return if (sb.isEmpty()) null else throw EOFException()
        if (b == '\r'.code) {
            read() // Consume '\n'
            return sb.toString()
        }
        sb.append(b.toChar())
    }
}
