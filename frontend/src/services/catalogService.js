import { productApi } from "./api";

function createService(path) {
  return {
    getAll: async () => {
      const response = await productApi.get(path);
      return response.data;
    },

    create: async (data) => {
      const response = await productApi.post(path, data);
      return response.data;
    },

    update: async (id, data) => {
      const response = await productApi.put(`${path}/${id}`, data);
      return response.data;
    },

    remove: async (id) => {
      await productApi.delete(`${path}/${id}`);
    },
  };
}

export const categoryService = createService("/categories");
export const brandService = createService("/brands");