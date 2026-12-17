import { useEffect, useState } from "react";
import { productService } from "../../services/productService";

const emptyForm = {
  name: "",
  sku: "",
  price: "",
  quantity: "0",
  categoryId: "",
  brandId: "",
  active: true,
  description: "",
  specifications: "",
};

const money = (value) =>
  new Intl.NumberFormat("vi-VN", {
    style: "currency",
    currency: "VND",
  }).format(value);

export default function ProductManagementPage() {
  const [products, setProducts] = useState([]);
  const [categories, setCategories] = useState([]);
  const [brands, setBrands] = useState([]);
  const [form, setForm] = useState({ ...emptyForm });
  const [editingId, setEditingId] = useState(null);
  const [loading, setLoading] = useState(true);
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState("");
  const [notice, setNotice] = useState("");

  useEffect(() => {
    let cancelled = false;

    Promise.all([
      productService.getAll(),
      productService.getCategories(),
      productService.getBrands(),
    ])
      .then(([productData, categoryData, brandData]) => {
        if (cancelled) return;
        setProducts(productData);
        setCategories(categoryData);
        setBrands(brandData);
      })
      .catch(() => {
        if (!cancelled) {
          setError("Không tải được dữ liệu. Kiểm tra Product Service, Inventory Service và tải lại trang.");
        }
      })
      .finally(() => {
        if (!cancelled) setLoading(false);
      });

    return () => {
      cancelled = true;
    };
  }, []);

  function change(event) {
    const { name, value, type, checked } = event.target;

    setForm((current) => ({
      ...current,
      [name]: type === "checkbox" ? checked : value,
    }));
  }

  function resetForm() {
    setEditingId(null);
    setForm({ ...emptyForm });
  }

  function editProduct(product) {
    setEditingId(product.id);
    setForm({
      name: product.name ?? "",
      sku: product.sku ?? "",
      price: String(product.price ?? ""),
      quantity: String(product.onHand ?? product.quantity ?? 0),
      categoryId: String(product.categoryId ?? ""),
      brandId: String(product.brandId ?? ""),
      active: product.active === true,
      description: product.description ?? "",
      specifications: product.specifications ?? "",
    });
    setError("");
    setNotice("");

    document.getElementById("product-form")?.scrollIntoView({
      behavior: "smooth",
      block: "start",
    });
  }

  function showApiError(err) {
    const data = err.response?.data;
    const details = Object.values(data?.errors || {}).join("; ");

    setError(
      [data?.message, details].filter(Boolean).join(" — ") ||
        "Chưa nhận được xác nhận. Hãy tải lại danh sách trước khi thử lại."
    );
  }

  async function refreshProducts() {
    try {
      setProducts(await productService.getAll());
    } catch {
      setError("Đã lưu thay đổi nhưng chưa tải lại được danh sách. Vui lòng tải lại trang.");
    }
  }

  async function saveProduct(event) {
    event.preventDefault();
    if (busy) return;

    const price = Number(form.price);
    const quantity = Number(form.quantity);

    if (
      !form.name.trim() ||
      !form.sku.trim() ||
      !Number.isFinite(price) ||
      price <= 0 ||
      !Number.isInteger(quantity) ||
      quantity < 0
    ) {
      setError("Kiểm tra tên, SKU, giá và số lượng nguyên không âm.");
      return;
    }

    const data = {
      ...form,
      name: form.name.trim(),
      sku: form.sku.trim(),
      price,
      quantity,
      stockQuantityChanged: editingId !== null && (products.find(p => p.id === editingId)?.stockMissing ||
        quantity !== products.find(p => p.id === editingId)?.onHand),
      categoryId: Number(form.categoryId),
      brandId: Number(form.brandId),
    };

    setBusy(true);
    setError("");
    setNotice("");

    try {
      if (editingId !== null) {
        await productService.update(editingId, data);
      } else {
        await productService.create(data);
      }

      setNotice(editingId !== null ? "Đã cập nhật sản phẩm." : "Đã thêm sản phẩm.");
      resetForm();
      await refreshProducts();
    } catch (err) {
      if (err.savedProductId) {
        setEditingId(err.savedProductId);
        setError(err.userMessage);
      } else showApiError(err);
    } finally {
      setBusy(false);
    }
  }

  async function deleteProduct(product) {
    if (busy || !window.confirm(`Bạn muốn xóa "${product.name}"?`)) return;

    setBusy(true);
    setError("");
    setNotice("");

    try {
      await productService.remove(product.id);
      setNotice("Đã xóa sản phẩm.");

      if (editingId === product.id) resetForm();

      await refreshProducts();
    } catch (err) {
      showApiError(err);
    } finally {
      setBusy(false);
    }
  }

  return (
    <div className="pm-page">
      <h1>Quản lý sản phẩm</h1>
      <p>Thêm điện thoại mới, cập nhật thông tin và quản lý danh mục bán hàng.</p>

      {loading && <p role="status">Đang tải dữ liệu...</p>}
      {error && <p className="pm-error" role="alert">{error}</p>}
      {notice && <p className="pm-notice" role="status">{notice}</p>}

      <section className="pm-panel" id="product-form">
        <h2>{editingId !== null ? `Sửa sản phẩm #${editingId}` : "Thêm sản phẩm"}</h2>

        {!loading && (!categories.length || !brands.length) && (
          <p>Cần có ít nhất một danh mục và một thương hiệu trước khi thêm sản phẩm.</p>
        )}

        <form onSubmit={saveProduct}>
          <fieldset disabled={loading || busy}>
            <div className="pm-grid">
              <label>
                Tên sản phẩm
                <input name="name" value={form.name} onChange={change}
                  required maxLength={150} />
              </label>

              <label>
                SKU
                <input name="sku" value={form.sku} onChange={change}
                  required maxLength={60} />
              </label>

              <label>
                Giá bán (VNĐ)
                <input name="price" type="number" value={form.price}
                  onChange={change} required min="0.01"
                  max="9999999999999.99" step="0.01" />
              </label>

              <label>
                Tồn thực tế (Inventory)
                <input name="quantity" type="number" value={form.quantity}
                  onChange={change} required min="0"
                  max="2147483647" step="1" />
              </label>

              <label>
                Danh mục
                <select name="categoryId" value={form.categoryId}
                  onChange={change} required>
                  <option value="">Chọn danh mục</option>
                  {categories.map((category) => (
                    <option key={category.id} value={category.id}>
                      {category.name}
                    </option>
                  ))}
                </select>
              </label>

              <label>
                Thương hiệu
                <select name="brandId" value={form.brandId}
                  onChange={change} required>
                  <option value="">Chọn thương hiệu</option>
                  {brands.map((brand) => (
                    <option key={brand.id} value={brand.id}>
                      {brand.name}
                    </option>
                  ))}
                </select>
              </label>

              <label>
                Mô tả
                <textarea name="description" value={form.description}
                  onChange={change} rows={3} maxLength={4000} />
              </label>

              <label>
                Thông số kỹ thuật
                <textarea name="specifications" value={form.specifications}
                  onChange={change} rows={3} maxLength={2000} />
              </label>
            </div>

            <label className="pm-checkbox">
              <input name="active" type="checkbox"
                checked={form.active} onChange={change} />
              Đang kinh doanh
            </label>

            <div className="pm-actions">
              <button type="submit"
                disabled={!categories.length || !brands.length}>
                {busy ? "Đang xử lý..." : editingId !== null ? "Lưu thay đổi" : "Thêm sản phẩm"}
              </button>

              {editingId !== null && (
                <button type="button" className="pm-secondary"
                  onClick={resetForm}>
                  Hủy sửa
                </button>
              )}
            </div>
          </fieldset>
        </form>
      </section>

      <section className="pm-panel">
        <h2>Danh sách sản phẩm ({products.length})</h2>

        <div className="pm-table-wrap">
          <table>
            <thead>
              <tr>
                <th>ID</th>
                <th>Sản phẩm / SKU</th>
                <th>Giá bán</th>
                <th>Tồn kho</th>
                <th>Trạng thái</th>
                <th>Thao tác</th>
              </tr>
            </thead>

            <tbody>
              {products.map((product) => (
                <tr key={product.id}>
                  <td>#{product.id}</td>
                  <td>
                    <strong>{product.name}</strong>
                    <br />
                    <small>{product.sku}</small>
                  </td>
                  <td>{money(product.price)}</td>
                  <td>{product.quantity}</td>
                  <td>{product.active ? "Đang bán" : "Ngừng bán"}</td>
                  <td>
                    <div className="pm-actions">
                      <button type="button" disabled={busy}
                        onClick={() => editProduct(product)}>
                        Sửa
                      </button>
                      <button type="button" className="pm-danger"
                        disabled={busy}
                        onClick={() => deleteProduct(product)}>
                        Xóa
                      </button>
                    </div>
                  </td>
                </tr>
              ))}
            </tbody>
          </table>
        </div>

        {!loading && products.length === 0 && <p>Chưa có sản phẩm.</p>}
      </section>
    </div>
  );
}