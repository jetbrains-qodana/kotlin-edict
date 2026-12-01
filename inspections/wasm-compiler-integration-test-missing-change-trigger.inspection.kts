import org.jetbrains.kotlin.analysis.api.KaSession
import org.jetbrains.kotlin.analysis.api.analyze
import org.jetbrains.kotlin.analysis.api.annotations.KaAnnotation
import org.jetbrains.kotlin.analysis.api.annotations.KaAnnotationValue
import org.jetbrains.kotlin.analysis.api.components.containingDeclaration
import org.jetbrains.kotlin.analysis.api.symbols.KaNamedClassSymbol
import org.jetbrains.kotlin.analysis.api.symbols.symbol
import org.jetbrains.kotlin.lexer.KtTokens
import org.jetbrains.kotlin.name.ClassId
import org.jetbrains.kotlin.psi.KtAnnotationEntry
import org.jetbrains.kotlin.psi.KtClass
import org.jetbrains.kotlin.psi.KtFile
import org.jetbrains.kotlin.psi.KtNamedFunction

enum class TagRole { GRADLE_CHANGES, WASM_CHANGES, WASM_TEST }

val gradlePackage = "org.jetbrains.kotlin.gradle"
val federationPackage = "org.jetbrains.kotlin.testFederation"
val junitTag = "org.junit.jupiter.api.Tag"
val wasmTestAnnotations = setOf(
    "$gradlePackage.testbase.WasmGradlePluginTests",
    "$gradlePackage.testbase.WasmJsGradlePluginTests",
    "$gradlePackage.testbase.WasmWasiGradlePluginTests",
)

fun roleOfTag(value: String): TagRole? = when (value) {
    "contract:Gradle" -> TagRole.GRADLE_CHANGES
    "contract:Wasm" -> TagRole.WASM_CHANGES
    "WasmKGP", "WasmJsKGP", "WasmWasiKGP" -> TagRole.WASM_TEST
    else -> null
}

fun KaSession.isTag(annotation: KaAnnotation, file: KtFile, tagCache: MutableMap<ClassId, Boolean?>): Boolean? {
    val id = annotation.classId ?: return null
    val constructor = annotation.constructorSymbol ?: return null
    if (id.asSingleFqName().asString() == junitTag) return true
    if (id.shortClassName.asString() != "Tag") return false
    if (id in tagCache) return tagCache[id]
    val declaration = constructor.containingDeclaration as? KaNamedClassSymbol ?: return null
    return (declaration.psi?.containingFile == file).let { inCurrentFile ->
        if (inCurrentFile) hasRuntimeTagMetadata(declaration) else false
    }.also { tagCache[id] = it }
}

fun hasRuntimeTagMetadata(declaration: KaNamedClassSymbol): Boolean? {
    val metadata = declaration.annotations
    if (metadata.any { it.classId == null || it.constructorSymbol == null }) return null
    return metadata.any { it.classId?.asSingleFqName()?.asString() == "kotlin.annotation.Repeatable" } && metadata.any {
        it.classId?.asSingleFqName()?.asString() == "kotlin.annotation.Retention" &&
            (it.arguments.singleOrNull()?.expression as? KaAnnotationValue.EnumEntryValue)
                ?.callableId?.asSingleFqName()?.asString() == "kotlin.annotation.AnnotationRetention.RUNTIME"
    }
}

fun KaAnnotation.tagValue(): String? =
    (arguments.singleOrNull { it.name.asString() == "value" }?.expression as? KaAnnotationValue.ConstantValue)
        ?.value?.value as? String

fun KaSession.annotationRoles(
    annotation: KaAnnotation,
    file: KtFile,
    tagCache: MutableMap<ClassId, Boolean?>,
    roleCache: MutableMap<ClassId, Set<TagRole>?>,
): Set<TagRole>? {
    val id = annotation.classId ?: return null
    val constructor = annotation.constructorSymbol ?: return null
    val name = id.asSingleFqName().asString()
    if (name == "$federationPackage.MustRunOnChangesInGradle") return setOf(TagRole.GRADLE_CHANGES)
    if (name == "$federationPackage.MustRunOnChangesInWasm") return setOf(TagRole.WASM_CHANGES)
    if (name in wasmTestAnnotations) return setOf(TagRole.WASM_TEST)
    if (isTag(annotation, file, tagCache) ?: return null) return annotation.tagValue()?.let { setOfNotNull(roleOfTag(it)) }
    if (id in roleCache) return roleCache[id]
    val declaration = constructor.containingDeclaration as? KaNamedClassSymbol ?: return null
    return directTagRoles(declaration, file, tagCache).also { roleCache[id] = it }
}

fun KaSession.directTagRoles(
    declaration: KaNamedClassSymbol,
    file: KtFile,
    tagCache: MutableMap<ClassId, Boolean?>,
): Set<TagRole>? {
    val roles = mutableSetOf<TagRole>()
    for (metaAnnotation in declaration.annotations) {
        if (!(isTag(metaAnnotation, file, tagCache) ?: return null)) continue
        val tag = metaAnnotation.tagValue() ?: return null
        roleOfTag(tag)?.let(roles::add)
    }
    return roles
}

val inspectionTool = localInspection { psiFile, inspection ->
    val file = psiFile as? KtFile ?: return@localInspection
    val packageName = file.packageFqName.asString()
    if (packageName != gradlePackage && !packageName.startsWith("$gradlePackage.")) return@localInspection
    val candidates = file.descendantsOfType<KtClass>().filter {
        !it.isAnnotation() && !it.isInterface() && !it.isEnum() && !it.hasModifier(KtTokens.ABSTRACT_KEYWORD) &&
            it.annotationEntries.isNotEmpty()
    }.toList()
    if (candidates.isEmpty()) return@localInspection

    analyze(file) {
        val tagCache = mutableMapOf<ClassId, Boolean?>()
        val roleCache = mutableMapOf<ClassId, Set<TagRole>?>()
        for (candidate in candidates) {
            val annotations = candidate.symbol.annotations
            val classified = annotations.map { it to annotationRoles(it, file, tagCache, roleCache) }
            if (classified.any { (_, roles) -> roles == null || TagRole.WASM_CHANGES in roles }) continue
            val trigger = classified.firstOrNull { (_, roles) -> roles?.contains(TagRole.GRADLE_CHANGES) == true }
                ?.first?.psi as? KtAnnotationEntry ?: continue
            val wasmSuite = classified.any { (_, roles) -> roles?.contains(TagRole.WASM_TEST) == true }
            val hasWasmMethod = !wasmSuite && candidate.declarations.filterIsInstance<KtNamedFunction>().any { method ->
                method.annotationEntries.isNotEmpty() && method.symbol.annotations.any {
                    annotationRoles(it, file, tagCache, roleCache)?.contains(TagRole.WASM_TEST) == true
                }
            }
            if (wasmSuite || hasWasmMethod) {
                inspection.registerProblem(trigger, "Wasm Gradle plugin test class has no explicit Wasm change trigger")
            }
        }
    }
}

listOf(
    InspectionKts(
        id = "wasm-compiler-integration-test-missing-change-trigger",
        name = "Wasm Gradle plugin test class without an explicit Wasm change trigger",
        htmlDescription = """
            <p>Reports a class-level Gradle change trigger on a Kotlin Gradle plugin test class tagged for Wasm,
            or declaring a Wasm-tagged test method, when the class has no explicit Wasm change trigger.</p>
            <p>Use <code>@MustRunOnChangesInWasm</code> at class scope for Wasm coverage. A platform test tag or
            a trigger on an individual method does not declare this trigger on the class itself.</p>
        """.trimIndent(),
        localTool = inspectionTool,
        level = HighlightDisplayLevel.WARNING,
        language = "kotlin",
    ),
)
