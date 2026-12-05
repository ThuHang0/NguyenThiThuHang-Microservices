import { useEffect, useState } from "react";

import { productService } from "../../services/productService";
export default function ProductListPage() {
  const [products, setProducts] = useState([]);
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState("");

  useEffect(() => {
    productService
      .getAll()
      .then(setProducts)
      .catch((err) => {
        setError(
          err.response?.data?.message ||
            "Không tải được sản phẩm. Hãy kiểm tra Product Service."
        );
      })
      .finally(() => setLoading(false));
  }, []);

  return (
    <section>

      <h2>Danh sách điện thoại</h2>

      {loading && <p>Đang tải sản phẩm...</p>}
      {error && <p role="alert">{error}</p>}

      {!loading && !error && products.length === 0 && (
        <p>Chưa có sản phẩm.</p>
      )}

      {products.map((product) => (
        <article key={product.id} className="product-card">
          <h3>{product.name}</h3>

          <p>
            Giá:{" "}
            {new Intl.NumberFormat("vi-VN", {
              style: "currency",
              currency: "VND",
            }).format(product.price)}
          </p>

          <p>Số lượng: {product.quantity}</p>
        </article>
      ))}
    </section>
  );
}
