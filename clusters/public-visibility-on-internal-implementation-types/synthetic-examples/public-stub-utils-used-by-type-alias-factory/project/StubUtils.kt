package org.jetbrains.kotlin.psi.stubs

import com.intellij.psi.stubs.StubElement
import com.intellij.psi.stubs.StubInputStream
import com.intellij.psi.stubs.StubOutputStream
import com.intellij.util.io.StringRef
import org.jetbrains.kotlin.KtNodeTypes
import org.jetbrains.kotlin.name.ClassId
import org.jetbrains.kotlin.name.Name
import org.jetbrains.kotlin.psi.KtClassLikeDeclaration
import org.jetbrains.kotlin.psi.KtEnumEntry
import org.jetbrains.kotlin.psi.KtImplementationDetail
import org.jetbrains.kotlin.psi.KtObjectDeclaration
import org.jetbrains.kotlin.psi.KtTypeAlias
import org.jetbrains.kotlin.psi.psiUtil.safeFqNameForLazyResolve
import org.jetbrains.kotlin.psi.stubs.factories.KtStubSerializingElementFactory
import org.jetbrains.kotlin.psi.stubs.impl.KotlinTypeAliasStubImpl

object StubUtils {
    @JvmStatic
    fun deserializeClassId(dataStream: StubInputStream): ClassId? {
        val classId = dataStream.readName() ?: return null
        return ClassId.fromString(classId.string)
    }

    @JvmStatic
    fun serializeClassId(dataStream: StubOutputStream, classId: ClassId?) {
        dataStream.writeName(classId?.asString())
    }

    @JvmStatic
    fun createClassId(parentStub: StubElement<*>, currentDeclaration: KtClassLikeDeclaration): ClassId? {
        if (currentDeclaration is KtObjectDeclaration && currentDeclaration.isObjectLiteral()) {
            return null
        }

        return when (parentStub) {
            is KotlinFileStub -> parentStub.createTopLevelClassId(currentDeclaration)
            is KotlinPlaceHolderStub<*> if parentStub.elementType == KtNodeTypes.CLASS_BODY -> {
                val containingClassStub = parentStub.parentStub as? KotlinClassifierStub
                if (containingClassStub != null && currentDeclaration !is KtEnumEntry) {
                    containingClassStub.classId?.createNestedClassId(currentDeclaration.nameAsSafeName)
                } else {
                    null
                }
            }
            else -> null
        }
    }

    private fun KotlinFileStub.createTopLevelClassId(name: Name): ClassId = ClassId(getPackageFqName(), name)

    private fun KotlinFileStub.createTopLevelClassId(currentDeclaration: KtClassLikeDeclaration): ClassId {
        return createTopLevelClassId(currentDeclaration.nameAsSafeName)
    }
}

@OptIn(KtImplementationDetail::class)
internal object KtTypeAliasStubSerializingElementFactory :
    KtStubSerializingElementFactory<KotlinTypeAliasStubImpl, KtTypeAlias>(
        type = KtNodeTypes.TYPEALIAS,
    ) {
    override fun createPsi(stub: KotlinTypeAliasStubImpl): KtTypeAlias = KtTypeAlias(stub)

    override fun createStub(psi: KtTypeAlias, parentStub: StubElement<*>?): KotlinTypeAliasStubImpl {
        val name = StringRef.fromString(psi.name)
        val fqName = StringRef.fromString(psi.safeFqNameForLazyResolve()?.asString())
        val classId = parentStub?.let { StubUtils.createClassId(it, psi) }
        val isTopLevel = psi.isTopLevel()
        return KotlinTypeAliasStubImpl(
            parent = parentStub,
            name = name,
            qualifiedName = fqName,
            classId = classId,
            isTopLevel = isTopLevel,
        )
    }

    override fun serialize(stub: KotlinTypeAliasStubImpl, dataStream: StubOutputStream) {
        dataStream.writeName(stub.name)
        dataStream.writeName(stub.fqName?.asString())
        StubUtils.serializeClassId(dataStream, stub.classId)
        dataStream.writeBoolean(stub.isTopLevel)
    }

    override fun deserialize(dataStream: StubInputStream, parentStub: StubElement<*>?): KotlinTypeAliasStubImpl {
        val name = dataStream.readName()
        val fqName = dataStream.readName()
        val classId = StubUtils.deserializeClassId(dataStream)
        val isTopLevel = dataStream.readBoolean()
        return KotlinTypeAliasStubImpl(
            parent = parentStub,
            name = name,
            qualifiedName = fqName,
            classId = classId,
            isTopLevel = isTopLevel,
        )
    }
}
