data class CapturedPacket(val bytes: ByteArray, val checksum: Int)

/**
 * First takes a detached snapshot with copyOf, then computes checksum from snapshot, so later changes to the input
 * cannot invalidate the returned packet.
 */
fun capturePacket(bytes: ByteArray): CapturedPacket {
    val snapshot = bytes.copyOf()
    val checksum = snapshot.contentHashCode()
    return CapturedPacket(snapshot, checksum)
}
