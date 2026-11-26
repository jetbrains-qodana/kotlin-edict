package org.jetbrains.kotlin.buildtools.internal.arguments

import java.nio.file.Path

public class ProfileCompilerCommandImpl(
    public val profilerPath: Path,
    public val command: String,
    public val outputDir: Path,
)
