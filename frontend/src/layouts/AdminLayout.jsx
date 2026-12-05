import { Link, NavLink, Outlet } from "react-router-dom";

export default function AdminLayout() {
  return (
    <div className="app-layout">
      <header className="site-header">
        <Link to="/admin" className="brand">
          Hang Mobile — Quản trị
        </Link>

        <Link to="/">Xem cửa hàng</Link>
      </header>

      <div className="admin-layout">
        <aside className="admin-sidebar">
          <NavLink to="/admin" end>
            Tổng quan
          </NavLink>
        </aside>

        <main className="admin-content">
          <Outlet />
        </main>
      </div>
    </div>
  );
}