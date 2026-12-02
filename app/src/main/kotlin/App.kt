import java.io.BufferedInputStream
import java.io.DataInputStream
import java.io.EOFException
import java.net.ServerSocket
import java.net.Socket
import java.util.concurrent.ConcurrentHashMap

fun main(args: Array<String>) {
    System.err.println("Logs from your program will appear here!")

    val serverSocket = ServerSocket(6379)
    serverSocket.reuseAddress = true

    class Resp(val value: String? = null, val elements: List<Resp> = emptyList()) {
        fun asString(): String = value ?: ""
    }

    fun appendString(str: String?): ByteArray = "+$str\r\n".toByteArray(Charsets.UTF_8)

    fun appendBulkString(str: String): ByteArray {
        val bytes = str.toByteArray(Charsets.UTF_8)
        return "$${bytes.size}\r\n".toByteArray(Charsets.UTF_8) + bytes + "\r\n".toByteArray(Charsets.UTF_8)
    }

    fun appendError(msg: String): ByteArray = "-ERR $msg\r\n".toByteArray(Charsets.UTF_8)

    fun DataInputStream.readRespLine(): String? {
        val builtStringFromDataStream = StringBuilder()
        while (true) {
            val builder = read()
            if (builder == -1) return if (builtStringFromDataStream.isEmpty()) null else throw EOFException()
            if (builder == '\r'.code) {
                read() // Consume '\n'
                return builtStringFromDataStream.toString()
            }
            builtStringFromDataStream.append(builder.toChar())
        }
    }

    fun readResp(input: DataInputStream): Resp? {
        val line = input.readRespLine() ?: return null

        return when (line.firstOrNull()) {
            '*' -> {
                val count = line.drop(1).toInt()
                Resp(elements = List(count) { readResp(input) ?: throw EOFException() })
            }
            '$' -> {
                val length = line.drop(1).toInt()
                if (length == -1) return Resp(value = null)
                val bytes = ByteArray(length)
                input.readFully(bytes)
                input.readRespLine() // Consume trailing \r\n
                Resp(value = String(bytes, Charsets.UTF_8))
            }
            '+' -> Resp(value = line.drop(1))
            // Fallback if a client sends plain text like "PING\r\n" instead of "*1\r\n$4\r\nPING\r\n"
            else -> Resp(elements = line.split(" ").map { Resp(value = it) })
        }
    }


    data class Entry(
        val value: String,
        val expiresAt: Long? = null,
    )
    // Allows all threads to share the same key-value store
    val store = ConcurrentHashMap<String, Entry>()
    fun appendNullBulkString(): ByteArray = "$-1\r\n".toByteArray(Charsets.UTF_8)
    fun dispatchCommand(resp: Resp): ByteArray {
        val values = resp.elements.map { it.asString() }
        if (values.isEmpty()) throw IllegalArgumentException("Empty command")

        val command = values[0].uppercase()
        val args = values.drop(1)

        return when (command) {
            "PING" -> appendString("PONG")
            "ECHO" -> appendBulkString(args.getOrElse(0) { "" })
            "GET" -> {
                val key = args.getOrNull(0) ?: throw IllegalArgumentException("GET requires a key")
                val entry = store[key]

                if (entry == null) {
                    appendNullBulkString()
                } else if (entry.expiresAt != null && System.currentTimeMillis() >= entry.expiresAt) {
                    // Key has expired: remove it lazily (pass `entry` so we don't accidentally
                    // delete a newer value just written by another thread)
                    store.remove(key, entry)
                    appendNullBulkString()
                } else {
                    appendBulkString(entry.value)
                }
            }
            "COMMAND" -> appendString("COMMAND")
            "SET" -> {
                val key = args.getOrNull(0) ?: throw IllegalArgumentException("SET requires a key")
                val value = args.getOrNull(1) ?: throw IllegalArgumentException("SET requires a value")
                var argumentIndex = 2
                var expirationTime: Long? = null

                while (argumentIndex < args.size) {
                    val arg = args[argumentIndex].uppercase()

                    if (arg == "EX") {
                        val expirationTimeInSeconds = args.getOrNull(argumentIndex + 1)?.toLongOrNull()
                            ?: throw IllegalArgumentException("EX requires a valid integer")
                        expirationTime = System.currentTimeMillis() + (expirationTimeInSeconds * 1000)
                        argumentIndex += 2
                    } else if (arg == "PX") {
                        val expirationTimeInMilliSeconds = args.getOrNull(argumentIndex + 1)?.toLongOrNull()
                            ?: throw IllegalArgumentException("PX requires a valid integer")
                        expirationTime = System.currentTimeMillis() + expirationTimeInMilliSeconds
                        argumentIndex += 2
                    } else {
                        throw IllegalArgumentException("Invalid argument or syntax error")
                    }
                }

                store[key] = Entry(value, expirationTime)
                appendString("OK")
            }

            else -> throw IllegalArgumentException("unknown command $command")
        }
    }

    fun handleRequest(socket: Socket) {
        socket.use { s ->
            val input = DataInputStream(BufferedInputStream(s.getInputStream()))
            val out = s.getOutputStream()

            while (true) {
                val resp = readResp(input) ?: break // Stop when client disconnects
                val responseBytes = try {
                    dispatchCommand(resp)
                } catch (e: Exception) {
                    appendError(e.message ?: "unknown error")
                }
                out.write(responseBytes)
                out.flush()
            }
        }
    }

    while (true) {
        val socket = serverSocket.accept()
        Thread { handleRequest(socket) }.start()
    }
}
