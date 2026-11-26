import java.nio.file.Path

private class AccessPolicy(val insideRoot: String, val outsideRoot: String)

private fun accessPolicy(path: Path, root: Path, policy: AccessPolicy): String {
    val isInsideRoot = path.startsWith(root)
    return if (isInsideRoot) policy.insideRoot else policy.outsideRoot
}