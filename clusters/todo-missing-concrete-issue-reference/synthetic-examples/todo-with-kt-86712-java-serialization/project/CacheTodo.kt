import java.io.File
import java.io.ObjectOutputStream

// TODO(gavra): switch away from Java serialization (KT-86712)
class JavaClassCacheManager(private val file: File) {
    fun write(cache: Any) {
        ObjectOutputStream(file.outputStream()).use { it.writeObject(cache) }
    }
}
