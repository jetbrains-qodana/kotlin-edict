@Deprecated("Write a compressed index instead")
private fun writeUncompressedIndex(): ByteArray = byteArrayOf(1)

@Suppress("DEPRECATION")
private fun exportIndexForV1(): ByteArray {
    // Version 1 readers cannot open the compressed index.
    return writeUncompressedIndex()
}
