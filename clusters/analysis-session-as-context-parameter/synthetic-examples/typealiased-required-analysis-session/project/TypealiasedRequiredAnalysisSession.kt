package org.jetbrains.kotlin.analysis.api.review.example

import org.jetbrains.kotlin.analysis.api.KaSession

private typealias ActiveAnalysisSession = KaSession

private fun describeUseSite(session: ActiveAnalysisSession): String = session.useSiteModule.moduleDescription
