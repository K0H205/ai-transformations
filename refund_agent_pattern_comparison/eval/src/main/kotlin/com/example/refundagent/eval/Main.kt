package com.example.refundagent.eval

import com.example.refundagent.antipattern.AntiPatternAgent
import com.example.refundagent.goodpattern.GoodPatternAgent
import java.io.File

fun main() {
    val testCases = TestCaseLoader.loadFromClasspath("testcases/refund_eval_cases.yaml")
    println("読み込んだテストケース数: ${testCases.size}")
    println()
    println(
        "⚠️ ReferenceModelClient（実LLMを呼ばないデモ用スタブ）で実行しています。" +
            "本番評価には BedrockAgentCoreModelClient に差し替えてください。",
    )
    println()

    val modelClient = ReferenceModelClient()
    val evaluator = Evaluator(modelClient)

    val antiReport = evaluator.evaluate("anti-pattern", AntiPatternAgent.definition, testCases)
    val goodReport = evaluator.evaluate("good-pattern", GoodPatternAgent.definition, testCases)

    val markdown = ReportPrinter.render(
        AntiPatternAgent.definition to antiReport,
        GoodPatternAgent.definition to goodReport,
    )

    println(markdown)

    val outFile = File("report/comparison_report.md")
    outFile.parentFile?.mkdirs()
    outFile.writeText(markdown)
    println("レポートを書き出しました: ${outFile.absolutePath}")
}
