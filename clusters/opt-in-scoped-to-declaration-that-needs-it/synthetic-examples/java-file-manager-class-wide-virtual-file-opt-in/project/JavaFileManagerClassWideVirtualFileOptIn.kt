@OptIn(VirtualFileBasedApi::class)
class KotlinCliJavaFileManagerImpl(private val myPsiManager: PsiManager) : CoreJavaFileManager(myPsiManager), KotlinCliJavaFileManager {
    private var perfManager: PerformanceManager? = null
    private lateinit var index: JvmDependenciesIndex
    private lateinit var singleJavaFileRootsIndex: SingleJavaFileRootsIndex
    private val topLevelClassesCache = mutableMapOf<FqName, SmartList<BinaryClassFileHandle>?>()
    private val allScope = GlobalSearchScope.allScope(myPsiManager.project)
    private var usePsiClassFilesReading = false
    private val binaryCache = BinaryJavaClasses()
    private val signatureParsingComponent = BinaryClassSignatureParser()

    fun initialize(
        index: JvmDependenciesIndex,
        singleJavaFileRootsIndex: SingleJavaFileRootsIndex,
        usePsiClassFilesReading: Boolean,
        perfManager: PerformanceManager?,
    ) {
        this.index = index
        this.singleJavaFileRootsIndex = singleJavaFileRootsIndex
        this.usePsiClassFilesReading = usePsiClassFilesReading
        this.perfManager = perfManager
    }

    private fun findPsiClass(classId: ClassId, searchScope: GlobalSearchScope): PsiClass? {
        return perfManager.tryMeasureSideTime(PhaseSideType.FindJavaClass) {
            findFileForTopLevelClass(classId, searchScope)?.virtualFile?.findPsiClassInVirtualFile(classId.relativeClassName.asString())
        }
    }

    private fun findFileForTopLevelClass(classId: ClassId, searchScope: GlobalSearchScope): BinaryClassFileHandle? {
        val outerMostClassFqName = classId.packageFqName.child(classId.relativeClassName.pathSegments().first())
        return topLevelClassesCache.getOrPut(outerMostClassFqName) {
            val outerMostClassId = ClassId.topLevel(outerMostClassFqName)
            singleJavaFileRootsIndex.findJavaSourceClassFile(outerMostClassId)?.let { SmartList(it) }
                ?: SmartList(index.findClassFiles(outerMostClassId, RELEVANT_JAVA_FILE_EXTENSIONS)).takeIf { it.isNotEmpty() }
        }?.firstOrNull { it.virtualFile in searchScope }
    }

    fun findClass(classId: ClassId, searchScope: GlobalSearchScope) = findClass(JavaClassFinder.Request(classId), searchScope)

    fun findClassOnClasspath(classId: ClassId): JavaClass? = findClass(JavaClassFinder.Request(classId), allScope)

    override fun findClass(request: JavaClassFinder.Request, searchScope: GlobalSearchScope): JavaClass? {
        val (classId, classFileContentFromRequest, outerClassFromRequest) = request
        val classFile = findFileForTopLevelClass(classId, searchScope) ?: return null
        val virtualFile = classFile.virtualFile
        if (!usePsiClassFilesReading && (virtualFile.extension == "class" || virtualFile.extension == "sig")) {
            return readBinaryJavaClass(
                classId = classId,
                topLevelClassFile = classFile,
                classFileContent = classFileContentFromRequest,
                outerClassFromRequest = outerClassFromRequest,
                binaryCache = binaryCache,
                signatureParser = signatureParsingComponent,
                findOuterClass = { outerClassId -> findClass(outerClassId, searchScope) },
                resolveCrossReference = { findClass(it, allScope) },
            )
        }
        return virtualFile.findPsiClassInVirtualFile(classId.relativeClassName.asString())
            ?.let { createJavaClassByPsiClass(it) }
            ?.takeIf { it.classId == classId }
    }

    override fun findClass(qName: String, scope: GlobalSearchScope): PsiClass? {
        forEachClassId(qName) { classId ->
            findPsiClass(classId, scope)?.let { return it }
        }
        return null
    }

    private inline fun forEachClassId(fqName: String, block: (ClassId) -> Unit) {
        var classId = fqName.toSafeTopLevelClassId() ?: return
        while (true) {
            block(classId)
            val packageFqName = classId.packageFqName
            if (packageFqName.isRoot) break
            classId = ClassId(
                packageFqName.parent(),
                FqName(packageFqName.shortName().asString() + "." + classId.relativeClassName.asString()),
                isLocal = false,
            )
        }
    }

    override fun findClasses(qName: String, scope: GlobalSearchScope): Array<PsiClass> =
        perfManager.tryMeasureSideTime(PhaseSideType.FindJavaClass) {
            val result = ArrayList<PsiClass>(1)
            forEachClassId(qName) { classId ->
                val relativeClassName = classId.relativeClassName.asString()
                result.addIfNotNull(
                    singleJavaFileRootsIndex.findJavaSourceClass(classId)
                        ?.takeIf { it in scope }
                        ?.findPsiClassInVirtualFile(relativeClassName)
                )
                val topLevelClassId = if (classId.isNestedClass) classId.outermostClassId else classId
                index.findClassFiles(topLevelClassId, RELEVANT_JAVA_FILE_EXTENSIONS).forEach { classFile ->
                    result.addIfNotNull(
                        classFile.virtualFile
                            .takeIf { it in scope }
                            ?.findPsiClassInVirtualFile(relativeClassName)
                    )
                }
                if (result.isNotEmpty()) return@tryMeasureSideTime result.toTypedArray()
            }
            PsiClass.EMPTY_ARRAY
        }

    override fun getNonTrivialPackagePrefixes(): Collection<String> = emptyList()

    private fun createJavaClassByPsiClass(psiClass: PsiClass): JavaClassImpl = TODO()
    private fun VirtualFile.findPsiClassInVirtualFile(classNameWithInnerClasses: String): PsiClass? = TODO()
}

@RequiresOptIn(
    message = "Reads classes through IntelliJ Platform VirtualFiles; prefer BinaryClassFileHandle",
    level = RequiresOptIn.Level.ERROR,
)
@Retention(AnnotationRetention.BINARY)
@Target(AnnotationTarget.CLASS, AnnotationTarget.FUNCTION, AnnotationTarget.PROPERTY, AnnotationTarget.CONSTRUCTOR)
annotation class VirtualFileBasedApi

interface BinaryClassFileHandle

interface VirtualFileBackedClassFileHandle : BinaryClassFileHandle {
    @VirtualFileBasedApi
    val virtualFile: VirtualFile
}

@VirtualFileBasedApi
val BinaryClassFileHandle.virtualFile: VirtualFile
    get() = (this as VirtualFileBackedClassFileHandle).virtualFile

class Project
class PsiManager(val project: Project)
interface PsiClass {
    companion object {
        val EMPTY_ARRAY: Array<PsiClass> = emptyArray()
    }
}
abstract class VirtualFile {
    abstract val extension: String?
}
abstract class GlobalSearchScope {
    abstract operator fun contains(file: VirtualFile): Boolean
    companion object {
        fun allScope(project: Project): GlobalSearchScope = TODO()
    }
}
interface JavaFileManager {
    fun findClass(qName: String, scope: GlobalSearchScope): PsiClass?
    fun findClasses(qName: String, scope: GlobalSearchScope): Array<PsiClass>
    fun getNonTrivialPackagePrefixes(): Collection<String>
}
abstract class CoreJavaFileManager(psiManager: PsiManager) : JavaFileManager
interface KotlinCliJavaFileManager : JavaFileManager {
    fun findClass(request: JavaClassFinder.Request, searchScope: GlobalSearchScope): JavaClass?
}
interface JavaClassFinder {
    data class Request(val classId: ClassId, val previouslyFoundClassFileContent: ByteArray? = null, val outerClass: JavaClass? = null)
}
interface JavaClass
class JavaClassImpl : JavaClass
val JavaClass.classId: ClassId? get() = TODO()
class BinaryJavaClasses
class BinaryClassSignatureParser
fun readBinaryJavaClass(
    classId: ClassId,
    topLevelClassFile: BinaryClassFileHandle,
    classFileContent: ByteArray?,
    outerClassFromRequest: JavaClass?,
    binaryCache: BinaryJavaClasses,
    signatureParser: BinaryClassSignatureParser,
    findOuterClass: (ClassId) -> JavaClass?,
    resolveCrossReference: (ClassId) -> JavaClass?,
): JavaClass? = TODO()

class ClassId(val packageFqName: FqName, val relativeClassName: FqName, val isLocal: Boolean) {
    val isNestedClass: Boolean get() = TODO()
    val outermostClassId: ClassId get() = TODO()
    companion object {
        fun topLevel(fqName: FqName): ClassId = TODO()
    }
}
class FqName(private val name: String) {
    val isRoot: Boolean get() = name.isEmpty()
    fun asString(): String = name
    fun child(name: Name): FqName = TODO()
    fun parent(): FqName = TODO()
    fun shortName(): Name = TODO()
    fun pathSegments(): List<Name> = TODO()
}
class Name(private val name: String) {
    fun asString(): String = name
}
private fun String.toSafeTopLevelClassId(): ClassId? = TODO()

interface JvmDependenciesIndex {
    fun findClassFiles(classId: ClassId, acceptedExtensions: JavaFileExtensions): Collection<BinaryClassFileHandle>
}
class SingleJavaFileRootsIndex {
    fun findJavaSourceClassFile(classId: ClassId): BinaryClassFileHandle? = TODO()
    fun findJavaSourceClass(classId: ClassId): VirtualFile? = TODO()
}
enum class JavaFileExtension { CLASS, SIG, JAVA }
class JavaFileExtensions(vararg extensions: JavaFileExtension)
private val RELEVANT_JAVA_FILE_EXTENSIONS = JavaFileExtensions(JavaFileExtension.CLASS, JavaFileExtension.SIG, JavaFileExtension.JAVA)
class SmartList<T> : ArrayList<T> {
    constructor(element: T) : super(listOf(element))
    constructor(elements: Collection<T>) : super(elements)
}
private fun <T : Any> MutableCollection<T>.addIfNotNull(element: T?) {
    if (element != null) add(element)
}
abstract class PerformanceManager {
    abstract fun <T> measureSideTime(phaseSideType: PhaseSideType, block: () -> T): T
}
enum class PhaseSideType { FindJavaClass }
fun <T> PerformanceManager?.tryMeasureSideTime(phaseSideType: PhaseSideType, block: () -> T): T {
    return if (this == null) block() else measureSideTime(phaseSideType, block)
}
