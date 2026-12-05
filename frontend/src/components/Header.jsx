import { Link, NavLink } from "react-router-dom";

export default function Header() {
  return (
    <header className="site-header">
      <Link to="/" className="brand">
        Hang Mobile
      </Link>

      <nav aria-label="Điều hướng chính">
        <NavLink to="/" end>
          Trang chủ
        </NavLink>

        <NavLink to="/products">
          Điện thoại
        </NavLink>

        <NavLink to="/admin">
          Quản trị
        </NavLink>
      </nav>
    </header>
  );
}