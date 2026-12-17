export const inventoryLabels = {
    UNKNOWN: "Chưa đối soát kho",
    RESERVED: "Đang chờ trừ kho",
    DEDUCTED: "Đã trừ kho",
    RELEASE_PENDING: "Đang chờ hoàn kho",
    RELEASED: "Đã giải phóng kho",
    DEDUCT_FAILED: "Lỗi trừ kho",
    RELEASE_FAILED: "Lỗi hoàn kho",
};

export const canRetryInventory = order => order && (
    (order.status === "CANCELLED" && order.inventoryStatus !== "RELEASED") ||
    (["PENDING", "CONFIRMED"].includes(order.status) &&
        !["DEDUCTED", "RELEASED"].includes(order.inventoryStatus))
);

