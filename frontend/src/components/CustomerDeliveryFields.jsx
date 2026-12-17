import { useEffect, useState } from "react";
import { customerService } from "../services/customerService";

export default function CustomerDeliveryFields({ disabled, onChange }) {
  const [customers, setCustomers] = useState([]);
  const [customerId, setCustomerId] = useState("");
  const [addresses, setAddresses] = useState([]);
  const [addressId, setAddressId] = useState("");
  const [loading, setLoading] = useState(true);
  const [addressLoading, setAddressLoading] = useState(false);
  const [error, setError] = useState("");
  const [addressError, setAddressError] = useState("");
  const [reload, setReload] = useState(0);

  useEffect(() => {
    const controller = new AbortController();
    let cancelled = false;
    customerService.getActiveCustomers(controller.signal).then(data => {
      if (!cancelled) setCustomers(data);
    }).catch(() => {
      if (!cancelled) setError("Không tải được khách hàng. Vui lòng thử lại.");
    }).finally(() => { if (!cancelled) setLoading(false); });
    return () => { cancelled = true; controller.abort(); };
  }, [reload]);

  useEffect(() => {
    const controller = new AbortController();
    let cancelled = false;
    if (!customerId) return () => controller.abort();
    customerService.getAddresses(customerId, controller.signal).then(data => {
      if (!cancelled) {
        if (!Array.isArray(data)) throw new Error("Invalid addresses");
        setAddresses(data.filter(address => address.customerId === Number(customerId)));
      }
    }).catch(() => {
      if (!cancelled) setAddressError("Không tải được địa chỉ giao hàng. Vui lòng tải lại thông tin khách hàng.");
    }).finally(() => { if (!cancelled) setAddressLoading(false); });
    return () => { cancelled = true; controller.abort(); };
  }, [customerId]);

  const selectedAddress = addresses.find(address => String(address.id) === addressId && address.customerId === Number(customerId));
  function chooseCustomer(event) {
    onChange(null); setCustomerId(event.target.value); setAddressId(""); setAddresses([]);
    setAddressError(""); setAddressLoading(Boolean(event.target.value));
  }
  function reloadCustomers() {
    onChange(null); setLoading(true); setError(""); setCustomers([]); setCustomerId("");
    setAddresses([]); setAddressId(""); setAddressError(""); setAddressLoading(false);
    setReload(value => value + 1);
  }
  function chooseAddress(event) {
    const id = event.target.value;
    setAddressId(id);
    const address = addresses.find(item => String(item.id) === id && item.customerId === Number(customerId));
    onChange(address ? { customerId: Number(customerId), addressId: address.id } : null);
  }
  return <fieldset disabled={disabled}>
    <label>Khách hàng
      <select name="customerId" value={customerId} onChange={chooseCustomer} required disabled={disabled || loading || !!error}>
        <option value="">Chọn khách hàng</option>
        {customers.map(customer => <option key={customer.id} value={customer.id}>{customer.fullName} — {customer.phone}</option>)}
      </select>
    </label>
    {loading && <p className="shop-muted" role="status">Đang tải khách hàng...</p>}
    {error && <p className="shop-alert" role="alert">{error}</p>}
    {!loading && !error && !customers.length && <p className="shop-muted">Chưa có khách hàng đang hoạt động để chọn. Vui lòng bổ sung thông tin khách hàng trước khi đặt hàng.</p>}
    <button type="button" className="shop-text-button" disabled={disabled || loading} onClick={reloadCustomers}>Tải lại thông tin khách hàng</button>
    <label>Địa chỉ giao hàng
      <select name="addressId" value={addressId} onChange={chooseAddress} required disabled={disabled || !customerId || addressLoading || !addresses.length}>
        <option value="">Chọn địa chỉ của khách hàng</option>
        {addresses.map(address => <option key={address.id} value={address.id}>{address.recipientName} — {address.addressLine}, {address.ward}, {address.province}</option>)}
      </select>
    </label>
    {addressLoading && <p className="shop-muted" role="status">Đang tải địa chỉ...</p>}
    {addressError && <p className="shop-alert" role="alert">{addressError}</p>}
    {customerId && !addressLoading && !addressError && !addresses.length && <p className="shop-muted">Khách hàng chưa có địa chỉ giao hàng. Vui lòng bổ sung địa chỉ trước khi đặt.</p>}
    {selectedAddress && <div className="shop-delivery-preview" aria-live="polite">
      <strong>Người nhận: {selectedAddress.recipientName}</strong>
      <span>Điện thoại: {selectedAddress.phone}</span>
      <span>{selectedAddress.addressLine}, {selectedAddress.ward}, {selectedAddress.province}</span>
    </div>}
  </fieldset>;
}
