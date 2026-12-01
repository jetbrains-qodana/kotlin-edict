package edict.examples.rebuild

import java.io.File
import java.io.Serializable

internal interface ImpactedFilesDeterminer {
    fun determineChangedAndImpactedSymbols(): ChangesEither
}

internal class JvmSourcesToCompileCalculator(
    private val changedFiles: ChangedFiles.DeterminableFiles.Known,
) {
    private fun calculateSourcesToCompileImpl(
        impactedFilesDeterminer: ImpactedFilesDeterminer,
    ): CompilationMode {
        changedFiles.findRebuildReasonByFileName()?.let { return CompilationMode.Rebuild(it) }

        val changedAndImpactedSymbols = impactedFilesDeterminer.determineChangedAndImpactedSymbols()
        return when (changedAndImpactedSymbols) {
            is ChangesEither.Unknown -> CompilationMode.Rebuild(changedAndImpactedSymbols.reason)
            is ChangesEither.Known -> calculateSourcesToCompileWithKnownChanges(changedFiles, changedAndImpactedSymbols)
        }
    }

    private fun ChangedFiles.DeterminableFiles.Known.findRebuildReasonByFileName(): BuildAttribute? =
        (modified + removed).firstNotNullOfOrNull { rebuildReasonsByFileName[it.name] }

    private fun calculateSourcesToCompileWithKnownChanges(
        changedFiles: ChangedFiles.DeterminableFiles.Known,
        changedAndImpactedSymbols: ChangesEither.Known,
    ): CompilationMode = TODO()

    companion object {
        private val rebuildReasonsByFileName: Map<String, BuildAttribute> = mapOf(
            "module-info.java" to BuildAttribute.MODULE_INFO_CHANGED,
            "package-info.java" to BuildAttribute.PACKAGE_INFO_CHANGED,
        )
    }
}

sealed class ChangedFiles : Serializable {
    sealed class DeterminableFiles : ChangedFiles() {
        class Known(
            val modified: List<File>,
            val removed: List<File>,
            val forDependencies: Boolean = false,
        ) : DeterminableFiles()
    }
}

internal sealed class ChangesEither {
    internal class Known : ChangesEither()
    internal class Unknown(val reason: BuildAttribute) : ChangesEither()
}

sealed class CompilationMode {
    class Rebuild(val reason: BuildAttribute) : CompilationMode()
}

enum class BuildAttributeKind { REBUILD_REASON }

enum class BuildAttribute(val kind: BuildAttributeKind, val readableString: String) : Serializable {
    MODULE_INFO_CHANGED(BuildAttributeKind.REBUILD_REASON, "module-info.java changed"),
    PACKAGE_INFO_CHANGED(BuildAttributeKind.REBUILD_REASON, "a package-info.java changed"),
}
