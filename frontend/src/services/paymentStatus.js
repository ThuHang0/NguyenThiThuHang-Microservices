export const paymentLabels = { UNKNOWN: "Chưa đối soát", UNPAID: "Chưa thu tiền", PAID: "Đã thu tiền", CANCELLED: "Đã hủy, không thu tiền" };
export const canCollectCod = order => order?.paymentMethod === "COD" && order.paymentStatus === "UNPAID" && order.status === "SHIPPING" && order.inventoryStatus === "DEDUCTED";
export const isPaidCompleted = order => order.status === "COMPLETED" && order.paymentMethod === "COD" && order.paymentStatus === "PAID" && !!order.completedAt && !!order.paidAt && Number(order.paidAmount) > 0 && Number(order.paidAmount) === Number(order.totalAmount);
