package org.jetbrains.kotlin.documentation.analyzer

import org.jetbrains.kotlin.generators.dsl.junit5.generateTestGroupSuiteWithJUnit5

fun main(args: Array<String>) {
    generateTestGroupSuiteWithJUnit5(args) {
        testGroup(
            testsRoot = "libraries/tools/kotlin-documentation-model/analyzer/src/tests-gen",
            testDataRoot = "libraries/tools/kotlin-documentation-model/analyzer/src/test/resources/testData/analyzer",
        ) {
            testClass<AbstractUniqueDeclarationIdGoldenTest> {
                model("declarationIds")
            }
            testClass<AbstractUniqueDeclarationIdGoldenTest>(suiteTestClassName = "DeclarationIdErrorsGoldenTestGenerated") {
                model("declarationIdErrors")
            }
        }
    }
}
