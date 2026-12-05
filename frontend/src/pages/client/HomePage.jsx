import { Link } from "react-router-dom";

export default function HomePage() {
  return (
    <section className="hero">
      <p>CỬA HÀNG ĐIỆN THOẠI ONLINE</p>

      <h1>Chào mừng đến với Hang Mobile</h1>

      <p>
        Khám phá điện thoại, xem thông tin sản phẩm
        và lựa chọn chiếc điện thoại phù hợp với bạn.
      </p>

      <Link to="/products" className="button">
        Xem điện thoại
      </Link>
    </section>
  );
}