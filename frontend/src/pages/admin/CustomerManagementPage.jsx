import { useEffect, useState } from "react";
import { customerService } from "../../services/customerService";

const errorMessage = (error, fallback) => {
    const data = error.response?.data;
    return [data?.message, ...Object.values(data?.errors || {})].filter(Boolean).join(" — ") || fallback;
};
const customerFields = [
    { name: "fullName", label: "Họ tên", maxLength: 150, required: true },
    { name: "phone", label: "Số điện thoại", maxLength: 10, required: true, pattern: "0[0-9]{9}", type: "tel" },
    { name: "email", label: "Email", maxLength: 254, type: "email" },
];
const addressFields = [
    { name: "recipientName", label: "Tên người nhận", maxLength: 150, required: true },
    { name: "phone", label: "Điện thoại người nhận", maxLength: 10, required: true, pattern: "0[0-9]{9}", type: "tel" },
    { name: "addressLine", label: "Số nhà, tên đường", maxLength: 255, required: true },
    { name: "ward", label: "Phường / xã", maxLength: 100, required: true },
    { name: "province", label: "Tỉnh / thành phố", maxLength: 100, required: true },
];

function Fields({ fields, form, setForm }) {
    return <div className="pm-grid">{fields.map(({ name, label, ...options }) => <label key={name}>
        {label}<input {...options} name={name} value={form[name]} onChange={event => setForm(current => ({ ...current, [name]: event.target.value }))}
            title={options.pattern ? "Gồm 10 chữ số, bắt đầu bằng 0" : undefined} />
    </label>)}</div>;
}
function clean(form) {
    return Object.fromEntries(Object.entries(form).map(([key, value]) => [key, typeof value === "string" ? value.trim() : value]));
}

function CustomerEditor({ customer, onSaved, onCancel, onBusy }) {
    const [form, setForm] = useState({ fullName: customer?.fullName || "", phone: customer?.phone || "", email: customer?.email || "", active: customer?.active ?? true });
    const [busy, setBusy] = useState(false);
    const [error, setError] = useState("");
    async function save(event) {
        event.preventDefault(); if (busy) return;
        const data = clean(form);
        if (!data.fullName) { setError("Họ tên không được để trống."); return; }
        setBusy(true); onBusy(true); setError("");
        try {
            data.email = data.email || null;
            const saved = customer ? await customerService.update(customer.id, data) : await customerService.create(data);
            onSaved(saved);
        } catch (err) { setError(errorMessage(err, "Chưa xác nhận được kết quả lưu. Hãy tải lại danh sách trước khi thử lại.")); }
        finally { setBusy(false); onBusy(false); }
    }
    return <section className="pm-panel" aria-labelledby="customer-editor-title">
        <h2 id="customer-editor-title">{customer ? `Sửa khách hàng #${customer.id}` : "Thêm khách hàng"}</h2>
        {error && <p className="pm-error" role="alert">{error}</p>}
        <form onSubmit={save}><fieldset disabled={busy}>
            <Fields fields={customerFields} form={form} setForm={setForm} />
            <label className="pm-checkbox"><input type="checkbox" checked={form.active} onChange={event => setForm(current => ({ ...current, active: event.target.checked }))} />Đang hoạt động</label>
            <div className="pm-actions"><button type="submit">{busy ? "Đang lưu…" : "Lưu khách hàng"}</button><button type="button" className="pm-secondary" onClick={onCancel}>Hủy sửa</button></div>
        </fieldset></form>
    </section>;
}

function AddressEditor({ customer, address, onSaved, onCancel, onBusy }) {
    const [form, setForm] = useState({ recipientName: address?.recipientName || customer.fullName, phone: address?.phone || customer.phone,
        addressLine: address?.addressLine || "", ward: address?.ward || "", province: address?.province || "" });
    const [busy, setBusy] = useState(false);
    const [error, setError] = useState("");
    async function save(event) {
        event.preventDefault(); if (busy) return;
        const data = clean(form);
        if (addressFields.some(field => !data[field.name])) { setError("Vui lòng nhập đầy đủ địa chỉ và người nhận."); return; }
        setBusy(true); onBusy(true); setError("");
        try {
            if (address) await customerService.updateAddress(customer.id, address.id, data);
            else await customerService.createAddress(customer.id, data);
            onSaved();
        } catch (err) { setError(errorMessage(err, "Chưa xác nhận được kết quả lưu. Hãy tải lại địa chỉ trước khi thử lại.")); }
        finally { setBusy(false); onBusy(false); }
    }
    return <form className="cm-address-editor" onSubmit={save}>
        <h3>{address ? "Sửa địa chỉ" : "Thêm địa chỉ"}</h3>
        {error && <p className="pm-error" role="alert">{error}</p>}
        <fieldset disabled={busy}><Fields fields={addressFields} form={form} setForm={setForm} />
            <div className="pm-actions"><button type="submit">{busy ? "Đang lưu…" : "Lưu địa chỉ"}</button><button type="button" className="pm-secondary" onClick={onCancel}>Hủy sửa địa chỉ</button></div>
        </fieldset>
    </form>;
}

function CustomerDetail({ customerId, onClose, onBusy }) {
    const [detail, setDetail] = useState(null);
    const [addresses, setAddresses] = useState([]);
    const [loading, setLoading] = useState(true);
    const [busy, setBusy] = useState(false);
    const [error, setError] = useState("");
    const [notice, setNotice] = useState("");
    const [reload, setReload] = useState(0);
    const [editor, setEditor] = useState(undefined);
    useEffect(() => {
        const controller = new AbortController(); let cancelled = false;
        Promise.all([customerService.getById(customerId, controller.signal), customerService.getAddresses(customerId, controller.signal)])
            .then(([customer, items]) => {
                if (cancelled) return;
                if (!Array.isArray(items) || items.some(item => item.customerId !== customerId)) throw new Error("Sai dữ liệu địa chỉ");
                setDetail(customer); setAddresses(items);
            }).catch(err => { if (!cancelled) setError(errorMessage(err, "Không tải được thông tin khách hàng/địa chỉ. Kiểm tra Customer Service và thử lại.")); })
            .finally(() => { if (!cancelled) setLoading(false); });
        return () => { cancelled = true; controller.abort(); };
    }, [customerId, reload]);
    function refresh() { setError(""); setLoading(true); setEditor(undefined); setReload(value => value + 1); }
    function changeBusy(value) { setBusy(value); onBusy(value); }
    async function remove(address) {
        if (busy || !window.confirm(`Xóa địa chỉ của ${address.recipientName}? Thông tin người nhận trên đơn đã đặt vẫn được giữ nguyên.`)) return;
        changeBusy(true); setError(""); setNotice("");
        try { await customerService.removeAddress(customerId, address.id); setNotice("Đã xóa địa chỉ."); refresh(); }
        catch (err) { setError(errorMessage(err, "Chưa xác nhận được kết quả xóa. Hãy tải lại địa chỉ trước khi thử lại.")); }
        finally { changeBusy(false); }
    }
    return <section className="pm-panel" aria-labelledby="customer-detail-title">
        <div className="cm-heading"><h2 id="customer-detail-title">Khách hàng #{customerId} / Địa chỉ giao hàng</h2>
            <div className="pm-actions"><button type="button" className="pm-secondary" disabled={busy || loading} onClick={refresh}>Tải lại địa chỉ</button><button type="button" className="pm-secondary" disabled={busy} onClick={onClose}>Đóng chi tiết</button></div>
        </div>
        {loading && <p role="status">Đang tải chi tiết…</p>}
        {error && <p className="pm-error" role="alert">{error}</p>}
        {notice && <p className="pm-notice" role="status">{notice}</p>}
        {detail && <>
            <dl className="cm-detail"><div><dt>Họ tên</dt><dd>{detail.fullName}</dd></div><div><dt>Điện thoại</dt><dd>{detail.phone}</dd></div><div><dt>Email</dt><dd>{detail.email || "—"}</dd></div><div><dt>Trạng thái</dt><dd>{detail.active ? "Đang hoạt động" : "Ngừng hoạt động"}</dd></div></dl>
            {!detail.active && <p>Khách đã ngừng hoạt động. Bật lại trong phần sửa khách hàng trước khi thêm/sửa địa chỉ hoặc đặt đơn.</p>}
            <button type="button" disabled={busy || loading || !!error || !detail.active} onClick={() => { setNotice(""); setEditor(null); }}>Thêm địa chỉ</button>
            {editor !== undefined && !loading && <AddressEditor key={editor?.id || "new"} customer={detail} address={editor} onBusy={changeBusy}
                onSaved={() => { setNotice("Đã lưu địa chỉ."); refresh(); }} onCancel={() => setEditor(undefined)} />}
            <div className="pm-table-wrap"><table><thead><tr><th>Người nhận</th><th>Địa chỉ</th><th>Thao tác</th></tr></thead><tbody>
                {addresses.map(address => <tr key={address.id}><td><strong>{address.recipientName}</strong><br />{address.phone}</td><td>{address.addressLine}, {address.ward}, {address.province}</td><td><div className="pm-actions">
                    <button type="button" className="pm-secondary" disabled={busy || loading || !!error || !detail.active} onClick={() => { setNotice(""); setEditor(address); }}>Sửa địa chỉ #{address.id}</button>
                    <button type="button" className="pm-danger" disabled={busy || loading || !!error} onClick={() => remove(address)}>Xóa địa chỉ #{address.id}</button>
                </div></td></tr>)}
            </tbody></table></div>
            {!loading && !error && !addresses.length && <p>Khách hàng chưa có địa chỉ giao hàng.</p>}
        </>}
    </section>;
}

export default function CustomerManagementPage() {
    const [result, setResult] = useState({ content: [], totalPages: 0, totalElements: 0 });
    const [filters, setFilters] = useState({ q: "", active: "", page: 0 });
    const [search, setSearch] = useState("");
    const [loading, setLoading] = useState(true);
    const [busy, setBusy] = useState(false);
    const [error, setError] = useState("");
    const [notice, setNotice] = useState("");
    const [editor, setEditor] = useState(undefined);
    const [selectedId, setSelectedId] = useState(null);
    const [reload, setReload] = useState(0);
    useEffect(() => {
        const controller = new AbortController(); let cancelled = false;
        customerService.getPage({ ...filters, active: filters.active || undefined, size: 10 }, controller.signal)
            .then(data => { if (!cancelled) setResult(data); })
            .catch(err => { if (!cancelled) setError(errorMessage(err, "Không tải được khách hàng. Kiểm tra Customer Service và thử lại.")); })
            .finally(() => { if (!cancelled) setLoading(false); });
        return () => { cancelled = true; controller.abort(); };
    }, [filters, reload]);
    function refresh() { setError(""); setLoading(true); setReload(value => value + 1); }
    function filter(values) { setLoading(true); setError(""); setFilters(current => ({ ...current, ...values })); }
    function saved(customer) {
        setEditor(undefined); setSelectedId(null); setNotice(`Đã lưu khách hàng #${customer.id}.`);
        setFilters(current => ({ ...current, page: 0 })); refresh();
    }
    async function deactivate(customer) {
        if (busy || !window.confirm(`Ngừng hoạt động khách hàng ${customer.fullName}? Các đơn hàng đã đặt vẫn được giữ nguyên.`)) return;
        setBusy(true); setError(""); setNotice("");
        try { await customerService.deactivate(customer.id); setSelectedId(null); setNotice("Đã ngừng hoạt động khách hàng."); setFilters(current => ({ ...current, page: 0 })); refresh(); }
        catch (err) { setError(errorMessage(err, "Chưa xác nhận được kết quả cập nhật. Hãy tải lại danh sách trước khi thử lại.")); }
        finally { setBusy(false); }
    }
    return <div className="pm-page cm-page">
        <div className="cm-heading"><div><h1>Quản lý khách hàng</h1><p>Thông tin khách và địa chỉ giao hàng tại Hang Mobile.</p></div>
            <div className="pm-actions"><button type="button" disabled={busy} onClick={() => { setEditor(null); setSelectedId(null); setNotice(""); }}>Thêm khách hàng</button>
                <button type="button" className="pm-secondary" disabled={busy || loading} onClick={refresh}>Tải lại danh sách</button></div>
        </div>
        {error && <p className="pm-error" role="alert">{error}</p>}
        {notice && <p className="pm-notice" role="status">{notice}</p>}
        {editor !== undefined && <CustomerEditor key={editor?.id || "new"} customer={editor} onBusy={setBusy} onSaved={saved} onCancel={() => setEditor(undefined)} />}
        <section className="pm-panel" aria-labelledby="customer-list-title">
            <h2 id="customer-list-title">Danh sách khách hàng ({result.totalElements})</h2>
            <form className="cm-toolbar" onSubmit={event => { event.preventDefault(); filter({ q: search.trim(), page: 0 }); }}>
                <label>Tìm khách hàng<input type="search" maxLength={150} value={search} onChange={event => setSearch(event.target.value)} placeholder="Tên, điện thoại hoặc email" /></label>
                <button type="submit" disabled={busy || loading}>Tìm kiếm</button>
                <label>Trạng thái khách hàng<select value={filters.active} disabled={busy || loading} onChange={event => filter({ active: event.target.value, page: 0 })}>
                    <option value="">Tất cả trạng thái</option><option value="true">Đang hoạt động</option><option value="false">Ngừng hoạt động</option>
                </select></label>
            </form>
            {loading && <p role="status">Đang tải khách hàng…</p>}
            <div className="pm-table-wrap"><table><thead><tr><th>Khách hàng</th><th>Liên hệ</th><th>Trạng thái</th><th>Thao tác</th></tr></thead><tbody>
                {result.content.map(customer => <tr key={customer.id}><td><strong>{customer.fullName}</strong><br />#{customer.id}</td><td>{customer.phone}<br />{customer.email || "—"}</td><td>{customer.active ? "Đang hoạt động" : "Ngừng hoạt động"}</td><td><div className="pm-actions">
                    <button type="button" className="pm-secondary" disabled={busy || loading || !!error} onClick={() => { setEditor(undefined); setSelectedId(customer.id); }}>Chi tiết / Địa chỉ #{customer.id}</button>
                    <button type="button" className="pm-secondary" disabled={busy || loading || !!error} onClick={() => { setSelectedId(null); setEditor(customer); setNotice(""); }}>Sửa khách #{customer.id}</button>
                    <button type="button" className="pm-danger" disabled={busy || loading || !!error || !customer.active} onClick={() => deactivate(customer)}>Ngừng hoạt động #{customer.id}</button>
                </div></td></tr>)}
            </tbody></table></div>
            {!loading && !error && !result.content.length && <p>Không có khách hàng phù hợp.</p>}
            <div className="pm-actions cm-pagination"><button type="button" className="pm-secondary" disabled={busy || loading || filters.page === 0} onClick={() => filter({ page: filters.page - 1 })}>Trang trước</button>
                <span>Trang {result.totalPages ? filters.page + 1 : 0} / {result.totalPages}</span>
                <button type="button" className="pm-secondary" disabled={busy || loading || filters.page + 1 >= result.totalPages} onClick={() => filter({ page: filters.page + 1 })}>Trang sau</button>
            </div>
        </section>
        {selectedId !== null && <CustomerDetail key={`${selectedId}-${reload}`} customerId={selectedId} onBusy={setBusy} onClose={() => setSelectedId(null)} />}
    </div>;
}
