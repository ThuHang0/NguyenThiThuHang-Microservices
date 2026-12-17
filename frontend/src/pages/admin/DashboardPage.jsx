import { useEffect, useMemo, useRef, useState } from "react";
import PaymentSummary from "../../components/PaymentSummary";
import { canCollectCod, isPaidCompleted, paymentLabels } from "../../services/paymentStatus";
import InventoryStatusBadge from "../../components/InventoryStatusBadge";
import { canRetryInventory, inventoryLabels } from "../../services/inventoryStatus";
import AdminIcon from "../../components/AdminIcon";
import { productService } from "../../services/productService";
import { orderService } from "../../services/orderService";

const STATUSES = {
    PENDING: { label: "Chờ xác nhận", color: "#faa828", tone: "orange" },
    CONFIRMED: { label: "Đã xác nhận", color: "#0068ff", tone: "blue" },
    SHIPPING: { label: "Đang giao", color: "#6356e4", tone: "indigo" },
    COMPLETED: { label: "Hoàn thành", color: "#03ca77", tone: "green" },
    CANCELLED: { label: "Đã hủy", color: "#e31748", tone: "red" },
};
const money = value => new Intl.NumberFormat("vi-VN", { style: "currency", currency: "VND", maximumFractionDigits: 0 }).format(Number(value) || 0);
const number = value => new Intl.NumberFormat("vi-VN").format(value);
const dayKey = date => new Intl.DateTimeFormat("en-CA", { year: "numeric", month: "2-digit", day: "2-digit", timeZone: "Asia/Bangkok" }).format(date);
const shortDate = date => date ? `${date.slice(8, 10)}/${date.slice(5, 7)}` : "—";
const fullDate = date => date ? `${shortDate(date)}/${date.slice(0, 4)}` : "—";
const amount = order => Number(order.totalAmount) || 0;

function StatusBadge({ status }) {
    const info = STATUSES[status] || { label: status || "Chưa rõ", tone: "gray" };
    return <span className={`ad-badge ad-badge-${info.tone}`}><span />{info.label}</span>;
}

function MetricCard({ icon, tone, title, value, note, loading }) {
    return <article className="ad-metric"><div className="ad-metric-top"><span>{title}</span><span className={`ad-metric-icon ad-tint-${tone}`}><AdminIcon name={icon} size={21} /></span></div><strong className={loading ? "ad-value-loading" : ""}>{loading ? "…" : value}</strong><p>{note}</p></article>;
}

function RevenueChart({ days, orders }) {
    const completed = orders.filter(isPaidCompleted);
    const values = days.map(day => completed.filter(order => order.completedAt?.slice(0, 10) === day).reduce((sum, order) => sum + amount(order), 0));
    const max = Math.max(...values, 1);
    const scale = 10 ** Math.floor(Math.log10(max));
    const ceiling = Math.ceil(max / scale) * scale;
    const width = 700, height = 218, left = 66, right = 18, top = 18, bottom = 32;
    const x = i => left + i * (width - left - right) / (days.length - 1);
    const y = value => height - bottom - value / ceiling * (height - top - bottom);
    const line = values.map((value, i) => `${i ? "L" : "M"} ${x(i)} ${y(value)}`).join(" ");
    const axisLabel = value => value >= 1000000000 ? `${Number((value / 1000000000).toFixed(1))} tỷ` : value >= 1000000 ? `${Number((value / 1000000).toFixed(1))} tr` : value >= 1000 ? `${Number((value / 1000).toFixed(1))} k` : number(value);

    if (!completed.length) return <div className="ad-chart-empty"><span className="ad-chart-empty-icon"><AdminIcon name="trend" size={30} /></span><strong>Doanh thu sẽ bắt đầu từ đây</strong><p>Chưa có đơn hoàn thành trong khoảng thời gian đã chọn.</p><div className="ad-chart-empty-line" /></div>;

    return <figure className="ad-chart-figure"><svg viewBox={`0 0 ${width} ${height}`} role="img" aria-label={`Giá trị đơn hoàn thành từ ${fullDate(days[0])} đến ${fullDate(days.at(-1))}: ${money(values.reduce((a, b) => a + b, 0))}`}>
        <defs><linearGradient id="admin-revenue-fill" x1="0" y1="0" x2="0" y2="1"><stop offset="0%" stopColor="#0068ff" stopOpacity="0.2" /><stop offset="100%" stopColor="#0068ff" stopOpacity="0.01" /></linearGradient></defs>
        {[0, 1, 2, 3, 4].map(tick => { const value = ceiling * tick / 4; return <g key={tick}><line x1={left} y1={y(value)} x2={width - right} y2={y(value)} stroke="#e9eef5" strokeDasharray="4 4" /><text x={left - 12} y={y(value) + 4} textAnchor="end" fill="#66798b" fontSize="12">{axisLabel(value)}</text></g>; })}
        <path d={`${line} L ${x(days.length - 1)} ${height - bottom} L ${left} ${height - bottom} Z`} fill="url(#admin-revenue-fill)" />
        <path d={line} fill="none" stroke="#0068ff" strokeWidth="2.5" strokeLinecap="round" strokeLinejoin="round" />
        {values.map((value, i) => <circle key={days[i]} cx={x(i)} cy={y(value)} r="4" fill="white" stroke="#0068ff" strokeWidth="2"><title>{fullDate(days[i])}: {money(value)}</title></circle>)}
        {days.map((day, i) => (i % Math.ceil(days.length / 6) === 0 || i === days.length - 1) && <text key={day} x={x(i)} y={height - 5} textAnchor="middle" fill="#66798b" fontSize="12">{shortDate(day)}</text>)}
    </svg><figcaption>Giá trị đơn hoàn thành, phân theo ngày hoàn thành, chỉ gồm COD đã thu đủ tiền. Đơn vị: VNĐ.</figcaption></figure>;
}

function OrderDetail({ order, onClose, onUpdated }) {
    const dialog = useRef(null);
    const [busy, setBusy] = useState(false);
    const [error, setError] = useState("");

    useEffect(() => {
        if (order && !dialog.current.open) {
            dialog.current.showModal();
        }

        if (!order && dialog.current.open) {
            dialog.current.close();
        }
    }, [order]);

    const [collection, setCollection] = useState({ orderId: null, amount: "" });
    const collectedAmount = collection.orderId === order?.id ? collection.amount : "";
    async function collectCod(event) {
        event.preventDefault();
        if (busy || !canCollectCod(order)) return;
        if (!window.confirm(`Xác nhận đã nhận đủ ${money(order.totalAmount)} tiền mặt cho đơn #${order.id}?`)) return;
        setBusy(true); setError("");
        try { onUpdated(await orderService.collectCod(order.id, collectedAmount)); }
        catch (err) { setError(err.response?.data?.message || "Chưa xác nhận được thu tiền. Hãy tải lại đơn trước khi thử lại."); }
        finally { setBusy(false); }
    }

    const nextStatuses = {
        PENDING: ["CONFIRMED", "CANCELLED"],
        CONFIRMED: ["SHIPPING", "CANCELLED"],
        SHIPPING: ["COMPLETED"],
        COMPLETED: [],
        CANCELLED: [],
    };

    async function retryInventory() {
        if (busy || !order) return;
        setBusy(true); setError("");
        try { onUpdated(await orderService.retryInventory(order.id)); }
        catch (err) { setError(err.response?.data?.message || "Chưa gửi được yêu cầu kho. Hãy tải lại trước khi thử lại."); }
        finally { setBusy(false); }
    }

    async function changeStatus(status) {
        if (busy || !order) return;

        const confirmed = window.confirm(
            `Chuyển đơn #${order.id} sang "${STATUSES[status].label}"?`
        );

        if (!confirmed) return;

        setBusy(true);
        setError("");

        try {
            const updated = await orderService.updateStatus(order.id, status);
            onUpdated(updated);
        } catch (err) {
            setError(
                err.response?.data?.message ||
                "Chưa nhận được xác nhận. Hãy đóng chi tiết và làm mới danh sách trước khi thử lại."
            );
        } finally {
            setBusy(false);
        }
    }

    return (
        <dialog
            ref={dialog}
            className="ad-order-dialog"
            aria-labelledby="order-detail-title"
            onCancel={(event) => {
                if (busy) {
                    event.preventDefault();
                } else {
                    onClose();
                }
            }}
            onClose={() => {
                setError("");
                onClose();
            }}
        >
            {order && (
                <>
                    <header className="ad-dialog-header">
                        <div>
                            <span className="ad-eyebrow">CHI TIẾT ĐƠN HÀNG</span>
                            <h2 id="order-detail-title">
                                Đơn hàng #{String(order.id).padStart(4, "0")}
                            </h2>
                        </div>

                        <button
                            type="button"
                            className="ad-icon-button"
                            disabled={busy}
                            onClick={onClose}
                            aria-label="Đóng chi tiết đơn hàng"
                        >
                            <AdminIcon name="close" />
                        </button>
                    </header>

                    <div className="ad-dialog-meta">
                        <StatusBadge status={order.status} />
                        <InventoryStatusBadge status={order.inventoryStatus} error={order.inventoryError} />
                        <span>
                            {fullDate(order.createdAt)} · {order.createdAt?.slice(11, 16)}
                        </span>
                    </div>

                    {order.inventoryError && <p className="ad-status-error" role="alert">{order.inventoryError}</p>}
                    {["RESERVED", "RELEASE_PENDING"].includes(order.inventoryStatus) && <p role="status">Đang chờ Inventory phản hồi. Trạng thái tự cập nhật.</p>}
                    <dl className="ad-customer-detail">
                        <div>
                            <dt>Người nhận</dt>
                            <dd>{order.customerName}</dd>
                        </div>
                        {order.customerId != null && <div>
                            <dt>Mã khách / địa chỉ</dt>
                            <dd>#{order.customerId} / #{order.addressId}</dd>
                        </div>}
                        <div>
                            <dt>Số điện thoại</dt>
                            <dd>{order.phone}</dd>
                        </div>
                        <div className="ad-detail-wide">
                            <dt>Địa chỉ giao hàng</dt>
                            <dd>{order.address}</dd>
                        </div>
                        {order.note && (
                            <div className="ad-detail-wide">
                                <dt>Ghi chú</dt>
                                <dd>{order.note}</dd>
                            </div>
                        )}
                    </dl>

                    <div className="ad-table-scroll">
                        <table className="ad-table">
                            <thead>
                                <tr>
                                    <th>Sản phẩm</th>
                                    <th>Số lượng</th>
                                    <th className="ad-align-right">Thành tiền</th>
                                </tr>
                            </thead>
                            <tbody>
                                {(order.items || []).map((item, index) => (
                                    <tr key={item.id || index}>
                                        <td>
                                            <strong>{item.productName}</strong>
                                            <small>{money(item.unitPrice)} / sản phẩm</small>
                                        </td>
                                        <td>{item.quantity}</td>
                                        <td className="ad-align-right">
                                            {money(Number(item.unitPrice) * item.quantity)}
                                        </td>
                                    </tr>
                                ))}
                            </tbody>
                        </table>
                    </div>

                    <div className="ad-dialog-total">
                        <span>Tổng giá trị đơn hàng</span>
                        <strong>{money(order.totalAmount)}</strong>
                    </div>

                    <section className="ad-status-actions">
                        <h3>Thanh toán COD</h3>
                        <PaymentSummary order={order} />
                        {canCollectCod(order) && <form className="cod-form" onSubmit={collectCod}>
                            <label>Số tiền đã thu (VNĐ)
                                <input type="number" inputMode="decimal" required min="0.01" max="9999999999999.99" step="0.01" value={collectedAmount}
                                    disabled={busy} onChange={event => setCollection({ orderId: order.id, amount: event.target.value })} />
                            </label>
                            <button className="ad-outline-button" type="submit" disabled={busy || !collectedAmount}>Xác nhận đã thu COD</button>
                            <p>Chỉ ghi nhận sau khi thực tế nhận đủ {money(order.totalAmount)}.</p>
                        </form>}
                        {order.status === "SHIPPING" && order.paymentStatus !== "PAID" && <p>Thu đủ tiền COD trước khi hoàn thành đơn.</p>}
                    </section>
                    <section className="ad-status-actions">
                        <h3>Cập nhật trạng thái</h3>

                        {error && <p className="ad-status-error" role="alert">{error}</p>}

                        <div>
                            {(nextStatuses[order.status] || []).map((status) => (
                                <button
                                    key={status}
                                    type="button"
                                    className="ad-outline-button"
                                    disabled={busy || (["SHIPPING", "COMPLETED"].includes(status) && order.inventoryStatus !== "DEDUCTED") || (status === "COMPLETED" && order.paymentStatus !== "PAID")}
                                    onClick={() => changeStatus(status)}
                                >
                                    {STATUSES[status].label}
                                </button>
                            ))}
                        </div>

                        {canRetryInventory(order) && <button type="button" className="ad-outline-button" disabled={busy} onClick={retryInventory}>Gửi lại yêu cầu kho</button>}
                        {order.status === "CONFIRMED" && order.inventoryStatus !== "DEDUCTED" && <p>Chỉ giao hàng sau khi trừ kho thành công.</p>}
                        {busy && <p role="status">Đang cập nhật...</p>}

                        {["COMPLETED", "CANCELLED"].includes(order.status) && (
                            <p>Đơn hàng đã kết thúc, không thể đổi trạng thái.</p>
                        )}
                    </section>
                </>
            )}
        </dialog>
    );
}

export default function DashboardPage() {
    const [snapshot, setSnapshot] = useState({ products: null, orders: null, errors: [], loading: true, updatedAt: null });
    const [refreshKey, setRefreshKey] = useState(0);
    const [period, setPeriod] = useState(7);
    const [orderSearch, setOrderSearch] = useState("");
    const [orderStatus, setOrderStatus] = useState("");
    const [showAllOrders, setShowAllOrders] = useState(false);
    const [productSearch, setProductSearch] = useState("");
    const [stockFilter, setStockFilter] = useState("");
    const [showAllProducts, setShowAllProducts] = useState(false);
    const [selectedOrder, setSelectedOrder] = useState(null);

    useEffect(() => {
        let cancelled = false;
        Promise.allSettled([productService.getAll(), orderService.getAll()]).then(results => {
            if (cancelled) return;
            const errors = [];
            const read = (result, label) => {
                if (result.status === "fulfilled" && Array.isArray(result.value)) return result.value;
                errors.push(`Không tải được ${label}. ${result.reason?.response?.data?.message || "Vui lòng kiểm tra kết nối và thử lại."}`);
                return null;
            };
            const products = read(results[0], "sản phẩm");
            const orders = read(results[1], "đơn hàng");
            setSnapshot({ products, orders, errors, loading: false, updatedAt: new Date() });
        });
        return () => { cancelled = true; };
    }, [refreshKey]);

    useEffect(() => {
        let cancelled = false, timer;
        async function poll() {
            try {
                const orders = await orderService.getAll();
                if (cancelled || !Array.isArray(orders)) return;
                setSnapshot(current => ({ ...current, orders, updatedAt: new Date() }));
                setSelectedOrder(current => current ? orders.find(order => order.id === current.id) || current : null);
            } catch { /* Giữ dữ liệu gần nhất; nút Làm mới hiển thị lỗi kết nối. */ }
            if (!cancelled) timer = setTimeout(poll, 5000);
        }
        timer = setTimeout(poll, 5000);
        return () => { cancelled = true; clearTimeout(timer); };
    }, []);

    const refresh = () => {
        setSnapshot(previous => ({ ...previous, loading: true }));
        setRefreshKey(previous => previous + 1);
    };
    const today = dayKey(new Date());
    const days = useMemo(() => Array.from({ length: period }, (_, i) => dayKey(new Date(new Date(`${today}T12:00:00+07:00`).getTime() - (period - 1 - i) * 86400000))), [today, period]);
    const products = snapshot.products || [];
    const orders = snapshot.orders || [];
    const periodOrders = orders.filter(order => { const date = order.createdAt?.slice(0, 10); return date >= days[0] && date <= today; });
    const settledOrders = orders.filter(order => isPaidCompleted(order) && order.completedAt.slice(0, 10) >= days[0] && order.completedAt.slice(0, 10) <= today);
    const revenue = settledOrders.reduce((sum, order) => sum + Number(order.paidAmount), 0);
    const pendingOrders = periodOrders.filter(order => order.status === "PENDING");
    const activeProducts = products.filter(product => product.active);
    const lowStock = activeProducts.filter(product => Number(product.quantity) <= 5);
    const inStock = activeProducts.reduce((sum, product) => sum + Number(product.quantity || 0), 0);
    const outOfStock = activeProducts.filter(product => Number(product.quantity) === 0).length;
    const statusCounts = Object.entries(STATUSES).map(([key, info]) => ({ key, ...info, count: periodOrders.filter(order => order.status === key).length }));
    const otherCount = periodOrders.filter(order => !STATUSES[order.status]).length;
    if (otherCount) statusCounts.push({ key: "OTHER", label: "Khác", color: "#99a5b2", tone: "gray", count: otherCount });
    let sweep = 0;
    const donutStops = statusCounts.filter(status => status.count).map(status => { const start = sweep; sweep += status.count / periodOrders.length * 100; return `${status.color} ${start}% ${sweep}%`; }).join(", ");

    const filteredOrders = periodOrders.filter(order => (!orderStatus || order.status === orderStatus) && `${order.id} ${order.customerName} ${order.phone}`.toLocaleLowerCase("vi").includes(orderSearch.toLocaleLowerCase("vi"))).sort((a, b) => String(b.createdAt).localeCompare(String(a.createdAt)) || Number(b.id) - Number(a.id));
    const filteredProducts = products.filter(product => product.name.toLocaleLowerCase("vi").includes(productSearch.toLocaleLowerCase("vi")) && (stockFilter === "low" ? product.active && Number(product.quantity) <= 5 : stockFilter === "out" ? product.active && Number(product.quantity) === 0 : stockFilter === "active" ? product.active : true)).sort((a, b) => Number(b.id) - Number(a.id));

    function exportOrders() {
        const cell = value => { const text = String(value ?? ""); return `"${(/^[=+@\-\t\r]/.test(text) ? "'" + text : text).replaceAll('"', '""')}"`; };
        const rows = [["Mã đơn", "Khách hàng", "Ngày tạo", "Trạng thái", "Xử lý kho", "Thanh toán", "Tổng tiền (VNĐ)"], ...filteredOrders.map(order => [order.id, order.customerName, order.createdAt, STATUSES[order.status]?.label || order.status, inventoryLabels[order.inventoryStatus] || inventoryLabels.UNKNOWN, paymentLabels[order.paymentStatus] || paymentLabels.UNKNOWN, order.totalAmount])];
        const blob = new Blob(["\uFEFF" + rows.map(row => row.map(cell).join(",")).join("\r\n")], { type: "text/csv;charset=utf-8;" });
        const url = URL.createObjectURL(blob);
        const link = document.createElement("a"); link.href = url; link.download = `hang-mobile-don-hang-${today}.csv`; link.click();
        setTimeout(() => URL.revokeObjectURL(url), 1000);
    }

    const orderValue = value => snapshot.orders === null ? "—" : value;
    const productValue = value => snapshot.products === null ? "—" : value;

    return <div className="ad-dashboard" id="overview">
        <div className="ad-page-heading"><div><div className="ad-page-eyebrow"><span />TỔNG QUAN KINH DOANH</div><h1>Một ngày mới, nhiều kết nối mới.</h1><p>Cùng Hang Mobile theo dõi nhịp kinh doanh của cửa hàng.</p></div><div className="ad-heading-actions"><label className="ad-select-wrap ad-period-select"><AdminIcon name="calendar" size={18} /><select aria-label="Khoảng thời gian thống kê" value={period} onChange={event => setPeriod(Number(event.target.value))}><option value={7}>7 ngày qua</option><option value={30}>30 ngày qua</option></select><AdminIcon name="chevron" size={16} /></label><button className="ad-refresh-button" onClick={refresh} disabled={snapshot.loading} aria-label="Làm mới dữ liệu"><AdminIcon name="refresh" size={18} className={snapshot.loading ? "ad-spinning" : ""} /></button></div></div>

        {snapshot.errors.length > 0 && <div className="ad-error" role="alert"><AdminIcon name="info" /><div>{snapshot.errors.map(error => <p key={error}>{error}</p>)}</div><button onClick={refresh} disabled={snapshot.loading}>Thử lại</button></div>}

        <section className="ad-hero" aria-labelledby="admin-hero-title"><div className="ad-hero-copy"><span className="ad-hero-tag"><span />HANG MOBILE BUSINESS</span><h2 id="admin-hero-title">Cửa hàng trong tầm tay.<br />Kinh doanh thêm dễ dàng.</h2><p>Từ chiếc điện thoại đầu tiên đến mỗi đơn hàng mới,<br className="ad-desktop-break" /> mọi thông tin bạn cần đều ở đây.</p><a className="ad-hero-button" href="#orders"><AdminIcon name="bag" size={18} />Theo dõi đơn hàng</a></div><div className="ad-hero-visual" aria-hidden="true"><div className="ad-hero-orbit ad-orbit-one" /><div className="ad-hero-orbit ad-orbit-two" /><div className="ad-floating-tile ad-float-bag"><AdminIcon name="bag" size={25} /></div><div className="ad-hero-phone"><div className="ad-phone-island" /><div className="ad-phone-orb" /><div className="ad-phone-orb ad-phone-orb-two" /><span className="ad-phone-brand">hangmobile.</span><div className="ad-phone-home" /></div><div className="ad-hero-receipt"><span className="ad-receipt-icon"><AdminIcon name="store" size={20} /></span><div><small>ĐIỆN THOẠI ĐANG BÁN</small><strong>{snapshot.loading ? "…" : productValue(number(activeProducts.length))}<span> sản phẩm</span></strong></div><span className="ad-receipt-check"><AdminIcon name="check" size={15} /></span></div><div className="ad-floating-tile ad-float-check"><AdminIcon name="check" size={22} /></div><span className="ad-hero-spark ad-spark-one" /><span className="ad-hero-spark ad-spark-two" /></div></section>

        <section className="ad-metrics" aria-label="Chỉ số cửa hàng" aria-busy={snapshot.loading}>
            <MetricCard icon="money" tone="blue" title="Doanh thu COD" value={orderValue(money(revenue))} note={`${number(settledOrders.length)} đơn hoàn thành đã thu tiền trong ${period} ngày`} loading={snapshot.loading} />
            <MetricCard icon="bag" tone="indigo" title="Tổng đơn hàng" value={orderValue(number(periodOrders.length))} note={`Từ ${shortDate(days[0])} đến ${shortDate(today)}`} loading={snapshot.loading} />
            <MetricCard icon="clock" tone="orange" title="Đơn chờ xác nhận" value={orderValue(number(pendingOrders.length))} note={`Trong khoảng ${period} ngày đã chọn`} loading={snapshot.loading} />
            <MetricCard icon="phone" tone="green" title="Điện thoại đang bán" value={productValue(number(activeProducts.length))} note={snapshot.products === null ? "Chưa tải được danh sách sản phẩm" : `${number(inStock)} sản phẩm còn trong kho`} loading={snapshot.loading} />
        </section>

        <div className="ad-analytics-grid">
            <section className="ad-panel ad-revenue-panel"><div className="ad-panel-heading"><div><h2>Nhịp kinh doanh</h2><p>Giá trị đơn hàng đã hoàn thành</p></div><span className="ad-chart-key"><span />Giá trị đơn</span></div><div className="ad-revenue-summary"><strong>{snapshot.loading ? "…" : orderValue(money(revenue))}</strong><span>{period} ngày qua</span></div>{snapshot.loading ? <div className="ad-chart-empty"><p>Đang tổng hợp dữ liệu…</p></div> : snapshot.orders === null ? <div className="ad-chart-empty"><p>Chưa thể hiển thị biểu đồ đơn hàng.</p></div> : <RevenueChart days={days} orders={settledOrders} />}</section>
            <section className="ad-panel ad-status-panel"><div className="ad-panel-heading"><div><h2>Trạng thái đơn hàng</h2><p>Mỗi đơn hàng, một hành trình</p></div><span className="ad-panel-heading-icon"><AdminIcon name="bag" size={19} /></span></div><div className="ad-donut-layout"><div className="ad-donut" style={{ background: donutStops ? `conic-gradient(${donutStops})` : "#edf2f8" }} role="img" aria-label={snapshot.orders === null ? "Chưa tải được trạng thái đơn hàng" : statusCounts.map(status => `${status.label}: ${status.count}`).join(", ")}><div><strong>{snapshot.loading ? "…" : orderValue(number(periodOrders.length))}</strong><span>đơn hàng</span></div></div><div className="ad-status-legend">{statusCounts.map(status => <div key={status.key}><span className="ad-legend-label"><i style={{ background: status.color }} />{status.label}</span><strong>{snapshot.loading ? "…" : orderValue(number(status.count))}</strong></div>)}</div></div></section>
        </div>

        <section className="ad-panel ad-orders-panel" id="orders"><div className="ad-panel-heading"><div><h2>Đơn hàng gần đây <span className="ad-count-chip">{orderValue(filteredOrders.length)}</span></h2><p>Theo dõi và xem chi tiết từng đơn hàng của cửa hàng.</p></div><button className="ad-outline-button" onClick={exportOrders} disabled={snapshot.loading || !filteredOrders.length}><AdminIcon name="download" size={17} />Xuất danh sách</button></div><div className="ad-table-toolbar"><label className="ad-search"><AdminIcon name="search" size={18} /><input type="search" value={orderSearch} onChange={event => setOrderSearch(event.target.value)} placeholder="Tìm mã đơn, tên hoặc số điện thoại…" aria-label="Tìm kiếm đơn hàng" /></label><label className="ad-select-wrap"><select value={orderStatus} onChange={event => setOrderStatus(event.target.value)} aria-label="Lọc trạng thái đơn hàng"><option value="">Tất cả trạng thái</option>{Object.entries(STATUSES).map(([key, info]) => <option key={key} value={key}>{info.label}</option>)}</select><AdminIcon name="chevron" size={16} /></label></div><div className="ad-table-scroll"><table className="ad-table"><thead><tr><th>Mã đơn hàng</th><th>Khách hàng</th><th>Ngày đặt</th><th>Trạng thái</th><th>Xử lý kho</th><th>Thanh toán</th><th className="ad-align-right">Giá trị đơn</th><th><span className="ad-sr-only">Chi tiết</span></th></tr></thead><tbody>{(showAllOrders ? filteredOrders : filteredOrders.slice(0, 5)).map(order => <tr key={order.id}><td><button className="ad-order-id" onClick={() => setSelectedOrder(order)}>#{String(order.id).padStart(4, "0")}</button></td><td><div className="ad-customer-cell"><span className="ad-customer-avatar">{order.customerName?.trim().split(/\s+/).at(-1)?.slice(0, 1).toUpperCase() || "K"}</span><div><strong>{order.customerName}</strong><small>{order.phone}</small></div></div></td><td><span>{fullDate(order.createdAt)}</span><small>{order.createdAt?.slice(11, 16)}</small></td><td><StatusBadge status={order.status} /></td><td><InventoryStatusBadge status={order.inventoryStatus} error={order.inventoryError} /></td><td>{paymentLabels[order.paymentStatus] || paymentLabels.UNKNOWN}</td><td className="ad-align-right"><strong>{money(order.totalAmount)}</strong></td><td><button className="ad-icon-button" onClick={() => setSelectedOrder(order)} aria-label={`Xem đơn hàng ${order.id}`}><AdminIcon name="eye" size={18} /></button></td></tr>)}{!filteredOrders.length && <tr><td colSpan="8"><div className="ad-empty-state"><span><AdminIcon name="bag" size={27} /></span><strong>{snapshot.loading ? "Đang tải đơn hàng…" : snapshot.orders === null ? "Chưa tải được đơn hàng" : "Chưa có đơn hàng phù hợp"}</strong><p>{snapshot.orders === null ? "Chọn Làm mới dữ liệu để thử lại." : "Các đơn hàng trong khoảng thời gian đã chọn sẽ xuất hiện tại đây."}</p></div></td></tr>}</tbody></table></div><div className="ad-table-footer"><span>Hiển thị {Math.min(filteredOrders.length, showAllOrders ? filteredOrders.length : 5)} / {filteredOrders.length} đơn hàng</span>{filteredOrders.length > 5 && <button className="ad-text-button" onClick={() => setShowAllOrders(!showAllOrders)}>{showAllOrders ? "Thu gọn danh sách" : "Xem tất cả đơn hàng"}</button>}</div></section>

        <div className="ad-catalog-grid"><section className="ad-panel ad-catalog-panel" id="catalog"><div className="ad-panel-heading"><div><h2>Điện thoại tại cửa hàng</h2><p>Danh sách sản phẩm và số lượng hiện có.</p></div><span className="ad-panel-heading-icon"><AdminIcon name="phone" size={20} /></span></div><div className="ad-table-toolbar"><label className="ad-search"><AdminIcon name="search" size={18} /><input type="search" placeholder="Tìm tên điện thoại…" aria-label="Tìm kiếm điện thoại" value={productSearch} onChange={event => setProductSearch(event.target.value)} /></label><label className="ad-select-wrap"><select aria-label="Lọc tồn kho" value={stockFilter} onChange={event => setStockFilter(event.target.value)}><option value="">Tất cả sản phẩm</option><option value="active">Đang kinh doanh</option><option value="low">Tồn kho thấp (≤ 5)</option><option value="out">Đã hết hàng</option></select><AdminIcon name="chevron" size={16} /></label></div><div className="ad-table-scroll"><table className="ad-table"><thead><tr><th>Sản phẩm</th><th className="ad-align-right">Giá bán</th><th className="ad-align-right">Tồn kho</th><th>Trạng thái</th></tr></thead><tbody>{(showAllProducts ? filteredProducts : filteredProducts.slice(0, 5)).map((product, i) => <tr key={product.id}><td><div className="ad-product-cell"><span className={`ad-product-thumb ad-product-thumb-${i % 3}`}><AdminIcon name="phone" size={28} /></span><div><strong>{product.name}</strong><small>Mã sản phẩm #{String(product.id).padStart(3, "0")}</small></div></div></td><td className="ad-align-right"><strong>{money(product.price)}</strong></td><td className={`ad-align-right ${product.active && product.quantity <= 5 ? "ad-low-stock-text" : ""}`}>{number(product.quantity)}</td><td><span className={`ad-product-state ${!product.active ? "is-hidden" : product.quantity === 0 ? "is-out" : ""}`}>{!product.active ? "Ngừng bán" : product.quantity === 0 ? "Hết hàng" : "Đang bán"}</span></td></tr>)}{!filteredProducts.length && <tr><td colSpan="4"><div className="ad-empty-state"><span><AdminIcon name="phone" size={27} /></span><strong>{snapshot.loading ? "Đang tải sản phẩm…" : snapshot.products === null ? "Chưa tải được sản phẩm" : "Chưa có sản phẩm phù hợp"}</strong><p>Danh sách sẽ cập nhật khi bạn làm mới dữ liệu.</p></div></td></tr>}</tbody></table></div><div className="ad-table-footer"><span>{filteredProducts.length} sản phẩm</span>{filteredProducts.length > 5 && <button className="ad-text-button" onClick={() => setShowAllProducts(!showAllProducts)}>{showAllProducts ? "Thu gọn" : "Xem tất cả sản phẩm"}</button>}</div></section>

            <aside className="ad-inventory-column" id="inventory"><section className="ad-panel ad-inventory-panel"><div className="ad-panel-heading"><div><h2>Góc nhìn kho hàng</h2><p>Nắm rõ hàng hóa mỗi ngày</p></div><span className="ad-tint-blue ad-metric-icon"><AdminIcon name="box" size={21} /></span></div><div className="ad-stock-total"><strong>{snapshot.loading ? "…" : productValue(number(inStock))}</strong><span>điện thoại còn trong kho</span></div><div className="ad-stock-line"><span><i className="ad-stock-dot ad-dot-green" />Sản phẩm đang bán</span><strong>{productValue(activeProducts.length)}</strong></div><div className="ad-stock-line"><span><i className="ad-stock-dot ad-dot-orange" />Tồn kho thấp</span><strong>{productValue(lowStock.length)}</strong></div><div className="ad-stock-line"><span><i className="ad-stock-dot ad-dot-red" />Đã hết hàng</span><strong>{productValue(outOfStock)}</strong></div><div className={`ad-stock-notice ${lowStock.length ? "needs-attention" : ""}`}><AdminIcon name={lowStock.length ? "info" : "check"} size={19} /><p>{snapshot.products === null ? "Chưa thể đánh giá tồn kho. Hãy tải lại dữ liệu." : lowStock.length ? `${lowStock.length} sản phẩm có tồn kho từ 5 trở xuống. Hãy kiểm tra để chủ động nhập hàng.` : "Không có sản phẩm đang bán nào dưới ngưỡng tồn kho 5."}</p></div><a className="ad-inventory-link" href="#catalog" onClick={() => { setStockFilter("low"); setProductSearch(""); }}>Kiểm tra tồn kho thấp<AdminIcon name="search" size={16} /></a></section><div className="ad-data-note"><AdminIcon name="refresh" size={16} /><p>{snapshot.loading ? "Đang cập nhật dữ liệu cửa hàng…" : `Cập nhật lúc ${snapshot.updatedAt?.toLocaleTimeString("vi-VN", { hour: "2-digit", minute: "2-digit", timeZone: "Asia/Bangkok" })}. Nhấn làm mới để xem số liệu mới nhất.`}</p></div></aside>
        </div>
        <OrderDetail
            order={selectedOrder}
            onClose={() => setSelectedOrder(null)}
            onUpdated={(updated) => {
                setSelectedOrder((current) =>
                    current?.id === updated.id
                        ? { ...current, ...updated }
                        : current
                );

                setSnapshot((current) => ({
                    ...current,
                    orders: current.orders?.map((order) =>
                        order.id === updated.id
                            ? { ...order, ...updated }
                            : order
                    ) ?? null,
                    updatedAt: new Date(),
                }));
            }}
        />
    </div>;
}
