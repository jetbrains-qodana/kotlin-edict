@Deprecated("Use KotlinCompilationTask instead", level = DeprecationLevel.ERROR)
interface KotlinCompile<Options>

interface KotlinCompilationTask<Options>
interface KotlinMultiplatformCommonOptions : KotlinMultiplatformCommonCompilerOptions
interface KotlinMultiplatformCommonCompilerOptions
@Suppress("DEPRECATION_ERROR", "DEPRECATION")
interface KotlinCommonCompile : KotlinCompile<KotlinMultiplatformCommonOptions>,
    KotlinCompilationTask<KotlinMultiplatformCommonCompilerOptions>
