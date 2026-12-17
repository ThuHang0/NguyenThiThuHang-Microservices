import { customerApi } from "./api";

export const customerService = {
  getPage: async (params, signal) => {
    const { data } = await customerApi.get("/customers", { params, signal });
    if (!Array.isArray(data.content) || !Number.isInteger(data.totalPages) || !Number.isInteger(data.totalElements))
      throw new Error("Dữ liệu khách hàng không hợp lệ");
    return data;
  },
  getById: async (id, signal) => (await customerApi.get(`/customers/${id}`, { signal })).data,
  create: async data => (await customerApi.post("/customers", data)).data,
  update: async (id, data) => (await customerApi.put(`/customers/${id}`, data)).data,
  deactivate: async id => { await customerApi.delete(`/customers/${id}`); },
  createAddress: async (id, data) => (await customerApi.post(`/customers/${id}/addresses`, data)).data,
  updateAddress: async (id, addressId, data) => (await customerApi.put(`/customers/${id}/addresses/${addressId}`, data)).data,
  removeAddress: async (id, addressId) => { await customerApi.delete(`/customers/${id}/addresses/${addressId}`); },
  getActiveCustomers: async (signal) => {
    const customers = [];
    let page = 0;
    let totalPages;
    do {
      const { data } = await customerApi.get("/customers", { params: { active: true, page, size: 100 }, signal });
      if (!Array.isArray(data.content) || !Number.isInteger(data.totalPages) || data.totalPages < 0) {
        throw new Error("Không đọc được danh sách khách hàng");
      }
      customers.push(...data.content.filter(customer => customer.active));
      totalPages = data.totalPages;
      page++;
    } while (page < totalPages);
    return customers;
  },
  getAddresses: async (customerId, signal) => (await customerApi.get(`/customers/${customerId}/addresses`, { signal })).data,
};
