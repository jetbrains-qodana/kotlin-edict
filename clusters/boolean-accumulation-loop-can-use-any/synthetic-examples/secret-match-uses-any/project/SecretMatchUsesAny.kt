import java.security.MessageDigest

class SecretRegistry(private val secretsByPort: Map<Int, ByteArray>) {
    fun isAccepted(secret: ByteArray): Boolean {
        return secretsByPort.values.any { MessageDigest.isEqual(it, secret) }
    }
}
