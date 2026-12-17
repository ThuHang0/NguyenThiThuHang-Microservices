import test from "node:test";
import assert from "node:assert/strict";
import { isPaidCompleted, canCollectCod } from "./paymentStatus.js";

const paidOrder = { status: "COMPLETED", paymentMethod: "COD", paymentStatus: "PAID", paidAt: "2026-12-17T10:00:00", completedAt: "2026-12-17T10:05:00", paidAmount: 19990000, totalAmount: 19990000 };
test("Doanh thu loại đơn lịch sử chưa đối soát, chưa thu hoặc thu thiếu", () => {
    assert.equal(isPaidCompleted(paidOrder), true);
    for (const change of [{ paymentStatus: "UNKNOWN" }, { paidAt: null }, { completedAt: null }, { paidAmount: 1 }, { status: "CANCELLED" }, { status: "SHIPPING" }])
        assert.equal(isPaidCompleted({ ...paidOrder, ...change }), false);
});
test("Chỉ hiển thị thu COD khi đang giao và kho đã trừ", () => {
    const order = { status: "SHIPPING", inventoryStatus: "DEDUCTED", paymentMethod: "COD", paymentStatus: "UNPAID" };
    assert.equal(canCollectCod(order), true);
    for (const change of [{ status: "PENDING" }, { inventoryStatus: "RESERVED" }, { paymentStatus: "PAID" }, { paymentMethod: "UNKNOWN" }])
        assert.equal(canCollectCod({ ...order, ...change }), false);
});
