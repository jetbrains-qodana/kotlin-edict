package org.jetbrains.kotlin.analysis.api.review.example

import org.jetbrains.kotlin.analysis.api.KaSession

private fun KaSession?.useSiteDescriptionOrNull(): String? = this?.useSiteModule?.moduleDescription
