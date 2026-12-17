import { productApi, inventoryApi } from "./api";

function withStock(product, stock) {
  return { ...product, quantity: stock?.active ? stock.available : 0,
    onHand: stock?.onHand ?? 0, reserved: stock?.reserved ?? 0, stockMissing: !stock };
}
async function readStock(id) {
  try { return (await inventoryApi.get(`/stock-items/${id}`)).data; }
  catch (error) { if (error.response?.status === 404) return null; throw error; }
}
async function saveStock(product, quantity) {
  const current = await readStock(product.id);
  const data = { onHand: quantity, active: current?.active ?? true };
  if (current) await inventoryApi.put(`/stock-items/${product.id}`, data);
  else await inventoryApi.post("/stock-items", { productId: product.id, ...data });
}
function partialSave(error, id) {
  error.savedProductId = id;
  error.userMessage = `Sản phẩm #${id} đã lưu nhưng kho chưa cập nhật. Giữ nguyên biểu mẫu và nhấn Lưu để thử lại.`;
  return error;
}
export const productService = {
  getAll: async () => {
    const products = (await productApi.get("/products")).data;
    const stocks = new Map();
    for (let start = 0; start < products.length; start += 100) {
      const ids = products.slice(start, start + 100).map(p => p.id).join(",");
      const page = (await inventoryApi.get("/stock-items", { params: { productIds: ids, size: 100 } })).data;
      page.content.forEach(stock => stocks.set(stock.productId, stock));
    }
    return products.map(product => withStock(product, stocks.get(product.id)));
  },
  getById: async (id) => withStock((await productApi.get(`/products/${id}`)).data, await readStock(id)),
  create: async (data) => {
    const product = (await productApi.post("/products", { ...data, quantity: 0 })).data;
    try { await saveStock(product, data.quantity); } catch (error) { throw partialSave(error, product.id); }
    return product;
  },
  update: async (id, data) => {
    const { stockQuantityChanged, ...catalog } = data;
    const product = (await productApi.put(`/products/${id}`, { ...catalog, quantity: 0 })).data;
    // Sửa giá/tên không ghi đè tồn đã thay đổi vì các đơn đang được xử lý.
    if (stockQuantityChanged) {
      try { await saveStock(product, data.quantity); } catch (error) { throw partialSave(error, id); }
    }
    return product;
  },
  remove: async (id) => {
    const stock = await readStock(id);
    if (stock && (stock.onHand > 0 || stock.reserved > 0)) {
      throw new Error("Sản phẩm còn tồn kho; hãy ngừng kinh doanh thay vì xóa.");
    }
    await productApi.delete(`/products/${id}`);
    if (stock) await inventoryApi.delete(`/stock-items/${id}`);
  },
  getCategories: async () => (await productApi.get("/categories")).data,
  getBrands: async () => (await productApi.get("/brands")).data,
};
