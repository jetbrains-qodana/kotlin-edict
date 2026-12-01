import java.io.FileInputStream

class FileReader {
    class FileInputStream(private val readByte: () -> Int) : java.io.InputStream() {
        override fun read(): Int = readByte()
    }

    /** See [FileInputStream.markSupported] before enabling reset. */
    class Options(val enableReset: Boolean)
}
