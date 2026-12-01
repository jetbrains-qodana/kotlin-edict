package org.jetbrains.kotlin.incremental.dirtyFiles

import java.io.File
import java.io.Serializable
import org.jetbrains.kotlin.incremental.dirtyFiles.ChangedFiles.DeterminableFiles
import org.jetbrains.kotlin.incremental.dirtyFiles.IncrementalCompilerRunner.CompilationMode

internal class JvmSourcesToCompileCalculator(
    private val changedFiles: DeterminableFiles.Known,
) {
    private fun DeterminableFiles.Known.findFullRebuildReasonOnSpecificFilesChange(): BuildAttribute? {
        modified.forEach { fullRebuildOnSpecificFilesChangeReasons[it.name]?.let { reason -> return reason } }
        removed.forEach { fullRebuildOnSpecificFilesChangeReasons[it.name]?.let { reason -> return reason } }
        return null
    }

    private fun calculateSourcesToCompileImpl(impactedFilesDeterminer: ImpactedFilesDeterminer): CompilationMode {
        changedFiles.findFullRebuildReasonOnSpecificFilesChange()?.let { return CompilationMode.Rebuild(it) }

        return when (val changedAndImpactedSymbols = impactedFilesDeterminer.determineChangedAndImpactedSymbols()) {
            is ChangesEither.Unknown -> CompilationMode.Rebuild(changedAndImpactedSymbols.reason)
            is ChangesEither.Known -> TODO()
        }
    }

    companion object {
        private val fullRebuildOnSpecificFilesChangeReasons: Map<String, BuildAttribute> = mapOf(
            "module-info.java" to BuildAttribute.MODULE_INFO_CHANGED,
        )
    }
}

internal interface ImpactedFilesDeterminer {
    fun determineChangedAndImpactedSymbols(): ChangesEither
}

internal sealed class ChangesEither {
    internal class Known : ChangesEither()
    internal class Unknown(val reason: BuildAttribute) : ChangesEither()
}

sealed class ChangedFiles : Serializable {
    sealed class DeterminableFiles : ChangedFiles() {
        class Known(val modified: List<File>, val removed: List<File>, val forDependencies: Boolean = false) : DeterminableFiles()
    }
}

abstract class IncrementalCompilerRunner {
    sealed class CompilationMode {
        class Rebuild(val reason: BuildAttribute) : CompilationMode()
    }
}

enum class BuildAttributeKind { REBUILD_REASON }

enum class BuildAttribute(val kind: BuildAttributeKind, val readableString: String) {
    MODULE_INFO_CHANGED(BuildAttributeKind.REBUILD_REASON, "module-info.java changed"),
}
