import java.io.Closeable
import java.io.File
import java.io.ObjectOutputStream
import java.io.Serializable

// TODO(gavra): switch away from Java serialization
class JavaClassCacheManager(val file: File) : Closeable {
    private val javaCacheFile = file.resolve("java-cache.bin")
    private val javaCache = JavaClassCache()

    override fun close() {
        ObjectOutputStream(javaCacheFile.outputStream()).use {
            it.writeObject(javaCache)
        }
    }
}

class JavaClassCache : Serializable
