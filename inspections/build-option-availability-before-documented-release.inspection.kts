import com.intellij.openapi.progress.ProgressManager
import org.jetbrains.kotlin.analysis.api.KaExperimentalApi
import org.jetbrains.kotlin.analysis.api.KaSession
import org.jetbrains.kotlin.analysis.api.resolution.KaFunctionCall
import org.jetbrains.kotlin.analysis.api.resolution.resolveSuccessfulCall
import org.jetbrains.kotlin.analysis.api.session.analyze
import org.jetbrains.kotlin.analysis.api.symbols.KaConstructorSymbol
import org.jetbrains.kotlin.analysis.api.types.KaClassType
import org.jetbrains.kotlin.psi.KtCallExpression
import org.jetbrains.kotlin.psi.KtConstantExpression
import org.jetbrains.kotlin.psi.KtDotQualifiedExpression
import org.jetbrains.kotlin.psi.KtExpression
import org.jetbrains.kotlin.psi.KtFile
import org.jetbrains.kotlin.psi.KtProperty
import org.jetbrains.kotlin.psi.KtPsiUtil

val buildToolsApi = "org.jetbrains.kotlin.buildtools.api"
val releaseVersionClass = "$buildToolsApi.KotlinReleaseVersion"
val documentedReleasePattern = Regex("[0-9]+\\.[0-9]+(?:\\.[0-9]+)?")

fun KtExpression.directCall(): KtCallExpression? = when (val expression = KtPsiUtil.deparenthesize(this)) {
    is KtCallExpression -> expression
    is KtDotQualifiedExpression -> expression.selectorExpression as? KtCallExpression
    else -> null
}

fun KtProperty.documentedRelease(): KotlinVersion? {
    val tag = docComment?.getDefaultSection()?.findTagsByName("since")?.singleOrNull() ?: return null
    val content = tag.getContent().trim()
    if (!documentedReleasePattern.matches(content)) return null
    val parts = content.split('.').map { it.toIntOrNull()?.takeIf { number -> number in 0..255 } ?: return null }
    return KotlinVersion(parts[0], parts[1], parts.getOrElse(2) { 0 })
}

context(_: KaSession)
@OptIn(KaExperimentalApi::class)
fun KtCallExpression.resolvedFunction(): KaFunctionCall<*>? = resolveSuccessfulCall() as? KaFunctionCall<*>

context(_: KaSession)
fun releaseVersion(expression: KtExpression): KotlinVersion? {
    val call = expression.directCall() ?: return null
    val resolved = call.resolvedFunction() ?: return null
    val constructor = resolved.signature.symbol as? KaConstructorSymbol ?: return null
    if (constructor.containingClassId?.asSingleFqName()?.asString() != releaseVersionClass) return null
    val mapping = resolved.valueArgumentMapping.entries.associate { it.value.symbol.name.asString() to it.key }
    val components = listOf("major", "minor", "patch").map { component ->
        val literal = KtPsiUtil.deparenthesize(mapping[component]) as? KtConstantExpression ?: return null
        literal.text.toIntOrNull()?.takeIf { it in 0..255 } ?: return null
    }
    return KotlinVersion(components[0], components[1], components[2])
}

val availabilityBeforeDocumentation = localInspection { psiFile, inspection ->
    val file = psiFile as? KtFile ?: return@localInspection
    for (property in file.descendantsOfType<KtProperty>()) {
        ProgressManager.checkCanceled()
        if (property.isLocal) continue
        val documented = property.documentedRelease() ?: continue
        val initializer = property.initializer?.directCall() ?: continue
        if (initializer.valueArguments.none { it.getArgumentExpression()?.directCall() != null }) continue
        val mismatch = analyze(initializer) {
            val resolved = initializer.resolvedFunction() ?: return@analyze null
            val constructor = resolved.signature.symbol as? KaConstructorSymbol ?: return@analyze null
            val ownerPackage = constructor.containingClassId?.packageFqName?.asString() ?: return@analyze null
            if (ownerPackage != buildToolsApi && !ownerPackage.startsWith("$buildToolsApi.")) return@analyze null
            val argument = resolved.valueArgumentMapping.entries.singleOrNull { entry ->
                entry.value.symbol.name.asString() == "availableSinceVersion" &&
                    (entry.value.returnType as? KaClassType)?.classId?.asSingleFqName()?.asString() == releaseVersionClass
            }?.key ?: return@analyze null
            val available = releaseVersion(argument) ?: return@analyze null
            if (available < documented) argument to available else null
        } ?: continue
        val (argument, available) = mismatch
        inspection.registerProblem(argument, "Option availability ($available) predates its documented @since release ($documented)")
    }
}

listOf(
    InspectionKts(
        id = "build-option-availability-before-documented-release",
        language = "kotlin",
        localTool = availabilityBeforeDocumentation,
        name = "Build option availability predates its documented release",
        htmlDescription = """
            <html><body>
            Reports a directly specified Build Tools option availability version that is earlier than the explicit
            <code>@since</code> version on the same option property. Review whether the documented API release
            and the supported compiler release are intentionally different or whether one needs correction.
            This inspection does not infer a release from the branch or release schedule.
            </body></html>
        """.trimIndent(),
        level = HighlightDisplayLevel.WARNING,
    )
)
