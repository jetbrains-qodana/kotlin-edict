package org.jetbrains.kotlin.light.classes.symbol.methods.examples

import com.intellij.psi.*
import com.intellij.psi.impl.light.LightIdentifier
import com.intellij.psi.util.PsiTypesUtil
import org.jetbrains.kotlin.analysis.api.symbols.KaNamedClassSymbol
import org.jetbrains.kotlin.analysis.api.symbols.pointers.KaSymbolPointer
import org.jetbrains.kotlin.asJava.classes.METHOD_INDEX_BASE
import org.jetbrains.kotlin.asJava.classes.lazyPub
import org.jetbrains.kotlin.light.classes.symbol.annotations.EmptyAnnotationsProvider
import org.jetbrains.kotlin.light.classes.symbol.annotations.GranularAnnotationsBox
import org.jetbrains.kotlin.light.classes.symbol.annotations.MethodAdditionalAnnotationsProvider
import org.jetbrains.kotlin.light.classes.symbol.classes.SymbolLightClassForClassOrObject
import org.jetbrains.kotlin.light.classes.symbol.methods.MethodGenerationMode
import org.jetbrains.kotlin.light.classes.symbol.methods.SymbolLightMethodBaseImpl
import org.jetbrains.kotlin.light.classes.symbol.modifierLists.GranularModifiersBox
import org.jetbrains.kotlin.light.classes.symbol.modifierLists.SymbolLightMemberModifierList
import org.jetbrains.kotlin.light.classes.symbol.modifierLists.with
import org.jetbrains.kotlin.light.classes.symbol.parameters.SymbolLightParameterList
import org.jetbrains.kotlin.light.classes.symbol.parameters.SymbolLightTypeParameterListBase
import org.jetbrains.kotlin.light.classes.symbol.utils.cachedValue

internal data class MethodSignature(val parameterTypes: List<PsiType>, val returnType: PsiType)

internal class SymbolLightMethodForMappedJavaCollectionStubMethod(
    containingClass: SymbolLightClassForClassOrObject,
    private val javaMethod: PsiMethod,
    private val classSubstitutor: PsiSubstitutor,
    private val name: String,
    private val isFinal: Boolean,
    private val hasImplementation: Boolean,
    private val substituteObjectWith: PsiType?,
    private val providedSignature: MethodSignature?,
) : SymbolLightMethodBaseImpl<KaNamedClassSymbol>(
    lightMemberOrigin = null,
    containingClass = containingClass,
    methodIndex = METHOD_INDEX_BASE,
    generationMode = MethodGenerationMode.Regular(),
), SyntheticElement {
    override val symbolPointer: KaSymbolPointer<KaNamedClassSymbol>
        get() = (containingClass as SymbolLightClassForClassOrObject).symbolPointer

    /**
     * Computes the type of the stub parameter mirroring [javaParameter], the parameter of [javaMethod] at [index].
     *
     * It is called lazily by [SymbolLightParameterForMappedJavaCollectionStubMethod].
     *
     * The type is taken from [providedSignature] if it is present. Otherwise, it is the type of [javaParameter] substituted with
     * [methodSubstitutor], with `Object` replaced by [substituteObjectWith].
     *
     * A boxed primitive type is then unboxed, e.g., `Integer` becomes `int`, if the parameter mirrors a Kotlin parameter of the element,
     * key, or value type:
     * - the type comes from [providedSignature], like `K` in the Kotlin variant `get(int)` of `get(Object)` in `Map<Int, V>`;
     * - `Object` is replaced by [substituteObjectWith], like in the Kotlin variant `contains(int)` of `contains(Object)` in
     *   `Collection<Int>`;
     * - the Java type is a type parameter of the collection, like `E` in `add(E)`, which becomes `add(int)` in `List<Int>`.
     *   The stubs of JDK default methods, such as `replace(K, V, V)` of `java.util.Map`, are an exception: the mutable Kotlin
     *   collection gets these methods from Java along with their Java types, so `Map<Int, Int>` gets `replace(Integer, Integer, Integer)`.
     *
     * Other types stay as they are, like `Object` in the final bridge `contains(Object)` or `Collection<? extends E>` in `addAll`.
     */
    internal fun computeParameterType(javaParameter: PsiParameter, index: Int): PsiType {
        val typeFromJava = javaParameter.type
        val providedType = providedSignature?.parameterTypes?.get(index)
        val candidateType = providedType ?: substituteType(typeFromJava)
        val shouldTryToUnbox = providedType != null ||
                (typeFromJava.isJavaLangObject() && substituteObjectWith == candidateType) ||
                (typeFromJava.isTypeParameter() && !javaMethod.hasModifierProperty(PsiModifier.DEFAULT))
        return if (shouldTryToUnbox) candidateType.unboxedOrSelf() else candidateType
    }

    private fun PsiType.unboxedOrSelf(): PsiType =
        PsiPrimitiveType.getUnboxedType(this)?.annotate(TypeAnnotationProvider.EMPTY) ?: this

    internal val methodSubstitutor: PsiSubstitutor by lazyPub {
        val ownTypeParameters = typeParameters
        if (ownTypeParameters.isEmpty()) {
            classSubstitutor
        } else {
            javaMethod.typeParameters.zip(ownTypeParameters).fold(classSubstitutor) { acc, [javaTypeParameter, ownTypeParameter] ->
                acc.put(javaTypeParameter, PsiTypesUtil.getClassType(ownTypeParameter))
            }
        }
    }

    private fun substituteType(psiType: PsiType): PsiType {
        val substituted = methodSubstitutor.substitute(psiType) ?: psiType
        return if (substituted.isJavaLangObject() && substituteObjectWith != null) {
            substituteObjectWith
        } else {
            substituted
        }
    }

    private val _parameterList by lazyPub {
        SymbolLightParameterList(parent = this) { builder ->
            javaMethod.parameterList.parameters.forEachIndexed { index, javaParameter ->
                builder.addParameter(SymbolLightParameterForMappedJavaCollectionStubMethod(javaParameter, index, this))
            }
        }
    }

    private val _typeParameterList: PsiTypeParameterList? by lazyPub {
        val javaTypeParameters = javaMethod.typeParameters
        if (javaTypeParameters.isEmpty()) null
        else SymbolLightTypeParameterListForMappedJavaCollectionStubMethod(this, javaTypeParameters)
    }

    override fun getTypeParameters(): Array<PsiTypeParameter> = _typeParameterList?.typeParameters ?: PsiTypeParameter.EMPTY_ARRAY
    override fun getTypeParameterList(): PsiTypeParameterList? = _typeParameterList
    override fun hasTypeParameters(): Boolean = javaMethod.hasTypeParameters()
    override fun getParameterList(): PsiParameterList = _parameterList
    override fun getName(): String = name
    override fun getNameIdentifier(): LightIdentifier = LightIdentifier(manager, name)
    override fun getReturnType(): PsiType? = providedSignature?.returnType ?: javaMethod.returnType?.let { substituteType(it) }
    override fun isOverride(): Boolean = true
    override fun isVarArgs(): Boolean = javaMethod.isVarArgs
    override fun isConstructor(): Boolean = false
    override fun isDeprecated(): Boolean = javaMethod.isDeprecated

    override fun getModifierList(): PsiModifierList = cachedValue {
        SymbolLightMemberModifierList(
            containingDeclaration = this,
            modifiersBox = GranularModifiersBox(computer = ::computeModifiers),
            annotationsBox = GranularAnnotationsBox(
                annotationsProvider = EmptyAnnotationsProvider,
                additionalAnnotationsProvider = MethodAdditionalAnnotationsProvider,
            ),
        )
    }

    private fun computeModifiers(modifier: String): Map<String, Boolean>? = when (modifier) {
        in GranularModifiersBox.MODALITY_MODIFIERS -> GranularModifiersBox.MODALITY_MODIFIERS_MAP.with(
            when {
                !hasImplementation -> PsiModifier.ABSTRACT
                isFinal -> PsiModifier.FINAL
                else -> null
            },
        )
        PsiModifier.DEFAULT -> mapOf(modifier to false)
        else -> mapOf(modifier to javaMethod.hasModifierProperty(modifier))
    }

    override fun equals(other: Any?): Boolean = this === other ||
            other is SymbolLightMethodForMappedJavaCollectionStubMethod &&
            name == other.name && isFinal == other.isFinal && hasImplementation == other.hasImplementation &&
            javaMethod == other.javaMethod && containingClass == other.containingClass

    override fun hashCode(): Int = listOf(name, isFinal, hasImplementation, javaMethod, containingClass).hashCode()
}

internal class SymbolLightParameterForMappedJavaCollectionStubMethod(
    private val javaParameter: PsiParameter,
    private val index: Int,
    private val containingMethod: SymbolLightMethodForMappedJavaCollectionStubMethod,
) : PsiParameter by javaParameter {
    private val _type: PsiType by lazyPub { containingMethod.computeParameterType(javaParameter, index) }
    override fun getType(): PsiType = _type
    override fun getDeclarationScope(): PsiElement = containingMethod
    override fun getParent(): PsiElement = containingMethod.parameterList
}

internal class SymbolLightTypeParameterListForMappedJavaCollectionStubMethod(
    owner: SymbolLightMethodForMappedJavaCollectionStubMethod,
    private val javaTypeParameters: Array<PsiTypeParameter>,
) : SymbolLightTypeParameterListBase<SymbolLightMethodForMappedJavaCollectionStubMethod>(owner) {
    override fun computeTypeParameters(): List<PsiTypeParameter> =
        javaTypeParameters.mapIndexed { index, javaTypeParameter ->
            object : PsiTypeParameter by javaTypeParameter {
                override fun getIndex(): Int = index
                override fun getOwner(): PsiTypeParameterListOwner = this@SymbolLightTypeParameterListForMappedJavaCollectionStubMethod.owner
                override fun getParent(): PsiElement = this@SymbolLightTypeParameterListForMappedJavaCollectionStubMethod
            }
        }

    override fun equals(other: Any?): Boolean = this === other ||
            other is SymbolLightTypeParameterListForMappedJavaCollectionStubMethod && owner == other.owner
    override fun hashCode(): Int = owner.hashCode()
}

private fun PsiType.isTypeParameter(): Boolean = this is PsiClassType && this.resolve() is PsiTypeParameter

private fun PsiType.isJavaLangObject(): Boolean = this is PsiClassType && this.canonicalText == CommonClassNames.JAVA_LANG_OBJECT
