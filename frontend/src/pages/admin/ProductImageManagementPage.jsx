import { useEffect, useState } from "react";
import { productService } from "../../services/productService";
import { productImageService } from "../../services/productImageService";

const emptyForm = {
  productId: "",
  imageUrl: "",
  altText: "",
  sortOrder: "0",
};

export default function ProductImageManagementPage() {
  const [images, setImages] = useState([]);
  const [products, setProducts] = useState([]);
  const [form, setForm] = useState({ ...emptyForm });
  const [editingId, setEditingId] = useState(null);
  const [loading, setLoading] = useState(true);
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState("");
  const [notice, setNotice] = useState("");

  useEffect(() => {
    let cancelled = false;

    Promise.all([
      productImageService.getAll(),
      productService.getAll(),
    ])
      .then(([imageData, productData]) => {
        if (cancelled) return;
        setImages(imageData);
        setProducts(productData);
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

  function resetForm() {
    setEditingId(null);
    setForm({ ...emptyForm });
  }

  function change(event) {
    const { name, value } = event.target;
    setForm((current) => ({ ...current, [name]: value }));
  }

  function showError(err) {
    const data = err.response?.data;
    const details = Object.values(data?.errors || {}).join("; ");

    setError(
      [data?.message, details].filter(Boolean).join(" — ") ||
        "Chưa nhận được xác nhận. Hãy tải lại trang trước khi thử lại."
    );
  }

  async function reloadImages() {
    try {
      setImages(await productImageService.getAll());
    } catch {
      setError("Đã lưu thay đổi nhưng chưa tải lại được danh sách. Vui lòng tải lại trang.");
    }
  }

  async function save(event) {
    event.preventDefault();
    if (busy) return;

    const productId = Number(form.productId);
    const sortOrder = Number(form.sortOrder);
    const imageUrl = form.imageUrl.trim();

    if (
      !Number.isSafeInteger(productId) ||
      productId < 1 ||
      form.sortOrder === "" ||
      !Number.isInteger(sortOrder) ||
      sortOrder < 0 ||
      !/^(https?:\/\/|\/)[^\s]+$/.test(imageUrl)
    ) {
      setError("Kiểm tra sản phẩm, URL ảnh và thứ tự ảnh nguyên không âm.");
      return;
    }

    const data = {
      productId,
      imageUrl,
      altText: form.altText.trim(),
      sortOrder,
    };

    setBusy(true);
    setError("");
    setNotice("");

    try {
      if (editingId !== null) {
        await productImageService.update(editingId, data);
      } else {
        await productImageService.create(data);
      }

      setNotice(editingId !== null ? "Đã cập nhật ảnh." : "Đã thêm ảnh.");
      resetForm();
      await reloadImages();
    } catch (err) {
      showError(err);
    } finally {
      setBusy(false);
    }
  }

  function edit(image) {
    setEditingId(image.id);
    setForm({
      productId: String(image.productId),
      imageUrl: image.imageUrl ?? "",
      altText: image.altText ?? "",
      sortOrder: String(image.sortOrder ?? 0),
    });
    setError("");
    setNotice("");

    document.getElementById("image-form")?.scrollIntoView({
      behavior: "smooth",
      block: "start",
    });
  }

  async function remove(image) {
    if (
      busy ||
      !window.confirm(`Xóa ảnh #${image.id} của "${image.productName}"?`)
    ) return;

    setBusy(true);
    setError("");
    setNotice("");

    try {
      await productImageService.remove(image.id);
      if (editingId === image.id) resetForm();

      setNotice("Đã xóa ảnh.");
      await reloadImages();
    } catch (err) {
      showError(err);
    } finally {
      setBusy(false);
    }
  }

  return (
    <div className="pm-page">
      <h1>Quản lý ảnh sản phẩm</h1>
      <p>Nhập đường dẫn ảnh đã có trên website hoặc trong thư mục public.</p>

      {loading && <p role="status">Đang tải dữ liệu...</p>}
      {error && <p className="pm-error" role="alert">{error}</p>}
      {notice && <p className="pm-notice" role="status">{notice}</p>}

      <section className="pm-panel" id="image-form">
        <h2>{editingId !== null ? `Sửa ảnh #${editingId}` : "Thêm ảnh"}</h2>

        {!loading && !products.length && (
          <p>Cần tạo sản phẩm trước khi thêm ảnh.</p>
        )}

        <form onSubmit={save}>
          <fieldset disabled={loading || busy}>
            <div className="pm-grid">
              <label>
                Sản phẩm
                <select
                  name="productId"
                  value={form.productId}
                  onChange={change}
                  required
                >
                  <option value="">Chọn sản phẩm</option>
                  {products.map((product) => (
                    <option key={product.id} value={product.id}>
                      #{product.id} — {product.name}
                    </option>
                  ))}
                </select>
              </label>

              <label>
                Đường dẫn ảnh
                <input
                  name="imageUrl"
                  value={form.imageUrl}
                  onChange={change}
                  placeholder="/iphone-test.jpg"
                  required
                  maxLength={1000}
                />
              </label>

              <label>
                Mô tả ảnh
                <input
                  name="altText"
                  value={form.altText}
                  onChange={change}
                  maxLength={200}
                />
              </label>

              <label>
                Thứ tự ảnh
                <input
                  name="sortOrder"
                  type="number"
                  value={form.sortOrder}
                  onChange={change}
                  required
                  min="0"
                  max="2147483647"
                  step="1"
                />
              </label>
            </div>

            <div className="pm-actions" style={{ marginTop: 20 }}>
              <button type="submit" disabled={!products.length}>
                {busy ? "Đang xử lý..." : editingId !== null ? "Lưu thay đổi" : "Thêm ảnh"}
              </button>

              {editingId !== null && (
                <button
                  type="button"
                  className="pm-secondary"
                  onClick={resetForm}
                >
                  Hủy sửa
                </button>
              )}
            </div>
          </fieldset>
        </form>
      </section>

      <section className="pm-panel">
        <h2>Danh sách ảnh ({images.length})</h2>

        <div className="pm-table-wrap">
          <table>
            <thead>
              <tr>
                <th>Ảnh</th>
                <th>Sản phẩm</th>
                <th>Mô tả</th>
                <th>Thứ tự</th>
                <th>Thao tác</th>
              </tr>
            </thead>

            <tbody>
              {images.map((image) => (
                <tr key={image.id}>
                  <td>
                    <img
                      src={image.imageUrl}
                      alt={image.altText || image.productName}
                      width={70}
                      height={85}
                      loading="lazy"
                      style={{ objectFit: "contain" }}
                    />
                  </td>
                  <td>
                    <strong>{image.productName}</strong>
                    <br />
                    <small>Sản phẩm #{image.productId}</small>
                  </td>
                  <td>{image.altText || "—"}</td>
                  <td>{image.sortOrder}</td>
                  <td>
                    <div className="pm-actions">
                      <button
                        type="button"
                        disabled={busy}
                        onClick={() => edit(image)}
                      >
                        Sửa
                      </button>

                      <button
                        type="button"
                        className="pm-danger"
                        disabled={busy}
                        onClick={() => remove(image)}
                      >
                        Xóa
                      </button>
                    </div>
                  </td>
                </tr>
              ))}
            </tbody>
          </table>
        </div>

        {!loading && !images.length && <p>Chưa có ảnh sản phẩm.</p>}
      </section>
    </div>
  );
}