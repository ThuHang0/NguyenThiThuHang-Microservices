import { productApi } from "./api";

export const productImageService = {
  getAll: async () => {
    const response = await productApi.get("/product-images");
    return response.data;
  },

  create: async (data) => {
    const response = await productApi.post("/product-images", data);
    return response.data;
  },

  update: async (id, data) => {
    const response = await productApi.put(`/product-images/${id}`, data);
    return response.data;
  },

  remove: async (id) => {
    await productApi.delete(`/product-images/${id}`);
  },
};