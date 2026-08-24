package com.example.refundagent.antipattern

import com.example.refundagent.common.AgentDefinition
import com.example.refundagent.common.OrderRepository
import com.example.refundagent.common.ToolParameter
import com.example.refundagent.common.ToolSpec
import java.time.Clock
import java.time.LocalDate

/**
 * Anti pattern: 30日判定・使用済み判定・表現ゆれの解釈・ツール選択の判断を
 * すべてシステムプロンプトの自然言語指示に詰め込む。ツールはほぼパラメータなしの
 * 薄いラッパーで、判定に必要な"生データ"を返すだけ。日数計算や可否判定は
 * LLM が都度、プロンプトの指示を読んで自分で行う。
 */
object AntiPatternAgent {

    val systemPrompt: String = """
        あなたはCS（カスタマーサポート）問い合わせ対応エージェントです。ユーザーからの
        問い合わせに対して、以下のルールに従って対応してください。

        ## 返金ポリシー
        - 商品は購入日から30日以内であれば返金可能です。
        - 購入日から30日を超えている場合は、あなたが自分で返金を認めることはできません。
          その場合は「上長承認が必要」というステータスとして扱ってください。
        - 商品がすでに使用済みの場合は、購入からの日数に関わらず返金の対象外です。
          「対象外」として扱ってください。
        - 日数の計算は、注文情報に含まれる購入日と本日の日付を比較して、あなたが
          自分で計算してください（例えば購入日が2024/01/01で今日が2024/01/25であれば
          24日経過、というように引き算をしてください）。30日ちょうどの場合は返金可能に
          含めてください。

        ## 注文IDの形式
        - 注文IDは "ORD-" の後に数字が8桁続く形式です（例: ORD-12345678）。
        - ユーザーの発言から注文IDらしき文字列を見つけたら、それを使ってツールを
          呼び出してください。

        ## 表現ゆれへの対応
        - ユーザーは「返金してほしい」「返品したい」「キャンセルしたい」「お金を返して」
          「解約したい」など、様々な言い方で返金・返品を求めてきます。これらはすべて
          同じ意図（返金判定）として扱ってください。
        - 一方で「まだ届かない」「発送されましたか」「配送状況を知りたい」といった
          発言は、返金の話ではなく配送状況の確認です。返金判定のツールと配送状況確認の
          ツールを混同しないよう注意してください。
        - 特に「届かないので返金してほしい」のように配送の話と返金の話が混ざっている
          場合は、最終的にユーザーが求めているのが返金なのか配送状況の確認なのかを
          文脈から判断してください。

        ## ツールの使い方
        - 返金・返品に関する問い合わせだと判断した場合は check_refund_eligibility
          ツールを呼び出し、その結果（購入日・使用済みフラグなど）をもとに、上記の
          返金ポリシーに従ってあなたが最終的な可否を判定してください。
        - 配送状況に関する問い合わせだと判断した場合は check_order_status ツールを
          呼び出してください。
        - 返金にも配送にも関係ない問い合わせ（雑談、営業時間、会社情報など）には、
          ツールを使わずに丁寧に回答してください。

        以上のルールをすべて踏まえ、ユーザーへの応答を作成してください。
    """.trimIndent()

    val checkRefundEligibility = ToolSpec(
        name = "check_refund_eligibility",
        description = "返金・返品の可否を判定する。",
        parameters = listOf(
            ToolParameter(name = "order_id", type = "string", description = "注文ID"),
        ),
    )

    val checkOrderStatus = ToolSpec(
        name = "check_order_status",
        description = "配送状況を確認する。",
        parameters = listOf(
            ToolParameter(name = "order_id", type = "string", description = "注文ID"),
        ),
    )

    val definition = AgentDefinition(
        systemPrompt = systemPrompt,
        tools = listOf(checkRefundEligibility, checkOrderStatus),
    )

    /**
     * 実行体（本番用）。判定は一切行わず、LLM がシステムプロンプトの指示を読んで
     * 自分で計算・判定するための"生データ"をそのまま返す。
     */
    fun toolExecutors(
        orderRepository: OrderRepository,
        clock: Clock = Clock.systemDefaultZone(),
    ): Map<String, (Map<String, String>) -> String> = mapOf(
        checkRefundEligibility.name to { args ->
            val orderId = args["order_id"].orEmpty()
            val order = orderRepository.findById(orderId)
            if (order == null) {
                "order_id=$orderId が見つかりません"
            } else {
                "product_name=${order.productName}, purchase_date=${order.purchaseDate}, " +
                    "is_used=${order.isUsed}, today=${LocalDate.now(clock)}"
            }
        },
        checkOrderStatus.name to { args ->
            val orderId = args["order_id"].orEmpty()
            val order = orderRepository.findById(orderId)
            if (order == null) "order_id=$orderId が見つかりません" else "shipment_status=${order.shipmentStatus.name}"
        },
    )
}
