package com.example.refundagent.eval

import com.example.refundagent.common.AgentDefinition
import com.example.refundagent.common.ModelClient

data class CaseResult(
    val testCase: TestCase,
    val predictedTool: String?,
    val predictedParams: Map<String, String>,
    val correct: Boolean,
    val latencyMs: Long,
    val inputTokens: Int,
    val outputTokens: Int,
)

data class EvalReport(
    val patternName: String,
    val results: List<CaseResult>,
) {
    val overallAccuracy: Double get() = results.count { it.correct }.toDouble() / results.size

    fun accuracyByCategory(): Map<String, Double> =
        results.groupBy { it.testCase.category }
            .toSortedMap()
            .mapValues { (_, rs) -> rs.count { it.correct }.toDouble() / rs.size }

    /** confusion[expected][predicted] = 件数。"NONE" はツール不要／未選択を表す。 */
    fun confusionMatrix(): Map<String, Map<String, Int>> {
        val matrix = mutableMapOf<String, MutableMap<String, Int>>()
        for (r in results) {
            val expected = r.testCase.expectedTool ?: "NONE"
            val predicted = r.predictedTool ?: "NONE"
            matrix.getOrPut(expected) { mutableMapOf() }.merge(predicted, 1, Int::plus)
        }
        return matrix
    }

    val avgLatencyMs: Double get() = results.map { it.latencyMs }.average()
    val avgInputTokens: Double get() = results.map { it.inputTokens }.average()
    val avgOutputTokens: Double get() = results.map { it.outputTokens }.average()
}

/** ツールは実行せず、モデルの「呼び出し意図」だけを取得して期待値と突き合わせる。 */
class Evaluator(private val modelClient: ModelClient) {

    fun evaluate(patternName: String, agent: AgentDefinition, testCases: List<TestCase>): EvalReport {
        val results = testCases.map { tc ->
            val decision = modelClient.decideToolCall(agent, tc.input)
            val toolMatches = decision.intent.toolName == tc.expectedTool
            val paramsMatch = tc.expectedParams.isEmpty() ||
                (decision.intent.toolName != null && tc.expectedParams.all { (k, v) -> decision.intent.arguments[k] == v })
            CaseResult(
                testCase = tc,
                predictedTool = decision.intent.toolName,
                predictedParams = decision.intent.arguments,
                correct = toolMatches && paramsMatch,
                latencyMs = decision.latencyMs,
                inputTokens = decision.usage.inputTokens,
                outputTokens = decision.usage.outputTokens,
            )
        }
        return EvalReport(patternName, results)
    }
}
