package com.example.refundagent.common

/**
 * Strands Agents SDK ( https://github.com/strands-agents/sdk-python ) の
 * `@tool` / `Agent` の考え方を Kotlin に移植した最小ランタイム。
 * 公式の Kotlin 版 Strands SDK は存在しないため、AWS Bedrock AgentCore Runtime
 * 上で Converse API (Function Calling) を叩く構成を Kotlin で再現している。
 */

/** Function Calling のパラメータ定義（JSON Schema の簡易表現） */
data class ToolParameter(
    val name: String,
    val type: String,
    val description: String,
    val required: Boolean = true,
)

/**
 * ツール定義。[description] はモデルがツール選択の判断に使う最重要情報であり、
 * good-pattern ではここに表現ゆれの例・他ツールとの境界条件を書き込む。
 */
data class ToolSpec(
    val name: String,
    val description: String,
    val parameters: List<ToolParameter> = emptyList(),
)

/** エージェント定義 = システムプロンプト + ツール一覧。パターン間で構成要素の置き場所が変わる。 */
data class AgentDefinition(
    val systemPrompt: String,
    val tools: List<ToolSpec>,
)

/** モデルが「どのツールを、どんな引数で呼ぶと判断したか」という意図のみを表す（ツールは実行しない）。 */
data class ToolCallIntent(
    val toolName: String?,
    val arguments: Map<String, String> = emptyMap(),
    val assistantText: String? = null,
)

data class ModelUsage(val inputTokens: Int, val outputTokens: Int) {
    val totalTokens: Int get() = inputTokens + outputTokens
}

data class ModelDecision(
    val intent: ToolCallIntent,
    val usage: ModelUsage,
    val latencyMs: Long,
)

/** モデル呼び出しの抽象。Bedrock 実装と eval 用の参照実装を差し替えられるようにする。 */
interface ModelClient {
    fun decideToolCall(agent: AgentDefinition, userMessage: String): ModelDecision
}

/**
 * ツールの実行体（本番実行用）。eval では使わず、実際に問い合わせに応答する CLI 等で使用する。
 */
class Agent(
    private val definition: AgentDefinition,
    private val toolExecutors: Map<String, (Map<String, String>) -> String>,
    private val modelClient: ModelClient,
) {
    fun handle(userMessage: String): String {
        val decision = modelClient.decideToolCall(definition, userMessage)
        val toolName = decision.intent.toolName
            ?: return decision.intent.assistantText ?: "(ツール呼び出しなしの応答がありませんでした)"

        val executor = toolExecutors[toolName]
            ?: return "エラー: 未知のツール '$toolName' が指定されました"

        return executor(decision.intent.arguments)
    }
}

/** システムプロンプト+ツール定義の概算トークン数。日本語テキストを想定し 1トークン≒2.5文字で概算する。 */
fun estimateTokenCount(text: String): Int = (text.length / 2.5).toInt().coerceAtLeast(1)

fun AgentDefinition.estimatedPromptTokens(): Int {
    val toolText = tools.joinToString("\n") { tool ->
        tool.name + tool.description + tool.parameters.joinToString { it.name + it.description }
    }
    return estimateTokenCount(systemPrompt) + estimateTokenCount(toolText)
}
