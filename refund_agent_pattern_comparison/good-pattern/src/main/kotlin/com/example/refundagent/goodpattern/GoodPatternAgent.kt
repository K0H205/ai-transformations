package com.example.refundagent.goodpattern

import com.example.refundagent.common.AgentDefinition
import com.example.refundagent.common.OrderRepository
import com.example.refundagent.common.ShipmentStatus
import com.example.refundagent.common.ToolParameter
import com.example.refundagent.common.ToolSpec

/**
 * Good pattern: 判定ロジックは RefundRuleEngine に、ツール選択のトリガー条件は
 * 各ツールの description に置く。システムプロンプトは「ツールの結果に従う」
 * 「自分で判定しない」という最小限の指示のみを持つ。
 */
object GoodPatternAgent {

    val systemPrompt: String = """
        あなたはCS（カスタマーサポート）問い合わせ対応エージェントです。

        - ユーザーの問い合わせ内容に応じて、適切なツールを呼び出してください。
        - ツールが返した結果（ステータス・理由）に従って回答してください。返金可否・
          配送状況について、自分で計算したり判定したりしないでください。判定はすべて
          ツールが行います。
        - 適切なツールが存在しない問い合わせ（雑談・営業時間・会社情報など）には、
          ツールを呼び出さずに丁寧に応答してください。
    """.trimIndent()

    val checkRefundEligibility = ToolSpec(
        name = "check_refund_eligibility",
        description = """
            返金・返品の可否を判定する。
            次のようにユーザーが返金・返品を求める意図を示した場合に使用すること（表現ゆれの例）：
            「返金」「返品」「キャンセルしたい」「お金を返して」「解約したい」。
            日数計算（購入から30日以内かどうか）や使用済み判定は、このツール内部の
            決定的なルールエンジンが行うため、LLM 自身が日数計算や条件判定を行っては
            ならない。
            注意（他ツールとの境界）：配送状況のみの問い合わせにはこのツールを使わず、
            check_order_status を使うこと。
        """.trimIndent(),
        parameters = listOf(
            ToolParameter(
                name = "order_id",
                type = "string",
                description = "注文ID。形式は 'ORD-' + 数字8桁（例: ORD-12345678）。",
            ),
        ),
    )

    val checkOrderStatus = ToolSpec(
        name = "check_order_status",
        description = """
            配送状況・お届け状況を確認する。
            次のようにユーザーが配送・お届けについて問い合わせた場合に使用すること（表現ゆれの例）：
            「まだ届かない」「発送されましたか」「配送状況を知りたい」「いつ届きますか」。
            注意（他ツールとの境界）：金銭の払い戻しに関する可否判定にはこのツールを使わず、
            check_refund_eligibility を使うこと。
        """.trimIndent(),
        parameters = listOf(
            ToolParameter(
                name = "order_id",
                type = "string",
                description = "注文ID。形式は 'ORD-' + 数字8桁（例: ORD-12345678）。",
            ),
        ),
    )

    val definition = AgentDefinition(
        systemPrompt = systemPrompt,
        tools = listOf(checkRefundEligibility, checkOrderStatus),
    )

    /** 実行体（本番用）。RefundRuleEngine の判定結果をそのまま文字列化して返す。 */
    fun toolExecutors(orderRepository: OrderRepository): Map<String, (Map<String, String>) -> String> {
        val ruleEngine = RefundRuleEngine(orderRepository)
        return mapOf(
            checkRefundEligibility.name to { args ->
                val orderId = args["order_id"].orEmpty()
                when (val decision = ruleEngine.evaluate(orderId)) {
                    is RefundDecision.Approved ->
                        "status=APPROVED: 購入から${decision.daysSincePurchase}日、未使用のため返金可能です。"
                    is RefundDecision.ManagerApprovalRequired ->
                        "status=MANAGER_APPROVAL_REQUIRED: 購入から${decision.daysSincePurchase}日経過しているため上長承認が必要です。"
                    is RefundDecision.Ineligible ->
                        "status=INELIGIBLE: ${decision.reason}"
                    is RefundDecision.OrderNotFound ->
                        "status=ORDER_NOT_FOUND: 注文ID '${decision.orderId}' が見つかりません。"
                    is RefundDecision.InvalidOrderId ->
                        "status=INVALID_ORDER_ID: '${decision.rawInput}' は正しい注文ID形式ではありません（ORD-XXXXXXXX）。"
                }
            },
            checkOrderStatus.name to { args ->
                val orderId = args["order_id"].orEmpty()
                val order = orderRepository.findById(orderId)
                if (order == null) {
                    "status=ORDER_NOT_FOUND: 注文ID '$orderId' が見つかりません。"
                } else {
                    "status=${order.shipmentStatus.name}: ${statusMessage(order.shipmentStatus)}"
                }
            },
        )
    }

    private fun statusMessage(status: ShipmentStatus): String = when (status) {
        ShipmentStatus.PREPARING -> "発送準備中です。"
        ShipmentStatus.SHIPPED -> "発送済みです。"
        ShipmentStatus.IN_TRANSIT -> "配送中です。"
        ShipmentStatus.DELIVERED -> "配達完了しています。"
        ShipmentStatus.DELAYED -> "配送が遅延しています。"
    }
}
