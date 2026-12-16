import { useState } from "react";
import ProductImage from "./ProductImage";
export const formatMoney = value => new Intl.NumberFormat("vi-VN", { style: "currency", currency: "VND" }).format(value);
export default function ProductCard({ product, images, onAdd, disabled }) {
  const [quantity, setQuantity] = useState("1");
  const max = Math.min(product.quantity, 1000);
  const valid = Number.isInteger(Number(quantity)) && Number(quantity) >= 1 && Number(quantity) <= max;
  return <article className="shop-product">
    <ProductImage images={images} name={product.name} />
    <span className="shop-tag">{max > 0 ? "Đang kinh doanh" : "Tạm hết hàng"}</span>
    <h3>{product.name}</h3><p className="shop-price">{formatMoney(product.price)}</p>
    <p className="shop-muted">Còn {product.quantity} sản phẩm</p>
    <div className="shop-product-actions"><label>Số lượng
      <input type="number" min="1" max={Math.max(max, 1)} step="1" value={quantity} aria-label={`Số lượng ${product.name}`}
        disabled={disabled || max < 1} onChange={event => setQuantity(event.target.value)} /></label>
      <button type="button" className="shop-button" disabled={disabled || !valid} onClick={() => onAdd(product, Number(quantity))}>Thêm vào giỏ</button>
    </div>
  </article>;
}
