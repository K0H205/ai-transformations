package com.example.refundagent.goodpattern

import com.example.refundagent.common.estimatedPromptTokens

/**
 * good-pattern のエージェント定義を表示するデモ用エントリポイント。
 * 実際に LLM を呼び出すには、eval モジュールまたは
 * BedrockAgentCoreModelClient（common モジュール、要 Bedrock 認証情報）を使用する。
 */
fun main() {
    println("=== good-pattern: システムプロンプト ===")
    println(GoodPatternAgent.systemPrompt)
    println()
    GoodPatternAgent.definition.tools.forEach { tool ->
        println("--- tool: ${tool.name} ---")
        println(tool.description)
        println("parameters: ${tool.parameters.map { it.name }}")
        println()
    }
    println("概算トークン数（システムプロンプト+ツール定義）: ${GoodPatternAgent.definition.estimatedPromptTokens()}")
}
