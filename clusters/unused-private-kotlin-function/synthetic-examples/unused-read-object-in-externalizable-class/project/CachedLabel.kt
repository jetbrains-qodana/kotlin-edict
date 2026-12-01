import java.io.Externalizable
import java.io.ObjectInput
import java.io.ObjectInputStream
import java.io.ObjectOutput

class CachedLabel() : Externalizable {
    private var label: String = ""

    override fun writeExternal(output: ObjectOutput) {
        output.writeUTF(label)
    }

    override fun readExternal(input: ObjectInput) {
        label = input.readUTF()
    }

    private fun readObject(input: ObjectInputStream) {
        input.defaultReadObject()
    }
}
