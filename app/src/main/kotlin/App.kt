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

    fun handleRequest(socket: Socket) {
        val socketInputStream = socket.getInputStream()
        val socketOutputStream = socket.getOutputStream()

        socketInputStream.bufferedReader().forEachLine {
            if (it.startsWith("PING")) {
                socketOutputStream.write("+PONG\r\n".toByteArray())
            }
            if (it.startsWith("ECHO")) {
                socketOutputStream.write(it.toByteArray())
            }
        }
    }


    while (true) {
        val socket = serverSocket.accept() // Wait for connection from client.
        Thread { handleRequest(socket) }.start()
    }

}
