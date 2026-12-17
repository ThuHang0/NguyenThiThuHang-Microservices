import { customerApi } from "./api";

export const customerService = {
  getActiveCustomers: async (signal) => {
    const customers = [];
    let page = 0;
    let totalPages = 1;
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
