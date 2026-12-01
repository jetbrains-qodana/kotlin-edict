package org.jetbrains.kotlin.documentation.analyzer

import org.jetbrains.kotlin.analysis.test.framework.base.AbstractAnalysisApiBasedTest
import org.jetbrains.kotlin.generators.dsl.junit5.generateTestGroupSuiteWithJUnit5

abstract class AbstractSharedPsiGoldenTest : AbstractAnalysisApiBasedTest()
abstract class AbstractPsiFixtureGoldenTest : AbstractSharedPsiGoldenTest()

fun main(args: Array<String>) {
    generateTestGroupSuiteWithJUnit5(args) {
        testGroup(testsRoot = "build/tests-gen", testDataRoot = "src/testData") {
            testClass<AbstractPsiFixtureGoldenTest> { model("valid") }
            testClass<AbstractPsiFixtureGoldenTest>(suiteTestClassName = "PsiErrorFixturesGenerated") { model("errors") }
        }
    }
}
