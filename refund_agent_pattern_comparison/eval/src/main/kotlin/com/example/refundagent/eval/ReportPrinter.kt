package com.example.refundagent.eval

import com.example.refundagent.common.AgentDefinition
import com.example.refundagent.common.estimatedPromptTokens
import java.util.Locale

object ReportPrinter {

    fun render(
        antiPattern: Pair<AgentDefinition, EvalReport>,
        goodPattern: Pair<AgentDefinition, EvalReport>,
    ): String {
        val sb = StringBuilder()
        val (antiDef, antiReport) = antiPattern
        val (goodDef, goodReport) = goodPattern

        sb.appendLine("# 評価結果: anti-pattern vs good-pattern")
        sb.appendLine()
        sb.appendLine(
            "> ⚠️ このレポートは `ReferenceModelClient`（実LLMを呼ばない決定的な参照実装）による" +
                "デモ実行結果です。本番の Bedrock/Claude での評価には " +
                "`BedrockAgentCoreModelClient` に差し替えてください。詳細は README を参照。",
        )
        sb.appendLine()

        sb.appendLine("## 精度サマリー")
        sb.appendLine()
        val categories = (antiReport.accuracyByCategory().keys + goodReport.accuracyByCategory().keys).toSortedSet()
        sb.appendLine("| パターン | 全体正答率 | " + categories.joinToString(" | ") + " |")
        sb.appendLine("|---|---|" + categories.joinToString("|") { "---" } + "|")
        sb.appendLine(formatAccuracyRow("anti-pattern", antiReport, categories))
        sb.appendLine(formatAccuracyRow("good-pattern", goodReport, categories))
        sb.appendLine()

        sb.appendLine("## 混同行列")
        sb.appendLine()
        sb.appendLine("### anti-pattern")
        sb.appendLine()
        sb.append(renderConfusionMatrix(antiReport))
        sb.appendLine()
        sb.appendLine("### good-pattern")
        sb.appendLine()
        sb.append(renderConfusionMatrix(goodReport))
        sb.appendLine()

        sb.appendLine("## レイテンシ・トークン使用量")
        sb.appendLine()
        sb.appendLine("| パターン | 平均レイテンシ(ms, デモ実行) | 平均入力トークン(概算) | 平均出力トークン(概算) | プロンプト全体の概算トークン数 |")
        sb.appendLine("|---|---|---|---|---|")
        sb.appendLine(formatUsageRow("anti-pattern", antiReport, antiDef))
        sb.appendLine(formatUsageRow("good-pattern", goodReport, goodDef))
        sb.appendLine()

        sb.appendLine("## 誤答の詳細（anti-pattern）")
        sb.appendLine()
        sb.append(renderMistakes(antiReport))
        sb.appendLine()
        sb.appendLine("## 誤答の詳細（good-pattern）")
        sb.appendLine()
        sb.append(renderMistakes(goodReport))

        return sb.toString()
    }

    private fun formatAccuracyRow(name: String, report: EvalReport, categories: Set<String>): String {
        val overall = "%.1f%% (%d/%d)".format(
            Locale.ROOT,
            report.overallAccuracy * 100,
            report.results.count { it.correct },
            report.results.size,
        )
        val perCategory = report.accuracyByCategory()
        val cells = categories.joinToString(" | ") { cat ->
            val acc = perCategory[cat]
            if (acc == null) "-" else "%.0f%%".format(Locale.ROOT, acc * 100)
        }
        return "| $name | $overall | $cells |"
    }

    private fun formatUsageRow(name: String, report: EvalReport, definition: AgentDefinition): String {
        return "| $name | %.1f | %.0f | %.0f | %d |".format(
            Locale.ROOT,
            report.avgLatencyMs,
            report.avgInputTokens,
            report.avgOutputTokens,
            definition.estimatedPromptTokens(),
        )
    }

    private fun renderConfusionMatrix(report: EvalReport): String {
        val matrix = report.confusionMatrix()
        val allTools = (matrix.keys + matrix.values.flatMap { it.keys }).toSortedSet()
        val sb = StringBuilder()
        sb.appendLine("| 期待\\実際 | " + allTools.joinToString(" | ") + " |")
        sb.appendLine("|---|" + allTools.joinToString("|") { "---" } + "|")
        for (expected in allTools) {
            val row = allTools.joinToString(" | ") { predicted -> (matrix[expected]?.get(predicted) ?: 0).toString() }
            sb.appendLine("| $expected | $row |")
        }
        return sb.toString()
    }

    private fun renderMistakes(report: EvalReport): String {
        val mistakes = report.results.filterNot { it.correct }
        if (mistakes.isEmpty()) return "（誤答なし）\n"
        val sb = StringBuilder()
        sb.appendLine("| id | category | input | expected | actual |")
        sb.appendLine("|---|---|---|---|---|")
        for (m in mistakes) {
            sb.appendLine(
                "| ${m.testCase.id} | ${m.testCase.category} | ${m.testCase.input} | " +
                    "${m.testCase.expectedTool ?: "NONE"} | ${m.predictedTool ?: "NONE"} |",
            )
        }
        return sb.toString()
    }
}
