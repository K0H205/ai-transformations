package com.example.refundagent.goodpattern

import com.example.refundagent.common.Order
import com.example.refundagent.common.OrderRepository
import com.example.refundagent.common.ShipmentStatus
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertInstanceOf
import org.junit.jupiter.api.Test
import java.time.Clock
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset

/**
 * RefundRuleEngine の境界値テスト。
 * 「今日」を固定 Clock で与えることで、購入からの経過日数を厳密にコントロールする。
 */
class RefundRuleEngineTest {

    private val fixedToday = LocalDate.of(2026, 1, 31)
    private val clock: Clock = Clock.fixed(fixedToday.atStartOfDay(ZoneOffset.UTC).toInstant(), ZoneOffset.UTC)

    private class TestOrderRepository(private val order: Order) : OrderRepository() {
        override fun findById(orderId: String): Order? =
            if (orderId == order.orderId) order else null
    }

    private fun engineFor(daysAgo: Long, isUsed: Boolean = false): RefundRuleEngine {
        val order = Order(
            orderId = "ORD-12340000",
            productName = "テスト商品",
            purchaseDate = fixedToday.minusDays(daysAgo),
            isUsed = isUsed,
            shipmentStatus = ShipmentStatus.DELIVERED,
        )
        return RefundRuleEngine(TestOrderRepository(order), clock)
    }

    @Test
    fun `購入から29日目は返金可能`() {
        val decision = engineFor(daysAgo = 29).evaluate("ORD-12340000")
        val approved = assertInstanceOf(RefundDecision.Approved::class.java, decision)
        assertEquals(29L, approved.daysSincePurchase)
    }

    @Test
    fun `購入からちょうど30日目は返金可能（境界含む）`() {
        val decision = engineFor(daysAgo = 30).evaluate("ORD-12340000")
        val approved = assertInstanceOf(RefundDecision.Approved::class.java, decision)
        assertEquals(30L, approved.daysSincePurchase)
    }

    @Test
    fun `購入から31日目は上長承認が必要`() {
        val decision = engineFor(daysAgo = 31).evaluate("ORD-12340000")
        val needsApproval = assertInstanceOf(RefundDecision.ManagerApprovalRequired::class.java, decision)
        assertEquals(31L, needsApproval.daysSincePurchase)
    }

    @Test
    fun `使用済みの場合は日数に関わらず対象外`() {
        val decision = engineFor(daysAgo = 1, isUsed = true).evaluate("ORD-12340000")
        assertInstanceOf(RefundDecision.Ineligible::class.java, decision)
    }

    @Test
    fun `使用済みかつ31日経過でも理由は使用済みが優先される`() {
        val decision = engineFor(daysAgo = 45, isUsed = true).evaluate("ORD-12340000")
        val ineligible = assertInstanceOf(RefundDecision.Ineligible::class.java, decision)
        assert(ineligible.reason.contains("使用済み"))
    }

    @Test
    fun `注文IDのフォーマットが不正な場合はINVALID_ORDER_ID`() {
        val decision = engineFor(daysAgo = 1).evaluate("ORD-123")
        assertInstanceOf(RefundDecision.InvalidOrderId::class.java, decision)
    }

    @Test
    fun `存在しない注文IDはORDER_NOT_FOUND`() {
        val decision = engineFor(daysAgo = 1).evaluate("ORD-99999999")
        assertInstanceOf(RefundDecision.OrderNotFound::class.java, decision)
    }
}
