import { useEffect, useState } from "react";
import {
  categoryService,
  brandService,
} from "../../services/catalogService";

export default function CatalogManagementPage({ type }) {
  const service = type === "categories" ? categoryService : brandService;
  const title = type === "categories" ? "danh mục" : "thương hiệu";

  const [items, setItems] = useState([]);
  const [form, setForm] = useState({ name: "", description: "" });
  const [editingId, setEditingId] = useState(null);
  const [loading, setLoading] = useState(true);
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState("");
  const [notice, setNotice] = useState("");

  useEffect(() => {
    let cancelled = false;

    service.getAll()
      .then((data) => {
        if (!cancelled) setItems(data);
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
  }, [service]);

  function resetForm() {
    setEditingId(null);
    setForm({ name: "", description: "" });
  }

  function showError(err) {
    const data = err.response?.data;
    const details = Object.values(data?.errors || {}).join("; ");

    setError(
      [data?.message, details].filter(Boolean).join(" — ") ||
        "Chưa nhận được xác nhận. Hãy tải lại trang trước khi thử lại."
    );
  }

  async function reloadItems() {
    try {
      setItems(await service.getAll());
    } catch {
      setError("Đã lưu thay đổi nhưng chưa tải lại được danh sách. Vui lòng tải lại trang.");
    }
  }

  async function save(event) {
    event.preventDefault();
    if (busy) return;

    const data = {
      name: form.name.trim(),
      description: form.description.trim(),
    };

    if (!data.name) {
      setError("Tên không được để trống.");
      return;
    }

    setBusy(true);
    setError("");
    setNotice("");

    try {
      if (editingId !== null) {
        await service.update(editingId, data);
      } else {
        await service.create(data);
      }

      setNotice("Đã lưu thành công.");
      resetForm();
      await reloadItems();
    } catch (err) {
      showError(err);
    } finally {
      setBusy(false);
    }
  }

  function edit(item) {
    setEditingId(item.id);
    setForm({
      name: item.name ?? "",
      description: item.description ?? "",
    });
    setError("");
    setNotice("");

    document.getElementById("catalog-name")?.focus();
  }

  async function remove(item) {
    if (busy || !window.confirm(`Bạn muốn xóa "${item.name}"?`)) return;

    setBusy(true);
    setError("");
    setNotice("");

    try {
      await service.remove(item.id);

      if (editingId === item.id) resetForm();

      setNotice("Đã xóa thành công.");
      await reloadItems();
    } catch (err) {
      showError(err);
    } finally {
      setBusy(false);
    }
  }

  return (
    <div className="pm-page">
      <h1>Quản lý {title}</h1>

      {loading && <p role="status">Đang tải dữ liệu...</p>}
      {error && <p className="pm-error" role="alert">{error}</p>}
      {notice && <p className="pm-notice" role="status">{notice}</p>}

      <section className="pm-panel">
        <h2>{editingId !== null ? "Chỉnh sửa" : "Thêm mới"}</h2>

        <form onSubmit={save}>
          <fieldset disabled={loading || busy}>
            <div className="pm-grid">
              <label>
                Tên {title}
                <input
                  id="catalog-name"
                  value={form.name}
                  onChange={(event) =>
                    setForm({ ...form, name: event.target.value })
                  }
                  required
                  maxLength={100}
                />
              </label>

              <label>
                Mô tả
                <textarea
                  value={form.description}
                  onChange={(event) =>
                    setForm({ ...form, description: event.target.value })
                  }
                  rows={3}
                  maxLength={255}
                />
              </label>
            </div>

            <div className="pm-actions" style={{ marginTop: 20 }}>
              <button type="submit">
                {busy ? "Đang xử lý..." : "Lưu"}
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
        <h2>Danh sách {title} ({items.length})</h2>

        <div className="pm-table-wrap">
          <table>
            <thead>
              <tr>
                <th>ID</th>
                <th>Tên</th>
                <th>Mô tả</th>
                <th>Thao tác</th>
              </tr>
            </thead>

            <tbody>
              {items.map((item) => (
                <tr key={item.id}>
                  <td>#{item.id}</td>
                  <td>{item.name}</td>
                  <td>{item.description || "—"}</td>
                  <td>
                    <div className="pm-actions">
                      <button
                        type="button"
                        disabled={busy}
                        onClick={() => edit(item)}
                      >
                        Sửa
                      </button>

                      <button
                        type="button"
                        className="pm-danger"
                        disabled={busy}
                        onClick={() => remove(item)}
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

        {!loading && items.length === 0 && <p>Chưa có dữ liệu.</p>}
      </section>
    </div>
  );
}