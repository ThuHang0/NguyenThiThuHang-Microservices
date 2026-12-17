import axios from "axios";

export const productApi = axios.create({
  baseURL: import.meta.env.VITE_PRODUCT_API_URL,
  timeout: 10000,
});

export const orderApi = axios.create({
  baseURL: import.meta.env.VITE_ORDER_API_URL,
  timeout: 10000,
});
export const inventoryApi = axios.create({
  baseURL: import.meta.env.VITE_INVENTORY_API_URL || "http://localhost:8084/api",
  timeout: 10000,
});
