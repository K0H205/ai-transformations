package com.example.refundagent.eval

import com.example.refundagent.common.AgentDefinition
import com.example.refundagent.common.ModelClient
import com.example.refundagent.common.ModelDecision
import com.example.refundagent.common.ModelUsage
import com.example.refundagent.common.ToolCallIntent
import com.example.refundagent.common.ToolSpec
import com.example.refundagent.common.estimateTokenCount

/**
 * 実LLMを使わない決定的な参照実装。
 *
 * このサンドボックス環境には Bedrock / Anthropic の有効な API 認証情報がないため、
 * eval ハーネスの動作確認・デモ実行専用として用意した「LLMの代わり」である。
 * 実際のモデル推論は一切行わない（本番実装は
 * [com.example.refundagent.common.BedrockAgentCoreModelClient]）。
 *
 * ## ルーティングの仕組み（ツールごとに2種類のシグナルだけを見る）
 * 1. **引用フレーズ一致**（強シグナル、重み10）：ツールの description 中の
 *    `「...」` で書かれた例文（表現ゆれの例）がユーザー発言に部分一致するか。
 * 2. **漢字バイグラム一致**（弱シグナル、重み1）：ツールの description 全体から
 *    抽出した「隣接する2文字の漢字」の集合と、ユーザー発言から抽出した同様の集合の
 *    共通要素数。ひらがなの助詞・助動詞（「が」「した」など）由来のノイズを避けつつ、
 *    複合語のおおまかな一致を見るための最低限のフォールバック。
 *
 * この2つはどちらも「ツールの description に何が書かれているか」だけを見ており、
 * パターンごとに異なる正解を割り当てる特別扱いは一切していない。good-pattern は
 * description に表現ゆれの例・境界条件を文章として書き込んでいるため両方の
 * シグナルが働きやすく、anti-pattern は description が薄い（ルールはシステム
 * プロンプト側にしかない）ためシグナルが弱い ―― という「ロジックの置き場所の違い」が
 * そのままヒット率の差として現れる。
 */
class ReferenceModelClient(private val matchThreshold: Int = 1) : ModelClient {

    override fun decideToolCall(agent: AgentDefinition, userMessage: String): ModelDecision {
        val start = System.nanoTime()

        val orderId = ORDER_ID_REGEX.find(userMessage)?.value
        val messageKanjiBigrams = kanjiBigrams(userMessage)

        val scored = agent.tools.map { tool -> tool to score(tool, userMessage, messageKanjiBigrams) }
        val best = scored.maxByOrNull { it.second }
        val runnerUp = scored.filter { it.first != best?.first }.maxOfOrNull { it.second } ?: 0

        // 同点1位が複数ある場合はツール選択を確信できないものとして扱う。
        val isAmbiguous = best != null && scored.count { it.second == best.second } > 1

        val intent = if (best != null && best.second >= matchThreshold && !isAmbiguous && best.second > runnerUp) {
            val hasOrderIdParam = best.first.parameters.any { it.name == "order_id" }
            val args = if (orderId != null && hasOrderIdParam) mapOf("order_id" to orderId) else emptyMap()
            ToolCallIntent(toolName = best.first.name, arguments = args)
        } else {
            ToolCallIntent(toolName = null, assistantText = "(ツール不要、または判定不能)")
        }

        val latencyMs = (System.nanoTime() - start) / 1_000_000
        val toolsText = agent.tools.joinToString("\n") { it.name + it.description }
        val usage = ModelUsage(
            inputTokens = estimateTokenCount(agent.systemPrompt) +
                estimateTokenCount(toolsText) +
                estimateTokenCount(userMessage),
            outputTokens = 20,
        )

        return ModelDecision(intent = intent, usage = usage, latencyMs = latencyMs)
    }

    private fun score(tool: ToolSpec, userMessage: String, messageKanjiBigrams: Set<String>): Int {
        val quotedPhrases = QUOTE_PHRASE_REGEX.findAll(tool.description).map { it.groupValues[1] }
        val quoteScore = quotedPhrases.count { userMessage.contains(it) } * QUOTE_MATCH_WEIGHT

        val descriptionBigrams = kanjiBigrams(tool.description)
        val bigramScore = messageKanjiBigrams.intersect(descriptionBigrams).size

        return quoteScore + bigramScore
    }

    /** 隣接する2文字がどちらも CJK 漢字であるものだけをバイグラムとして抽出する。 */
    private fun kanjiBigrams(text: String): Set<String> {
        val bigrams = mutableSetOf<String>()
        for (i in 0 until text.length - 1) {
            val a = text[i]
            val b = text[i + 1]
            if (isKanji(a) && isKanji(b)) {
                bigrams += "$a$b"
            }
        }
        return bigrams
    }

    private fun isKanji(c: Char): Boolean = c.code in 0x4E00..0x9FFF

    companion object {
        private val ORDER_ID_REGEX = Regex("ORD-\\d{8}")
        private val QUOTE_PHRASE_REGEX = Regex("「([^」]+)」")
        private const val QUOTE_MATCH_WEIGHT = 10
    }
}
