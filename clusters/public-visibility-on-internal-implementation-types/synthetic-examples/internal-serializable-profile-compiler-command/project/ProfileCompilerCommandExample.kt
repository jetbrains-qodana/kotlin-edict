@file:UseSerializers(PathAsStringSerializer::class)

package org.jetbrains.kotlin.buildtools.internal.arguments

import kotlinx.serialization.KSerializer
import kotlinx.serialization.Serializable
import kotlinx.serialization.UseSerializers
import kotlinx.serialization.descriptors.PrimitiveKind
import kotlinx.serialization.descriptors.PrimitiveSerialDescriptor
import kotlinx.serialization.encoding.Decoder
import kotlinx.serialization.encoding.Encoder
import org.jetbrains.kotlin.buildtools.api.arguments.ExperimentalCompilerArgument
import org.jetbrains.kotlin.buildtools.api.arguments.ProfileCompilerCommand
import java.nio.file.Path
import kotlin.io.path.Path

@Serializable
internal class ProfileCompilerCommandImpl(
    val profilerPath: Path,
    val command: String,
    val outputDir: Path,
) {
    @OptIn(ExperimentalCompilerArgument::class)
    internal fun toApi(): ProfileCompilerCommand = ProfileCompilerCommand(profilerPath, command, outputDir)
}

@OptIn(ExperimentalCompilerArgument::class)
internal fun ProfileCompilerCommand.toImpl(): ProfileCompilerCommandImpl =
    ProfileCompilerCommandImpl(profilerPath, command, outputDir)

internal object PathAsStringSerializer : KSerializer<Path> {
    override val descriptor = PrimitiveSerialDescriptor("Path", PrimitiveKind.STRING)

    override fun serialize(encoder: Encoder, value: Path) = encoder.encodeString(value.toFile().path)

    override fun deserialize(decoder: Decoder): Path = Path(decoder.decodeString())
}
