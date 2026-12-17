import { orderApi } from "./api";

export const orderService = {
  collectCod: async (id, amount) => (await orderApi.post(`/orders/${id}/payment/cod`, { amount })).data,
  getById: async id => (await orderApi.get(`/orders/${id}`)).data,
  retryInventory: async id => (await orderApi.post(`/orders/${id}/inventory/retry`)).data,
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