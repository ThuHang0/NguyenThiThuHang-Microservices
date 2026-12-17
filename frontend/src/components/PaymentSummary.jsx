import { paymentLabels } from "../services/paymentStatus";
import { formatMoney } from "../services/formatters";
import "./InventoryStatusBadge.css";

export default function PaymentSummary({ order }) {
    return <div className="payment-summary">
        <p>Thanh toán: <strong>{order.paymentMethod === "COD" ? "COD — tiền mặt khi giao hàng" : "Chưa đối soát phương thức"}</strong></p>
        <p><span className={`stock-state stock-state-${order.paymentStatus === "PAID" ? "success" : "pending"}`}>{paymentLabels[order.paymentStatus] || paymentLabels.UNKNOWN}</span></p>
        {order.paymentStatus === "PAID" && <p>Đã thu {formatMoney(order.paidAmount)}{order.paidAt ? ` · ${new Date(order.paidAt).toLocaleString("vi-VN")}` : ""}</p>}
        {order.completedAt && <p>Hoàn thành: {new Date(order.completedAt).toLocaleString("vi-VN")}</p>}
    </div>;
}
