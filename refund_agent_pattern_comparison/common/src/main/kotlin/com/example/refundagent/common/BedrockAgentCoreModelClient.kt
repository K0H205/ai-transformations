package com.example.refundagent.common

import aws.sdk.kotlin.services.bedrockruntime.BedrockRuntimeClient
import aws.sdk.kotlin.services.bedrockruntime.converse
import aws.sdk.kotlin.services.bedrockruntime.model.ContentBlock
import aws.sdk.kotlin.services.bedrockruntime.model.ConversationRole
import aws.sdk.kotlin.services.bedrockruntime.model.ConverseOutput
import aws.sdk.kotlin.services.bedrockruntime.model.Message
import aws.sdk.kotlin.services.bedrockruntime.model.SystemContentBlock
import aws.sdk.kotlin.services.bedrockruntime.model.Tool
import aws.sdk.kotlin.services.bedrockruntime.model.ToolConfiguration
import aws.sdk.kotlin.services.bedrockruntime.model.ToolInputSchema
import aws.sdk.kotlin.services.bedrockruntime.model.ToolSpecification
import aws.smithy.kotlin.runtime.content.Document
import aws.smithy.kotlin.runtime.content.buildDocument
import kotlinx.coroutines.runBlocking

/**
 * AWS Bedrock AgentCore Runtime 上で稼働する想定の本番実装。
 * Bedrock Converse API (Function Calling) にシステムプロンプトとツール定義をそのまま渡し、
 * モデルのツール選択結果のみを取得する（判定ロジックはこのクラスには一切含まない）。
 *
 * 実行には対象モデル（Anthropic Claude 等）への Bedrock アクセスが有効な AWS 認証情報が必要
 * （`bedrock:InvokeModel` 権限）。このサンドボックス環境には有効な Bedrock 認証情報がないため、
 * eval のデフォルト実行では使用せず [ReferenceModelClient]（eval モジュール）で代替している。
 * 本番相当の評価を行う場合は eval 実行時にこのクラスへ差し替えること。
 */
class BedrockAgentCoreModelClient(
    private val modelId: String = "anthropic.claude-3-5-sonnet-20241022-v2:0",
    private val region: String = "us-east-1",
) : ModelClient {

    override fun decideToolCall(agent: AgentDefinition, userMessage: String): ModelDecision = runBlocking {
        BedrockRuntimeClient { region = this@BedrockAgentCoreModelClient.region }.use { client ->
            val start = System.currentTimeMillis()
            val response = client.converse {
                modelId = this@BedrockAgentCoreModelClient.modelId
                system = listOf(SystemContentBlock.Text(agent.systemPrompt))
                messages = listOf(
                    Message {
                        role = ConversationRole.User
                        content = listOf(ContentBlock.Text(userMessage))
                    },
                )
                toolConfig = ToolConfiguration {
                    tools = agent.tools.map { tool -> Tool.ToolSpec(tool.toBedrockSpec()) }
                }
            }
            val latencyMs = System.currentTimeMillis() - start

            val message = (response.output as? ConverseOutput.Message)?.value
            val content = message?.content.orEmpty()
            val toolUse = content.firstNotNullOfOrNull { block -> (block as? ContentBlock.ToolUse)?.value }
            val text = content.firstNotNullOfOrNull { block -> (block as? ContentBlock.Text)?.value }

            val intent = if (toolUse != null) {
                ToolCallIntent(toolName = toolUse.name, arguments = documentToStringMap(toolUse.input))
            } else {
                ToolCallIntent(toolName = null, assistantText = text)
            }

            ModelDecision(
                intent = intent,
                usage = ModelUsage(
                    inputTokens = response.usage?.inputTokens ?: 0,
                    outputTokens = response.usage?.outputTokens ?: 0,
                ),
                latencyMs = latencyMs,
            )
        }
    }
}

private fun ToolSpec.toBedrockSpec(): ToolSpecification {
    val spec = this
    return ToolSpecification {
        name = spec.name
        description = spec.description
        inputSchema = ToolInputSchema.Json(spec.toJsonSchemaDocument())
    }
}

/** JSON Schema (object/properties/required) を Bedrock の Document 型で直接組み立てる。 */
private fun ToolSpec.toJsonSchemaDocument(): Document = buildDocument {
    "type" to "object"
    "properties" to buildDocument {
        parameters.forEach { p ->
            p.name to buildDocument {
                "type" to p.type
                "description" to p.description
            }
        }
    }
    "required" to Document(parameters.filter { it.required }.map { Document(it.name) })
}

/** Document は Bedrock 側の動的 JSON 型。ツール引数はすべて文字列として扱う想定で取り出す。 */
private fun documentToStringMap(document: Document?): Map<String, String> {
    if (document == null) return emptyMap()
    return runCatching {
        document.asMap().mapValues { (_, v) -> v?.asStringOrNull() ?: v.toString() }
    }.getOrDefault(emptyMap())
}
