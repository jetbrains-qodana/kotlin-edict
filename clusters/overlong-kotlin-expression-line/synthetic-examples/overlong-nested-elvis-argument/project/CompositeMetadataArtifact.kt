import java.io.File

internal class CompositeMetadataArtifactImpl(
    private val kotlinProjectStructureMetadata: KotlinProjectStructureMetadata,
    private val primaryArtifactFile: File,
    private val hostSpecificArtifactFilesBySourceSetName: Map<String, File>,
) {
    inner class CompositeMetadataArtifactContentImpl {
        private val sourceSetsImpl = kotlinProjectStructureMetadata.sourceSetNames.associateWith { sourceSetName ->
            SourceSetContentImpl(this, sourceSetName, ArtifactFile(hostSpecificArtifactFilesBySourceSetName[sourceSetName] ?: primaryArtifactFile))
        }
    }

    private class SourceSetContentImpl(
        val containingArtifactContent: CompositeMetadataArtifactContentImpl,
        val sourceSetName: String,
        val artifactFile: ArtifactFile,
    )

    private class ArtifactFile(val file: File)
}

internal class KotlinProjectStructureMetadata(val sourceSetNames: Set<String>)
