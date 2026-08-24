package com.example.refundagent.antipattern

import com.example.refundagent.common.estimatedPromptTokens

/**
 * anti-pattern のエージェント定義を表示するデモ用エントリポイント。
 * 実際に LLM を呼び出すには、eval モジュールまたは
 * BedrockAgentCoreModelClient（common モジュール、要 Bedrock 認証情報）を使用する。
 */
fun main() {
    println("=== anti-pattern: システムプロンプト ===")
    println(AntiPatternAgent.systemPrompt)
    println()
    AntiPatternAgent.definition.tools.forEach { tool ->
        println("--- tool: ${tool.name} ---")
        println(tool.description)
        println("parameters: ${tool.parameters.map { it.name }}")
        println()
    }
    println("概算トークン数（システムプロンプト+ツール定義）: ${AntiPatternAgent.definition.estimatedPromptTokens()}")
}
