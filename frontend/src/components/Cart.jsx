import { formatMoney } from "../services/formatters";
import ProductImage from "./ProductImage";
export default function Cart({ items, onChange, onRemove, disabled }) {
  const total = items.reduce((sum, item) => sum + (item.product?.price || 0) * item.quantity, 0);
  return <section className="shop-panel" aria-labelledby="cart-title">
    <div className="shop-section-heading"><h2 id="cart-title">Giỏ hàng</h2><span>{items.length} sản phẩm</span></div>
    {items.length === 0 ? <p className="shop-muted">Chọn điện thoại để bắt đầu đặt hàng.</p> : <>
      <ul className="shop-cart-list">{items.map(item => <li key={item.productId}>
        <div className="shop-cart-product">
          <ProductImage images={item.images} name={item.product?.name || `Sản phẩm #${item.productId}`} compact />
          <div><strong>{item.product?.name || `Sản phẩm #${item.productId}`}</strong>
          <p className="shop-muted">{item.product ? formatMoney(item.product.price) : "Không còn trong danh mục"}</p>
          {item.problem && <p className="shop-field-error">{item.problem}</p>}</div>
        </div>
        <div className="shop-cart-actions"><label>Số lượng
          <select value={item.quantity} disabled={disabled} aria-label={`Số lượng trong giỏ ${item.product?.name || item.productId}`}
            onChange={event => onChange(item.productId, Number(event.target.value))}>
            {Array.from({ length: Math.max(item.quantity, Math.min(item.product?.quantity || 1, 1000)) }, (_, i) => <option key={i + 1}>{i + 1}</option>)}
          </select></label>
          <button type="button" className="shop-text-button" disabled={disabled} onClick={() => onRemove(item.productId)}>Xóa</button></div>
      </li>)}</ul>
      <div className="shop-total"><span>Tổng tiền dự kiến</span><strong>{formatMoney(total)}</strong></div>
      <p className="shop-muted">Tổng tiền chính thức được xác nhận khi tạo đơn hàng.</p>
    </>}
  </section>;
}
