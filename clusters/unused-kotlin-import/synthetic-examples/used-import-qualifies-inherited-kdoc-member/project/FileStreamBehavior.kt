import java.io.FileInputStream

/** File streams cannot be rewound; see [FileInputStream.markSupported]. */
class FileStreamBehavior(val description: String)
