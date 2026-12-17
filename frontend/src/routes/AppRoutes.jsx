import { Link, Route, Routes } from "react-router-dom";
import CustomerManagementPage from "../pages/admin/CustomerManagementPage";
import ProductManagementPage from "../pages/admin/ProductManagementPage";
import ProductImageManagementPage from "../pages/admin/ProductImageManagementPage";
import ClientLayout from "../layouts/ClientLayout";
import AdminLayout from "../layouts/AdminLayout";
import CatalogManagementPage from "../pages/admin/CatalogManagementPage";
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
                <Route path="orders/:id" element={<OrderSuccessPage />} />

                <Route
                    path="products"
                    element={<ProductListPage />}
                />
            </Route>

            <Route path="/admin" element={<AdminLayout />}>
                <Route index element={<DashboardPage />} />
                <Route path="products" element={<ProductManagementPage />} />
                <Route path="customers" element={<CustomerManagementPage />} />
                <Route
                    path="product-images"
                    element={<ProductImageManagementPage />}
                />
                <Route
                    path="categories"
                    element={
                        <CatalogManagementPage key="categories" type="categories" />
                    }
                />

                <Route
                    path="brands"
                    element={
                        <CatalogManagementPage key="brands" type="brands" />
                    }
                />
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
