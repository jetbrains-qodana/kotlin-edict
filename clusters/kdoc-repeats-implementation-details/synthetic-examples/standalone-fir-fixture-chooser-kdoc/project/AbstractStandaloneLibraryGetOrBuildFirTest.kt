package org.jetbrains.kotlin.analysis.api.standalone.fir.test.cases.lowLevelFir

import org.jetbrains.kotlin.analysis.api.standalone.fir.test.configurators.StandaloneModeLibraryBinaryDecompiledTestConfigurator
import org.jetbrains.kotlin.analysis.low.level.api.fir.test.configurators.AnalysisApiFirLibraryBinaryDecompiledTestConfigurator
import org.jetbrains.kotlin.analysis.test.framework.base.AbstractAnalysisApiBasedTest
import org.jetbrains.kotlin.analysis.test.framework.test.configurators.AnalysisApiTestConfigurator

/**
 * In Standalone mode, FIR declarations of binary libraries are deserialized from class files and have no PSI, so the FIR declaration
 * for a decompiled declaration is found by comparing their components with
 * [LLStandaloneFirElementByPsiElementChooser][org.jetbrains.kotlin.analysis.api.standalone.fir.services.LLStandaloneFirElementByPsiElementChooser].
 */
abstract class AbstractStandaloneLibraryGetOrBuildFirTest : AbstractLibraryGetOrBuildFirTest() {
    override val configurator: AnalysisApiTestConfigurator =
        StandaloneModeLibraryBinaryDecompiledTestConfigurator(AnalysisApiTestConfigurator.defaultTargetPlatformValue)
}

abstract class AbstractLibraryGetOrBuildFirTest : AbstractAnalysisApiBasedTest() {
    override val configurator: AnalysisApiTestConfigurator = AnalysisApiFirLibraryBinaryDecompiledTestConfigurator()
}
