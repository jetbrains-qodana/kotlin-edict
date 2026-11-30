import java.io.File

class CliJavaModuleFinder(
    private val jdkHome: File?,
    private val configuration: CompilerConfiguration,
    private val findClassOnClasspath: ClassIdToJavaClass,
    private val jdkRelease: Int?,
) : JavaModuleFinder {
    private val modulesRoot = jdkHome?.path?.let(::findJrtRoot)?.findChild("modules")
    private val systemModulesCache = mutableMapOf<String, JavaModule.Explicit>()

    override fun findModule(name: String): JavaModule? = modulesRoot?.findChild(name)?.let(this::findSystemModule)

    private fun findSystemModule(moduleRoot: VirtualFile, useSig: Boolean = false): JavaModule.Explicit? {
        val file = moduleRoot.findChild(if (useSig) "module-info.sig" else "module-info.class") ?: return null
        val moduleInfo = readJavaModuleInfo(file, findClassOnClasspath) ?: return null
        return systemModulesCache.getOrPut(moduleInfo.moduleName) { JavaModule.Explicit(moduleInfo) }
    }
}

fun createCoreEnvironmentModuleFinder(
    jdkHome: File?,
    configuration: CompilerConfiguration,
    javaFileManager: KotlinCliJavaFileManagerImpl,
    releaseTarget: Int?,
): JavaModuleFinder = CliJavaModuleFinder(jdkHome, configuration, javaFileManager::findClassOnClasspath, releaseTarget)

fun createJvmPipelineModuleFinder(
    jdkHome: File?,
    configuration: CompilerConfiguration,
    javaFileManager: KotlinCliJavaFileManagerImpl,
    jdkRelease: Int?,
): JavaModuleFinder = CliJavaModuleFinder(jdkHome, configuration, javaFileManager::findClassOnClasspath, jdkRelease)

class ClasspathRootsResolverModuleInfoTest {
    fun createTestResolver(configuration: CompilerConfiguration): ClasspathRootsResolver =
        configuration.resolver(findClassOnClasspath = { null })

    private fun CompilerConfiguration.resolver(findClassOnClasspath: ClassIdToJavaClass): ClasspathRootsResolver =
        ClasspathRootsResolver(
            javaModuleFinder = CliJavaModuleFinder(jdkHome = null, this, findClassOnClasspath, jdkRelease = 8),
            findClassOnClasspath = findClassOnClasspath,
        )
}

class ClasspathRootsResolver(
    val javaModuleFinder: JavaModuleFinder,
    val findClassOnClasspath: ClassIdToJavaClass,
)

fun interface JavaModuleFinder {
    fun findModule(name: String): JavaModule?
}

interface JavaModule {
    class Explicit(val moduleInfo: JavaModuleInfo) : JavaModule
}

typealias ClassIdToJavaClass = (ClassId) -> JavaClass?

internal fun readJavaModuleInfo(file: VirtualFile, classesByClassId: ClassIdToJavaClass): JavaModuleInfo? {
    val moduleName = file.moduleName ?: return null
    return JavaModuleInfo(moduleName, file.annotationClassIds.map { BinaryJavaAnnotation(it, ClassifierResolutionContext(classesByClassId)) })
}

class ClassifierResolutionContext(private val classesByQName: ClassIdToJavaClass) {
    fun resolveByClassId(classId: ClassId): JavaClass? = classesByQName(classId)
}

class BinaryJavaAnnotation(classId: ClassId, context: ClassifierResolutionContext) {
    private val classifierResolutionResult by lazy(LazyThreadSafetyMode.NONE) { context.resolveByClassId(classId) }
    fun resolve(): JavaClass? = classifierResolutionResult
}

class JavaModuleInfo(val moduleName: String, val annotations: List<BinaryJavaAnnotation>)
class CompilerConfiguration
class ClassId
interface JavaClass

class KotlinCliJavaFileManagerImpl {
    fun findClassOnClasspath(classId: ClassId): JavaClass? = TODO()
}

interface VirtualFile {
    val moduleName: String?
    val annotationClassIds: List<ClassId>
    fun findChild(name: String): VirtualFile?
}

private fun findJrtRoot(jdkHomePath: String): VirtualFile? = TODO()
