package org.jetbrains.kotlin.gradle.testbase

import java.io.Serializable

/**
 * One model request the project serves, as the Tooling API client sees it:
 * the model id and its serialized parameters, or null when the request has none.
 * A Tooling API model value, so an interface; [KotlinImportModelRequestImpl] carries the values.
 */
interface KotlinImportModelRequest : Serializable {
    val modelId: String?
    val parameters: ByteArray?
}

class KotlinImportModelRequestImpl(
    override val modelId: String?,
    override val parameters: ByteArray?,
) : KotlinImportModelRequest

interface KotlinImportModelRequests : Serializable {
    val requests: List<KotlinImportModelRequest>
}

class KotlinImportModelRequestsImpl(override val requests: List<KotlinImportModelRequest>) : KotlinImportModelRequests
