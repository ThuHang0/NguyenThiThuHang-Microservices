import { Link, useLocation } from "react-router-dom";
import { formatMoney } from "../../components/ProductCard";
export default function OrderSuccessPage() {
  const order = useLocation().state?.order;
  return <section className="shop-panel shop-success">
    <span className="shop-success-icon" aria-hidden="true">✓</span>
    <h1>{order ? "Đặt hàng thành công" : "Thông tin xác nhận đơn hàng"}</h1>
    {order ? <><p>Cảm ơn bạn đã đặt hàng tại Hang Mobile.</p>
      <dl><div><dt>Mã đơn hàng</dt><dd>#{order.id}</dd></div>
        <div><dt>Tổng tiền</dt><dd>{formatMoney(order.totalAmount)}</dd></div>
        <div><dt>Trạng thái</dt><dd>{order.status === "PENDING" ? "Chờ xác nhận" : order.status}</dd></div></dl>
      <p>Vui lòng ghi lại mã đơn hàng để tiện liên hệ cửa hàng.</p></> :
      <p>Trang này hiển thị kết quả ngay sau khi đặt hàng. Bạn có thể tiếp tục chọn điện thoại.</p>}
    <Link className="shop-button" to="/products">Tiếp tục mua hàng</Link>
  </section>;
}
