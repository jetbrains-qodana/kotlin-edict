package org.jetbrains.kotlin.psi.psiUtil

import org.jetbrains.kotlin.lexer.KtTokens
import org.jetbrains.kotlin.psi.KtClassBody
import org.jetbrains.kotlin.psi.KtCompanionBlock
import org.jetbrains.kotlin.psi.KtDeclaration
import org.jetbrains.kotlin.psi.KtDeclarationWithReturnType
import org.jetbrains.kotlin.psi.KtEnumEntry
import org.jetbrains.kotlin.psi.KtExperimentalApi

/**
 * Whether this declaration is a direct member of a
 * [companion block](https://github.com/Kotlin/KEEP/blob/main/proposals/KEEP-0449-companions-block-extension.md#companion-blocks).
 *
 * It is `false` for declarations nested deeper, such as local declarations and the members of a class declared in the block, and for
 * the members of a companion object. The check is syntactic: it is `true` even for a declaration that is not allowed in a companion
 * block, such as a class.
 *
 * ### Example:
 *
 * ```kotlin
 * class Foo {
 *     companion {
 *         fun blockMember() { // true
 *             val local = 1 // false
 *         }
 *     }
 *
 *     companion object {
 *         fun objectMember() {} // false
 *     }
 *
 *     fun instanceMember() {} // false
 * }
 * ```
 *
 * @see isCompanion
 */
@KtExperimentalApi
val KtDeclaration.isFromCompanionBlock: Boolean
    get() = (parent as? KtClassBody)?.parent is KtCompanionBlock

@KtExperimentalApi
val KtDeclarationWithReturnType.isCompanion: Boolean
    get() = this is KtEnumEntry || hasModifier(KtTokens.COMPANION_KEYWORD) || isFromCompanionBlock
