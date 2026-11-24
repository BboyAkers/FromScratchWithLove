import java.io.DataInputStream
import java.net.ServerSocket
import java.net.Socket

fun main(args: Array<String>) {
    // You can use print statements as follows for debugging, they'll be visible when running tests.
    System.err.println("Logs from your program will appear here!")

    // Uncomment the code below to pass the first stage
     var serverSocket = ServerSocket(6379)
    // // Since the tester restarts your program quite often, setting SO_REUSEADDR
    // // ensures that we don't run into 'Address already in use' errors
     serverSocket.reuseAddress = true

    class Resp( val value: String? = null, val elements: List<Resp> = emptyList()) {
        fun asString(): String = value ?: ""
    }


    fun appendString(str: String): ByteArray = "+$str\r\n".toByteArray(Charsets.UTF_8)


    fun appendBulkString(str: String): ByteArray {
        val bytes = str.toByteArray(Charsets.UTF_8)
        return "$${bytes.size}\r\n".toByteArray(Charsets.UTF_8) + bytes + "\r\n".toByteArray(Charsets.UTF_8)
    }

    fun appendError(msg: String): ByteArray = "-ERR $msg\r\n".toByteArray(Charsets.UTF_8)


    fun dispatchCommand(resp: Resp): ByteArray {
        // Equivalent to RESP.ForEach(...) extracting strings
        val values = resp.elements.map { it.asString() }
        if (values.isEmpty()) throw IllegalArgumentException("Empty command")

        val command = values[0].uppercase()
        val args = values.drop(1)

        return when (command) {
            "PING" -> appendString("PONG")
            "ECHO" -> appendBulkString(args[0])
            "DOCS" -> appendString("DOCS")
            "COMMAND" -> appendString("COMMAND")
            else -> throw IllegalArgumentException("unknown command $command")
        }
    }



    fun handleRequest(socket: Socket) {
        val socketInputStream = socket.getInputStream()
        val socketOutputStream = socket.getOutputStream()

        socketInputStream.bufferedReader().forEachLine {
            dispatchCommand(Resp(it))
        }
    }


    while (true) {
        val socket = serverSocket.accept() // Wait for connection from client.
        Thread { handleRequest(socket) }.start()
    }

}
