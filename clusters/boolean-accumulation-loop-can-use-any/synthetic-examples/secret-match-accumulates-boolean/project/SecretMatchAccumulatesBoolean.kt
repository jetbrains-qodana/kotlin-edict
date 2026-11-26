import java.security.MessageDigest

class SecretRegistry(private val secretsByPort: Map<Int, ByteArray>) {
    fun isAccepted(secret: ByteArray): Boolean {
        var accepted = false
        for (known in secretsByPort.values) {
            if (MessageDigest.isEqual(known, secret)) accepted = true
        }
        return accepted
    }
}
