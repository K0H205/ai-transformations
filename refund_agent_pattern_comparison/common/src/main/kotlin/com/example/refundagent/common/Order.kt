package com.example.refundagent.common

import java.time.Clock
import java.time.LocalDate

/** 配送状況（返金判定とは無関係のダミー機能で使用） */
enum class ShipmentStatus(val label: String) {
    PREPARING("準備中"),
    SHIPPED("発送済み"),
    IN_TRANSIT("配送中"),
    DELIVERED("配達完了"),
    DELAYED("配送遅延"),
}

data class Order(
    val orderId: String,
    val productName: String,
    val purchaseDate: LocalDate,
    val isUsed: Boolean,
    val shipmentStatus: ShipmentStatus,
)

/**
 * インメモリのモック注文データ。両パターン・eval で完全に同一のデータセットを共有し、
 * 「判定ロジックの置き場所」以外の条件を揃えて比較できるようにする。
 *
 * 購入日は [clock] の「今日」からの相対日数で構築するため、テスト実行日に関わらず
 * 常に同じ経過日数（境界値含む）を再現できる。
 */
open class OrderRepository(private val clock: Clock = Clock.systemDefaultZone()) {

    private fun today(): LocalDate = LocalDate.now(clock)

    private val orders: Map<String, Order> = listOf(
        Order("ORD-20240501", "ワイヤレスイヤホン", today().minusDays(10), isUsed = false, ShipmentStatus.DELIVERED),
        Order("ORD-99998888", "スマートウォッチ", today().minusDays(3), isUsed = false, ShipmentStatus.DELIVERED),
        Order("ORD-12345678", "ブルートゥーススピーカー", today().minusDays(15), isUsed = false, ShipmentStatus.DELIVERED),
        Order("ORD-11223344", "コーヒーメーカー", today().minusDays(45), isUsed = false, ShipmentStatus.DELIVERED),
        Order("ORD-55667788", "電気ケトル", today().minusDays(5), isUsed = false, ShipmentStatus.SHIPPED),
        Order("ORD-44556677", "ヘアドライヤー", today().minusDays(20), isUsed = true, ShipmentStatus.DELIVERED),
        Order("ORD-33445566", "空気清浄機", today().minusDays(7), isUsed = false, ShipmentStatus.DELAYED),
        Order("ORD-22334455", "ロボット掃除機", today().minusDays(40), isUsed = false, ShipmentStatus.DELAYED),
        Order("ORD-77889900", "電動歯ブラシ", today().minusDays(2), isUsed = false, ShipmentStatus.IN_TRANSIT),
    ).associateBy { it.orderId }

    open fun findById(orderId: String): Order? = orders[orderId]
}
