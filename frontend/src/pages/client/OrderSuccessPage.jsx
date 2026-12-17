import { useEffect, useState } from "react";
import { Link, useLocation, useParams } from "react-router-dom";
import { formatMoney } from "../../services/formatters";
import PaymentSummary from "../../components/PaymentSummary";
import InventoryStatusBadge from "../../components/InventoryStatusBadge";
import { orderService } from "../../services/orderService";

const statuses = { PENDING: "Chờ xác nhận", CONFIRMED: "Đã xác nhận", SHIPPING: "Đang giao", COMPLETED: "Hoàn thành", CANCELLED: "Đã hủy" };
export default function OrderSuccessPage() {
  const seed = useLocation().state?.order;
  const params = useParams();
  const id = params.id || seed?.id;
  const validId = /^[1-9]\d*$/.test(String(id || ""));
  const [order, setOrder] = useState(seed);
  const [error, setError] = useState("");
  const [refresh, setRefresh] = useState(0);
  useEffect(() => {
    if (!validId) return;
    let cancelled = false, timer;
    async function load() {
      try {
        const detail = await orderService.getById(id);
        if (cancelled) return;
        setOrder(detail); setError("");
      } catch (err) {
        if (cancelled) return;
        setError(err.response?.status === 404 ? "Không tìm thấy đơn hàng." : "Chưa cập nhật được trạng thái. Vui lòng tải lại.");
      }
      // Theo dõi cả trạng thái đơn khi nhân viên xác nhận/hủy; không tạo thêm đơn.
      if (!cancelled) timer = setTimeout(load, 5000);
    }
    load();
    return () => { cancelled = true; clearTimeout(timer); };
  }, [id, validId, refresh]);
  const current = order && String(order.id) === String(id) ? order : null;
  return <section className="shop-panel shop-success">
    <h1>Theo dõi đơn hàng</h1>
    <div className="stock-tracking" aria-live="polite">
      {error && <p role="alert">{error}</p>}
      {current ? <>
        <p>Đơn hàng <strong>#{current.id}</strong> · {formatMoney(current.totalAmount)}</p>
        <p>Trạng thái đơn: <strong>{statuses[current.status] || current.status}</strong></p>
        <p>Xử lý kho: <InventoryStatusBadge status={current.inventoryStatus} error={current.inventoryError} /></p>
        {current.inventoryError && <p role="alert">{current.inventoryError} Cửa hàng sẽ kiểm tra và xử lý.</p>}
        {["RESERVED", "RELEASE_PENDING"].includes(current.inventoryStatus) && <p>Yêu cầu đang được xử lý. Trạng thái tự cập nhật khi kho phản hồi.</p>}
        <PaymentSummary order={current} />
        <p>Ghi lại mã đơn hoặc lưu đường dẫn trang này để xem lại.</p>
      </> : <p>{validId ? "Đang tải thông tin đơn hàng…" : "Hãy mở đường dẫn đơn hàng sau khi đặt hàng thành công."}</p>}
      <div className="stock-tracking-actions">
        {validId && <button type="button" className="shop-button" onClick={() => setRefresh(value => value + 1)}>Tải lại trạng thái</button>}
        <Link className="shop-button" to="/products">Tiếp tục mua hàng</Link>
      </div>
    </div>
  </section>;
}
