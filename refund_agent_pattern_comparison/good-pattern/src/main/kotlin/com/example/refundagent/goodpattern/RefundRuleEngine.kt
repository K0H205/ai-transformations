package com.example.refundagent.goodpattern

import com.example.refundagent.common.OrderRepository
import java.time.Clock
import java.time.LocalDate
import java.time.temporal.ChronoUnit

/**
 * 返金可否判定の結果。ステータス文言・理由はすべてここで決定し、LLM には解釈させない。
 */
sealed class RefundDecision {
    abstract val status: String

    data class Approved(val orderId: String, val daysSincePurchase: Long) : RefundDecision() {
        override val status = "APPROVED"
    }

    data class ManagerApprovalRequired(val orderId: String, val daysSincePurchase: Long) : RefundDecision() {
        override val status = "MANAGER_APPROVAL_REQUIRED"
    }

    data class Ineligible(val orderId: String, val reason: String) : RefundDecision() {
        override val status = "INELIGIBLE"
    }

    data class OrderNotFound(val orderId: String) : RefundDecision() {
        override val status = "ORDER_NOT_FOUND"
    }

    data class InvalidOrderId(val rawInput: String) : RefundDecision() {
        override val status = "INVALID_ORDER_ID"
    }
}

/**
 * 返金可否のビジネスルールを一元管理するドメインロジック。
 *
 * - 購入から30日以内 かつ 未使用 -> 返金可能
 * - 30日を超えている -> 上長承認が必要
 * - 使用済み -> 対象外（日数に関わらず）
 * - 注文IDのフォーマット不正 / 注文が見つからない -> それぞれ専用ステータス
 *
 * 日数計算・条件判定はすべてここで決定的に行い、LLM の推論には一切依存しない。
 * 「30日以内」は購入日からの経過日数が30以下であることを指す（29日目・30日目は返金可、31日目は要承認）。
 */
class RefundRuleEngine(
    private val orderRepository: OrderRepository,
    private val clock: Clock = Clock.systemDefaultZone(),
) {
    companion object {
        const val REFUND_WINDOW_DAYS = 30L
        val ORDER_ID_PATTERN = Regex("^ORD-\\d{8}$")
    }

    fun evaluate(orderId: String): RefundDecision {
        if (!ORDER_ID_PATTERN.matches(orderId)) {
            return RefundDecision.InvalidOrderId(orderId)
        }

        val order = orderRepository.findById(orderId)
            ?: return RefundDecision.OrderNotFound(orderId)

        if (order.isUsed) {
            return RefundDecision.Ineligible(orderId, "商品が使用済みのため返金対象外です")
        }

        val today = LocalDate.now(clock)
        val daysSincePurchase = ChronoUnit.DAYS.between(order.purchaseDate, today)

        return if (daysSincePurchase <= REFUND_WINDOW_DAYS) {
            RefundDecision.Approved(orderId, daysSincePurchase)
        } else {
            RefundDecision.ManagerApprovalRequired(orderId, daysSincePurchase)
        }
    }
}
