package com.example.refundagent.eval

import com.example.refundagent.antipattern.AntiPatternAgent
import com.example.refundagent.goodpattern.GoodPatternAgent
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class EvaluatorTest {

    private val testCases = TestCaseLoader.loadFromClasspath("testcases/refund_eval_cases.yaml")

    @Test
    fun `テストケースは最低10件あり4カテゴリを含む`() {
        assertTrue(testCases.size >= 10)
        val categories = testCases.map { it.category }.toSet()
        assertTrue(categories.containsAll(listOf("id_pattern", "paraphrase", "boundary", "no_tool_needed")))
    }

    @Test
    fun `good-pattern はツール選択精度で anti-pattern を上回る`() {
        val evaluator = Evaluator(ReferenceModelClient())
        val antiReport = evaluator.evaluate("anti-pattern", AntiPatternAgent.definition, testCases)
        val goodReport = evaluator.evaluate("good-pattern", GoodPatternAgent.definition, testCases)

        assertTrue(
            goodReport.overallAccuracy > antiReport.overallAccuracy,
            "good-pattern (${goodReport.overallAccuracy}) が anti-pattern (${antiReport.overallAccuracy}) を上回るはず",
        )
    }

    @Test
    fun `good-pattern は誤答なしで全件正解する`() {
        val evaluator = Evaluator(ReferenceModelClient())
        val goodReport = evaluator.evaluate("good-pattern", GoodPatternAgent.definition, testCases)
        assertTrue(goodReport.results.all { it.correct })
    }
}
