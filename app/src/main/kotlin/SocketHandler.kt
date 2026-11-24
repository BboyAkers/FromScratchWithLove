import java.io.BufferedReader

fun commandParser(reader: BufferedReader): List<String>? {
    val line = reader.readLine() ?: return null

    if(line.isEmpty()) return null

    if(line.startsWith("ECHO")) {
        
    }
}