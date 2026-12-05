import { orderApi } from "./api";

export const orderService = {
  getAll: async () => {
    const response = await orderApi.get("/orders");
    return response.data;
  },

  create: async (data) => {
    const response = await orderApi.post("/orders", data);
    return response.data;
  },

  updateStatus: async (id, status) => {
    const response = await orderApi.patch(`/orders/${id}/status`, {
      status,
    });
    return response.data;
  },
};