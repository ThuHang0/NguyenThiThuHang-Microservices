import { useEffect, useMemo, useRef, useState } from "react";
import { useNavigate } from "react-router-dom";
import { productService } from "../../services/productService";
import { productImageService } from "../../services/productImageService";
import { orderService } from "../../services/orderService";
import { readCart, saveCart } from "../../services/cartService";
import ProductCard from "../../components/ProductCard";
import Cart from "../../components/Cart";

function cartDetails(cart, products) {
  return cart.map(item => {
    const product = products.find(product => product.id === item.productId);
    const problem = !product || !product.active ? "Sản phẩm không còn kinh doanh. Vui lòng xóa khỏi giỏ." :
      item.quantity > product.quantity ? `Chỉ còn ${product.quantity} sản phẩm. Vui lòng điều chỉnh giỏ hàng.` : "";
    return { ...item, product, problem };
  });
}

export default function ProductListPage() {
  const [products, setProducts] = useState([]);
  const [images, setImages] = useState([]);
  const [imagesLoading, setImagesLoading] = useState(true);
  const [imageError, setImageError] = useState("");
  const [loading, setLoading] = useState(true);
  const [loadError, setLoadError] = useState("");
  const [reload, setReload] = useState(0);
  const [cart, setCart] = useState(readCart);
  const [query, setQuery] = useState("");
  const [notice, setNotice] = useState("");
  const [error, setError] = useState("");
  const [fieldErrors, setFieldErrors] = useState({});
  const [submitting, setSubmitting] = useState(false);
  const submitLock = useRef(false);
  const navigate = useNavigate();
  useEffect(() => { saveCart(cart); }, [cart]);
  useEffect(() => {
    let cancelled = false;
    productService.getAll().then(data => {
      if (!cancelled) setProducts(data);
    }).catch(err => {
      if (!cancelled) setLoadError(err.response?.data?.message || "Không tải được sản phẩm. Hãy kiểm tra Product Service.");
    }).finally(() => { if (!cancelled) setLoading(false); });
    productImageService.getAll().then(data => {
      if (!cancelled) setImages(data);
    }).catch(() => {
      if (!cancelled) setImageError("Chưa tải được ảnh sản phẩm. Bạn vẫn có thể chọn và đặt hàng.");
    }).finally(() => { if (!cancelled) setImagesLoading(false); });
    return () => { cancelled = true; };
  }, [reload]);
  const imagesByProduct = useMemo(() => {
    const grouped = new Map();
    const sorted = [...images].sort((a, b) =>
      (a.sortOrder ?? 0) - (b.sortOrder ?? 0) || a.id - b.id);
    for (const image of sorted) {
      if (!grouped.has(image.productId)) grouped.set(image.productId, []);
      grouped.get(image.productId).push(image);
    }
    return grouped;
  }, [images]);
  const items = cartDetails(cart, products).map(item => ({
    ...item, images: imagesByProduct.get(item.productId) || [],
  }));
  const visible = products.filter(product => product.active && product.name.toLocaleLowerCase("vi").includes(query.toLocaleLowerCase("vi")));

  function reloadCatalog() {
    setLoading(true);
    setImagesLoading(true);
    setLoadError("");
    setImageError("");
    setReload(value => value + 1);
  }

  function addProduct(product, quantity) {
    const existing = cart.find(item => item.productId === product.id);
    if ((!existing && cart.length >= 100) || (existing?.quantity || 0) + quantity > Math.min(product.quantity, 1000)) {
      setNotice("Không thể thêm vượt số lượng còn hàng, 1.000 máy mỗi dòng hoặc 100 dòng sản phẩm.");
      return;
    }
    setCart(current => existing ? current.map(item => item.productId === product.id ? { ...item, quantity: item.quantity + quantity } : item) :
      [...current, { productId: product.id, quantity }]);
    setNotice(`Đã thêm ${quantity} ${product.name} vào giỏ hàng.`);
    setError("");
  }

  async function placeOrder(event) {
    event.preventDefault();
    if (submitLock.current || loading || loadError || !cart.length || items.some(item => item.problem)) return;
    const form = new FormData(event.currentTarget);
    const customerName = String(form.get("customerName")).trim();
    const phone = String(form.get("phone")).trim();
    const address = String(form.get("address")).trim();
    if (!customerName || !address || !/^[0-9+() -]{9,15}$/.test(phone)) {
      setError("Vui lòng nhập họ tên, địa chỉ và số điện thoại hợp lệ (9–15 ký tự).");
      return;
    }
    submitLock.current = true;
    setSubmitting(true);
    setError("");
    setFieldErrors({});
    try {
      const latest = await productService.getAll();
      const checked = cartDetails(cart, latest);
      setProducts(latest);
      if (checked.some(item => item.problem)) {
        setError("Số lượng hoặc trạng thái sản phẩm đã thay đổi. Vui lòng kiểm tra giỏ hàng.");
        return;
      }
      if (checked.some(item => item.product.price !== items.find(previous => previous.productId === item.productId)?.product?.price)) {
        setError("Giá sản phẩm đã thay đổi. Giỏ hàng đã cập nhật giá mới; vui lòng kiểm tra và đặt hàng lại.");
        return;
      }
      const order = await orderService.create({ customerName, phone, address,
        note: String(form.get("note")).trim(),
        items: cart.map(({ productId, quantity }) => ({ productId, quantity })),
      });
      saveCart([]);
      setCart([]);
      navigate("/order-success", { replace: true, state: { order } });
    } catch (err) {
      setError(err.response?.data?.message || "Chưa nhận được xác nhận từ máy chủ. Hãy kiểm tra đơn trong trang Quản trị trước khi gửi lại để tránh trùng đơn.");
      setFieldErrors(err.response?.data?.errors || {});
    } finally {
      submitLock.current = false;
      setSubmitting(false);
    }
  }

  return <div className="shop-page">
    <section className="shop-banner"><div><span className="shop-eyebrow">HANG MOBILE / CỬA HÀNG ONLINE</span>
      <h1>Điện thoại dành cho bạn</h1><p>Chọn sản phẩm, thêm vào giỏ và gửi thông tin giao hàng.</p></div>
      <a className="shop-button shop-button-light" href="#checkout">Xem giỏ hàng ({cart.reduce((sum, item) => sum + item.quantity, 0)})</a>
    </section>
    <div className="shop-layout">
      <section aria-labelledby="products-title"><div className="shop-section-heading"><h2 id="products-title">Danh sách điện thoại</h2><span>{visible.length} sản phẩm</span></div>
        <label className="shop-search">Tìm điện thoại<input type="search" value={query} placeholder="Nhập tên điện thoại…" onChange={event => setQuery(event.target.value)} /></label>
        {loading && <p role="status">Đang tải sản phẩm...</p>}
        {loadError && <div className="shop-alert" role="alert">{loadError} <button type="button" onClick={reloadCatalog}>Thử lại</button></div>}
        {imagesLoading && !loading && <p className="shop-muted" role="status">Đang tải ảnh sản phẩm...</p>}
        {imageError && <p className="shop-muted" role="status">{imageError} <button className="shop-text-button" type="button" disabled={submitting} onClick={reloadCatalog}>Tải lại ảnh</button></p>}
        {!loading && !loadError && !visible.length && <p>Không có sản phẩm phù hợp.</p>}
        <div className="shop-product-grid">{visible.map(product => <ProductCard key={product.id} product={product} images={imagesByProduct.get(product.id)} onAdd={addProduct} disabled={submitting || loading || !!loadError} />)}</div>
        <p className="shop-notice" role="status">{notice}</p>
      </section>
      <div id="checkout" className="shop-checkout">
        <Cart items={loading ? [] : items} disabled={submitting || loading} onChange={(id, quantity) => setCart(current => current.map(item => item.productId === id ? { ...item, quantity } : item))}
          onRemove={id => setCart(current => current.filter(item => item.productId !== id))} />
        <form className="shop-panel" onSubmit={placeOrder}>
          <h2>Thông tin giao hàng</h2>
          <fieldset disabled={submitting}>
            <label>Họ và tên<input name="customerName" autoComplete="name" required maxLength="100" />{fieldErrors.customerName && <span className="shop-field-error">{fieldErrors.customerName}</span>}</label>
            <label>Số điện thoại<input name="phone" type="tel" autoComplete="tel" required minLength="9" maxLength="15" pattern="[0-9+() \-]{9,15}" title="9–15 ký tự: chữ số, +, ngoặc, khoảng trắng hoặc dấu gạch ngang" />{fieldErrors.phone && <span className="shop-field-error">{fieldErrors.phone}</span>}</label>
            <label>Địa chỉ nhận hàng<textarea name="address" autoComplete="street-address" rows="2" required maxLength="500" />{fieldErrors.address && <span className="shop-field-error">{fieldErrors.address}</span>}</label>
            <label>Ghi chú (không bắt buộc)<textarea name="note" rows="2" maxLength="1000" /></label>
          </fieldset>
          {error && <div role="alert" className="shop-alert">{error}{Object.entries(fieldErrors).filter(([key]) => !["customerName", "phone", "address"].includes(key)).map(([key, message]) => <p key={key}>{key}: {String(message)}</p>)}</div>}
          <button className="shop-button shop-submit" type="submit" disabled={submitting || loading || !!loadError || !cart.length || items.some(item => item.problem)}>{submitting ? "Đang gửi đơn…" : "Đặt hàng"}</button>
          <p className="shop-muted">Đơn hàng mới sẽ ở trạng thái chờ xác nhận.</p>
        </form>
      </div>
    </div>
  </div>;
}
