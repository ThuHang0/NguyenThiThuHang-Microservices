import { useEffect, useState } from "react";
import { Link, Outlet, useLocation } from "react-router-dom";
import { getCurrentUser } from "../services/authService";
import AdminIcon from "../components/AdminIcon";
import "../assets/admin.css";

const navigation = [
    { hash: "overview", icon: "grid", label: "Tổng quan" },
    { hash: "orders", icon: "bag", label: "Đơn hàng" },
    { hash: "catalog", icon: "phone", label: "Sản phẩm" },
    { hash: "inventory", icon: "box", label: "Tồn kho" },
];

export default function AdminLayout() {
    const currentUser = getCurrentUser();
    const [menuOpen, setMenuOpen] = useState(false);
    const { hash, pathname } = useLocation();
    const active = pathname.startsWith("/admin/products")
        ? "catalog"
        : pathname === "/admin"
            ? hash.slice(1) || "overview"
            : "";
    useEffect(() => {
        const previousTitle = document.title;
        document.title = "Quản trị cửa hàng | Hang Mobile";
        return () => { document.title = previousTitle; };
    }, []);
    useEffect(() => {
        if (hash) document.getElementById(hash.slice(1))?.scrollIntoView({ block: "start" });
    }, [hash]);
    const today = new Intl.DateTimeFormat("vi-VN", {
        day: "2-digit", month: "2-digit", year: "numeric", timeZone: "Asia/Bangkok",
    }).format(new Date());

    return (
        <div className="ad-shell">
            <a className="ad-skip" href="#admin-main">Đến nội dung chính</a>
            <aside className={`ad-sidebar ${menuOpen ? "is-open" : ""}`} id="admin-navigation">
                <button className="ad-icon-button ad-sidebar-close" aria-label="Đóng menu" onClick={() => setMenuOpen(false)}><AdminIcon name="close" /></button>
                <Link to="/admin" className="ad-brand" onClick={() => setMenuOpen(false)} aria-label="Hang Mobile, tổng quan quản trị">
                    <span className="ad-brand-symbol"><AdminIcon name="phone" size={25} /></span>
                    <span>hang<span className="ad-brand-blue">mobile</span><span className="ad-brand-dot">.</span><small>QUẢN TRỊ CỬA HÀNG</small></span>
                </Link>

                <div className="ad-workspace-card">
                    <span className="ad-store-icon"><AdminIcon name="store" size={23} /></span>
                    <div><strong>Hang Mobile</strong><span>Cửa hàng điện thoại</span></div>
                    <span className="ad-workspace-check"><AdminIcon name="check" size={13} /></span>
                </div>

                <p className="ad-nav-caption">QUẢN LÝ CỬA HÀNG</p>
                <nav className="ad-navigation" aria-label="Điều hướng quản trị">
                    {navigation.map(item => (
                        <Link key={item.hash} to={
                            item.hash === "catalog"
                                ? "/admin/products"
                                : `/admin#${item.hash}`
                        } className={active === item.hash ? "is-active" : ""} aria-current={active === item.hash ? "location" : undefined} onClick={() => setMenuOpen(false)}>
                            <AdminIcon name={item.icon} /><span>{item.label}</span>
                        </Link>
                    ))}
                    <Link to="/admin/customers" className={pathname === "/admin/customers" ? "is-active" : ""} onClick={() => setMenuOpen(false)}>
                        <AdminIcon name="users" /><span>Khách hàng</span>
                    </Link>
                    <Link
                        to="/admin/categories"
                        className={pathname === "/admin/categories" ? "is-active" : ""}
                    >
                        <AdminIcon name="grid" />
                        <span>Danh mục</span>
                    </Link>

                    <Link
                        to="/admin/brands"
                        className={pathname === "/admin/brands" ? "is-active" : ""}
                    >
                        <AdminIcon name="store" />
                        <span>Thương hiệu</span>
                    </Link>

                    <Link
                        to="/admin/product-images"
                        className={pathname === "/admin/product-images" ? "is-active" : ""}
                        onClick={() => setMenuOpen(false)}
                    >
                        <AdminIcon name="phone" />
                        <span>Ảnh sản phẩm</span>
                    </Link>

                </nav>

                <div className="ad-sidebar-bottom">
                    <div className="ad-channel-card"><span className="ad-channel-mark"><AdminIcon name="store" size={22} /></span><strong>Cửa hàng của bạn</strong><p>Khám phá trải nghiệm mua sắm trên Hang Mobile.</p><Link to="/products">Xem cửa hàng <AdminIcon name="eye" size={17} /></Link></div>
                    <div className="ad-workspace-footer"><span className="ad-avatar">QT</span><div><strong>{currentUser.fullName}</strong><span>{currentUser.username} · {currentUser.role} · Giả lập</span></div></div>
                </div>
            </aside>

            <div className="ad-main-column">
                <header className="ad-topbar">
                    <div className="ad-topbar-left">
                        <button className="ad-icon-button ad-mobile-menu" aria-label={menuOpen ? "Đóng menu" : "Mở menu"} aria-controls="admin-navigation" aria-expanded={menuOpen} onClick={() => setMenuOpen(!menuOpen)}><AdminIcon name={menuOpen ? "close" : "menu"} /></button>
                        <span className="ad-topbar-label">Không gian làm việc</span><span className="ad-breadcrumb-divider">/</span><strong>Hang Mobile</strong>
                    </div>
                    <div className="ad-topbar-right"><span className="ad-today"><AdminIcon name="calendar" size={17} />{today}</span><span className="ad-topbar-separator" /><Link to="/" className="ad-store-link"><AdminIcon name="store" size={18} /><span>Xem cửa hàng</span></Link></div>
                </header>
                <main id="admin-main" className="ad-main"><Outlet /></main>
                <footer className="ad-footer"><span>© {new Date().getFullYear()} Hang Mobile</span><span>Mỗi ngày một kết nối tốt hơn.</span></footer>
            </div>
        </div>
    );
}
