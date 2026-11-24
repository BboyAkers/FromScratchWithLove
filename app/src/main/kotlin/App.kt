import java.net.ServerSocket

fun main(args: Array<String>) {
    // You can use print statements as follows for debugging, they'll be visible when running tests.
    System.err.println("Logs from your program will appear here!")

    // Uncomment the code below to pass the first stage
     var serverSocket = ServerSocket(6379)
    // // Since the tester restarts your program quite often, setting SO_REUSEADDR
    // // ensures that we don't run into 'Address already in use' errors
     serverSocket.reuseAddress = true
    //
     val client = serverSocket.accept() // Wait for connection from client.

    println("accepted new connection")

    val clientOutputStream = client.getOutputStream()
    val clientInputStream = client.getInputStream()
    val buffer = ByteArray(1024)
    while (true) {
        val bytesRead = clientInputStream.read(buffer)
        if(bytesRead == -1) break
        clientOutputStream.write("+PONG\r\n".toByteArray())
        clientOutputStream.flush()
    }

}
