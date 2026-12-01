package org.jetbrains.kotlin.cli.jvm.compiler

import com.intellij.openapi.project.Project
import com.intellij.openapi.vfs.VirtualFileSystem
import org.jetbrains.kotlin.compiler.plugin.CompilerPluginRegistrar

open class VfsBasedProjectEnvironment(
    val project: Project,
    val knownFileSystems: List<VirtualFileSystem>,
)
