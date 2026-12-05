import { Link, Route, Routes } from "react-router-dom";
import ProductManagementPage from "../pages/admin/ProductManagementPage";

import ClientLayout from "../layouts/ClientLayout";
import AdminLayout from "../layouts/AdminLayout";

import HomePage from "../pages/client/HomePage";
import ProductListPage from "../pages/client/ProductListPage";
import DashboardPage from "../pages/admin/DashboardPage";
import OrderSuccessPage from "../pages/client/OrderSuccessPage";

export default function AppRoutes() {
  return (
    <Routes>
      <Route path="/" element={<ClientLayout />}>
        <Route index element={<HomePage />} />
        <Route path="order-success" element={<OrderSuccessPage />} />

        <Route
          path="products"
          element={<ProductListPage />}
        />
      </Route>

        <Route path="/admin" element={<AdminLayout />}>
            <Route index element={<DashboardPage />} />
            <Route path="products" element={<ProductManagementPage />} />
        </Route>

      <Route
        path="*"
        element={
          <main className="container">
            <h1>Không tìm thấy trang</h1>
            <Link to="/">Về trang chủ</Link>
          </main>
        }
      />
    </Routes>
  );
}
