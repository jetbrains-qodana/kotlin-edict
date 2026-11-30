package org.jetbrains.kotlin.analysis.api.fir.components

import com.intellij.psi.util.PsiTreeUtil
import org.jetbrains.kotlin.analysis.api.fir.KaFirSession
import org.jetbrains.kotlin.analysis.api.internals.KaInternalsKDocProvider
import org.jetbrains.kotlin.analysis.api.lifetime.KaLifetimeOwner
import org.jetbrains.kotlin.analysis.api.lifetime.KaLifetimeToken
import org.jetbrains.kotlin.analysis.api.lifetime.assertIsValidAndAccessible
import org.jetbrains.kotlin.analysis.api.symbols.KaDeclarationSymbol
import org.jetbrains.kotlin.kdoc.parser.KDocKnownTag
import org.jetbrains.kotlin.kdoc.psi.api.KDoc
import org.jetbrains.kotlin.kdoc.psi.api.KDocCommentDescriptor
import org.jetbrains.kotlin.kdoc.psi.impl.KDocCommentDescriptorImpl
import org.jetbrains.kotlin.kdoc.psi.impl.KDocSection
import org.jetbrains.kotlin.kdoc.psi.impl.KDocTag
import org.jetbrains.kotlin.psi.*
import org.jetbrains.kotlin.psi.psiUtil.findDescendantOfType
import org.jetbrains.kotlin.psi.psiUtil.getChildOfType
import org.jetbrains.kotlin.psi.psiUtil.getChildrenOfType
import org.jetbrains.kotlin.psi.psiUtil.isPropertyParameter
import org.jetbrains.kotlin.util.capitalizeDecapitalize.toLowerCaseAsciiOnly

@OptIn(KtNonPublicApi::class, KtImplementationDetail::class)
internal class KaFirKDocProvider(
    override val analysisSessionProvider: () -> KaFirSession,
) : KaFirSessionComponent(), KaInternalsKDocProvider {
    override fun findKDoc(declaration: KtDeclaration): KDocCommentDescriptor? = entryPointImplementation {
        declaration.lookupOwnedKDoc() ?: declaration.lookupKDocInParent()
    }

    override fun findKDoc(symbol: KaDeclarationSymbol): KDocCommentDescriptor? = entryPointImplementation {
        val ktElement = symbol.psi?.navigationElement as? KtDeclaration
        ktElement?.let { findKDoc(it) }
    }

    private fun KtElement.lookupOwnedKDoc(): KDocCommentDescriptor? {
        val psiDeclaration = when (this) {
            is KtPrimaryConstructor -> getContainingClassOrObject()
            else -> this
        }
        if (psiDeclaration is KtDeclaration) {
            val kdoc = psiDeclaration.docComment
            if (kdoc != null) {
                if (this is KtConstructor<*>) {
                    val constructorSection = kdoc.findSectionByTag(KDocKnownTag.CONSTRUCTOR)
                    if (constructorSection != null) {
                        val paramSections = kdoc.findSectionsContainingTag(KDocKnownTag.PARAM)
                        return KDocCommentDescriptorImpl(constructorSection, paramSections)
                    }
                }
                return KDocCommentDescriptorImpl(kdoc.getDefaultSection(), kdoc.getAllSections())
            }
        }
        return null
    }

    private fun KDoc.findSectionsContainingTag(tag: KDocKnownTag): List<KDocSection> {
        return getChildrenOfType<KDocSection>()
            .filter { it.findTagByName(tag.name.toLowerCaseAsciiOnly()) != null }
    }

    private fun KtDeclaration.lookupKDocInParent(): KDocCommentDescriptor? {
        val subjectName = name
        val containingDeclaration = PsiTreeUtil.findFirstParent(this, true) {
            (it is KtDeclarationWithBody && it !is KtPrimaryConstructor) || it is KtClassOrObject
        }
        val containerKDoc = containingDeclaration?.getChildOfType<KDoc>()
        if (containerKDoc == null || subjectName == null) return null
        val propertySection = containerKDoc.findSectionByTag(KDocKnownTag.PROPERTY, subjectName)
        val paramTag = containerKDoc.findDescendantOfType<KDocTag> {
            it.knownTag == KDocKnownTag.PARAM && it.getSubjectName() == subjectName
        }
        val primaryContent = when (this) {
            is KtParameter if this.isPropertyParameter() -> propertySection ?: paramTag
            is KtParameter, is KtTypeParameter -> paramTag
            is KtProperty if containingDeclaration is KtClassOrObject -> propertySection
            else -> null
        }
        return primaryContent?.let { KDocCommentDescriptorImpl(it, additionalSections = emptyList()) }
    }
}

internal abstract class KaFirSessionComponent : KaFirSessionBoundOwner {
    abstract val analysisSessionProvider: () -> KaFirSession

    final override val analysisSession: KaFirSession
        get() = analysisSessionProvider()
}

internal interface KaFirSessionBoundOwner : KaLifetimeOwner {
    val analysisSession: KaFirSession

    override val token: KaLifetimeToken
        get() = analysisSession.token
}

internal inline fun <Result> KaFirSessionBoundOwner.entryPointImplementation(action: context(KaFirSession) () -> Result): Result {
    assertIsValidAndAccessible()
    return action(analysisSession)
}
