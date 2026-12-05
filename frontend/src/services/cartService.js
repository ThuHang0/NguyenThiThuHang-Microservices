const KEY = "hang-mobile-cart";
export function readCart() {
  try {
    const items = JSON.parse(sessionStorage.getItem(KEY) || "[]");
    if (!Array.isArray(items)) return [];
    const seen = new Set();
    return items.filter(item => {
      if (!item || !Number.isSafeInteger(item.productId) || item.productId < 1 || !Number.isInteger(item.quantity) || item.quantity < 1 || item.quantity > 1000 || seen.has(item.productId)) return false;
      seen.add(item.productId);
      return true;
    }).slice(0, 100).map(({ productId, quantity }) => ({ productId, quantity }));
  } catch { return []; }
}
export function saveCart(items) {
  try { sessionStorage.setItem(KEY, JSON.stringify(items)); }
  catch { /* Giỏ hàng vẫn dùng được khi trình duyệt chặn lưu phiên. */ }
}
