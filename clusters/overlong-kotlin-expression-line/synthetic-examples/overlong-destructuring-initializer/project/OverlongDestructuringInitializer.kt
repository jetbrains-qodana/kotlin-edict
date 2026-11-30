fun describeEntry(previousCompilerArgumentAndItsCorrespondingSnapshot: Pair<String, String>): String {
    val (previousCompilerArgumentFromTheBuildInvocation, contentSnapshotForThatCompilerArgument) = previousCompilerArgumentAndItsCorrespondingSnapshot
    return "$previousCompilerArgumentFromTheBuildInvocation: $contentSnapshotForThatCompilerArgument"
}
