import { Fragment, useCallback, useEffect, useMemo, useState } from 'react';
import { Link } from 'react-router-dom';
import { useAuth } from '../context/AuthContext';
import { listProducts } from '../services/productApi';
import { createSale, listSales } from '../services/saleApi';

const PAYMENT_METHODS = [
  { value: 'CASH', label: 'Cash' },
  { value: 'CARD', label: 'Card' },
  { value: 'UPI', label: 'UPI' },
  { value: 'BANK_TRANSFER', label: 'Bank Transfer' },
];

function formatMoney(value) {
  const num = Number(value);
  return Number.isFinite(num) ? `$${num.toFixed(2)}` : '—';
}

function formatDateTime(iso) {
  if (!iso) {
    return '—';
  }
  return new Date(iso).toLocaleString(undefined, {
    year: 'numeric',
    month: 'short',
    day: 'numeric',
    hour: '2-digit',
    minute: '2-digit',
  });
}

export default function SalesManagementPanel({ business, basePath }) {
  const { token } = useAuth();
  const isBakery = business.businessType === 'BAKERY';

  const [products, setProducts] = useState([]);
  const [sales, setSales] = useState([]);
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState('');
  const [notice, setNotice] = useState('');

  const [selectedProductId, setSelectedProductId] = useState('');
  const [itemQty, setItemQty] = useState('1');
  const [cartItems, setCartItems] = useState([]);
  const [customerName, setCustomerName] = useState('');
  const [paymentMethod, setPaymentMethod] = useState('CASH');
  const [notes, setNotes] = useState('');
  const [billError, setBillError] = useState('');
  const [submitting, setSubmitting] = useState(false);

  const [expandedSaleId, setExpandedSaleId] = useState(null);

  const loadSalesWorkspace = useCallback(async () => {
    setLoading(true);
    setError('');
    try {
      const [activeProducts, previousSales] = await Promise.all([
        listProducts(token, business.id, { active: true }),
        listSales(token, business.id),
      ]);
      setProducts(activeProducts);
      setSales(previousSales);
    } catch (err) {
      setError(err.message);
    } finally {
      setLoading(false);
    }
  }, [token, business.id]);

  useEffect(() => {
    setCartItems([]);
    setSelectedProductId('');
    setItemQty('1');
    setCustomerName('');
    setPaymentMethod('CASH');
    setNotes('');
    setBillError('');
    setNotice('');
    setExpandedSaleId(null);
    loadSalesWorkspace();
  }, [business.id, loadSalesWorkspace]);

  const productById = useMemo(() => {
    const map = new Map();
    for (const p of products) {
      map.set(p.id, p);
    }
    return map;
  }, [products]);

  const cartLines = useMemo(() => {
    return cartItems.map((entry) => {
      const product = productById.get(entry.productId);
      const unitPrice = product ? Number(product.sellingPrice) : 0;
      const availableStock = product ? Number(product.stockQuantity) : 0;
      return {
        ...entry,
        product,
        unitPrice,
        availableStock,
        lineTotal: unitPrice * entry.quantity,
      };
    });
  }, [cartItems, productById]);

  const finalBillTotal = useMemo(() => {
    return cartLines.reduce((sum, line) => sum + line.lineTotal, 0);
  }, [cartLines]);

  const totalRevenue = useMemo(() => {
    return sales.reduce((sum, s) => sum + Number(s.totalAmount || 0), 0);
  }, [sales]);

  function handleAddToBill(e) {
    e.preventDefault();
    setBillError('');
    setNotice('');

    const productId = Number(selectedProductId);
    if (!productId) {
      setBillError('Please select a product.');
      return;
    }

    const product = productById.get(productId);
    if (!product) {
      setBillError('Selected product is not available.');
      return;
    }

    const qty = Number(itemQty);
    if (!Number.isInteger(qty) || qty < 1) {
      setBillError('Quantity must be a whole number of at least 1.');
      return;
    }

    const existing = cartItems.find((item) => item.productId === productId);
    const nextQty = (existing ? existing.quantity : 0) + qty;
    if (nextQty > product.stockQuantity) {
      setBillError(
        `Cannot add ${qty} ${product.unit} of "${product.name}". Available stock: ${product.stockQuantity}.`
      );
      return;
    }

    setCartItems((prev) => {
      if (existing) {
        return prev.map((item) =>
          item.productId === productId ? { ...item, quantity: nextQty } : item
        );
      }
      return [...prev, { productId, quantity: qty }];
    });
    setSelectedProductId('');
    setItemQty('1');
  }

  function handleUpdateLineQty(productId, rawValue) {
    setBillError('');
    const qty = Number(rawValue);
    if (!Number.isInteger(qty) || qty < 1) {
      return;
    }
    const product = productById.get(productId);
    if (product && qty > product.stockQuantity) {
      setBillError(
        `Requested quantity (${qty}) for "${product.name}" exceeds available stock (${product.stockQuantity}).`
      );
      return;
    }
    setCartItems((prev) =>
      prev.map((item) => (item.productId === productId ? { ...item, quantity: qty } : item))
    );
  }

  function handleRemoveLine(productId) {
    setBillError('');
    setCartItems((prev) => prev.filter((item) => item.productId !== productId));
  }

  async function handleSaveSale() {
    setBillError('');
    setNotice('');

    if (cartItems.length === 0) {
      setBillError('Add at least one product to create a sale.');
      return;
    }

    for (const line of cartLines) {
      if (!line.product) {
        setBillError('One or more selected products are no longer active.');
        return;
      }
      if (line.quantity > line.availableStock) {
        setBillError(
          `Insufficient stock for "${line.product.name}": requested ${line.quantity}, available ${line.availableStock}.`
        );
        return;
      }
    }

    setSubmitting(true);
    try {
      const savedSale = await createSale(token, business.id, {
        customerName: customerName.trim() || null,
        paymentMethod,
        notes: notes.trim() || null,
        items: cartItems.map((item) => ({
          productId: item.productId,
          quantity: item.quantity,
        })),
      });

      setCartItems([]);
      setCustomerName('');
      setNotes('');
      setPaymentMethod('CASH');
      setExpandedSaleId(savedSale.id);
      setNotice(
        `Sale #${savedSale.id} recorded (${formatMoney(savedSale.totalAmount)}) and inventory updated.`
      );
      await loadSalesWorkspace();
    } catch (err) {
      setBillError(err.message);
      await loadSalesWorkspace();
    } finally {
      setSubmitting(false);
    }
  }

  return (
    <section className="sales-workspace">
      <div className="section-header-row">
        <div>
          <h2 className="section-title">
            {isBakery ? 'Bakery Sales & Billing' : 'Stationery Sales & Billing'}
          </h2>
          <p className="subtitle">
            Select active products, enter quantities, calculate bills, and record transactional sales with automatic inventory deduction.
          </p>
        </div>
        <div className="header-actions">
          <Link to={`${basePath}/products`} className="btn btn-outline">
            Manage Products &amp; Stock
          </Link>
          <button
            type="button"
            className="btn btn-outline"
            onClick={loadSalesWorkspace}
            disabled={loading}
          >
            {loading ? 'Refreshing...' : 'Refresh'}
          </button>
        </div>
      </div>

      {notice && <div className="alert alert-success">{notice}</div>}
      {error && <div className="alert alert-error">{error}</div>}

      <div className="stats-bar product-stats">
        <div className="stat-pill">
          <span className="stat-label">Completed Sales</span>
          <strong>{sales.length}</strong>
        </div>
        <div className="stat-pill">
          <span className="stat-label">Total Revenue</span>
          <strong>{formatMoney(totalRevenue)}</strong>
        </div>
        <div className="stat-pill">
          <span className="stat-label">Sellable Active Products</span>
          <strong>{products.filter((p) => p.stockQuantity > 0).length}</strong>
        </div>
      </div>

      <section className="card">
        <div className="card-header">
          <h3 className="card-title">Create New Sale</h3>
          <span className="badge badge-ok">Transactional POS</span>
        </div>

        {billError && <div className="alert alert-error">{billError}</div>}

        {products.length === 0 ? (
          <div className="empty-state compact-empty">
            <p className="subtitle">
              No active products found for {business.name}. Add products with stock first.
            </p>
            <Link to={`${basePath}/products`} className="btn">
              Go to Product Management
            </Link>
          </div>
        ) : (
          <>
            <form onSubmit={handleAddToBill} className="sale-picker-row">
              <label className="field sale-picker-select">
                <span>Select Product</span>
                <select
                  value={selectedProductId}
                  onChange={(e) => setSelectedProductId(e.target.value)}
                >
                  <option value="">Choose an active product...</option>
                  {products.map((product) => (
                    <option
                      key={product.id}
                      value={product.id}
                      disabled={product.stockQuantity <= 0}
                    >
                      {product.name} — {formatMoney(product.sellingPrice)} / {product.unit} (
                      {product.stockQuantity > 0
                        ? `${product.stockQuantity} in stock`
                        : 'Out of stock'}
                      )
                    </option>
                  ))}
                </select>
              </label>

              <label className="field sale-picker-qty">
                <span>Quantity</span>
                <input
                  type="number"
                  min="1"
                  max={
                    selectedProductId && productById.get(Number(selectedProductId))
                      ? Math.max(1, productById.get(Number(selectedProductId)).stockQuantity)
                      : undefined
                  }
                  value={itemQty}
                  onChange={(e) => setItemQty(e.target.value)}
                />
              </label>

              <div className="sale-picker-btn">
                <button type="submit" className="btn">
                  + Add Item
                </button>
              </div>
            </form>

            {cartLines.length > 0 && (
              <div className="bill-section">
                <div className="table-wrap">
                  <table className="data-table">
                    <thead>
                      <tr>
                        <th>Product</th>
                        <th>Unit Price</th>
                        <th>Available</th>
                        <th>Quantity</th>
                        <th>Item Total</th>
                        <th>Action</th>
                      </tr>
                    </thead>
                    <tbody>
                      {cartLines.map((line) => (
                        <tr key={line.productId}>
                          <td>
                            <div className="table-primary-text">
                              {line.product?.name || `Product #${line.productId}`}
                            </div>
                            <div className="table-sub-text">
                              {line.product?.category} · {line.product?.unit}
                            </div>
                          </td>
                          <td>{formatMoney(line.unitPrice)}</td>
                          <td>{line.availableStock}</td>
                          <td>
                            <input
                              type="number"
                              className="qty-inline-input"
                              min="1"
                              max={Math.max(1, line.availableStock)}
                              value={line.quantity}
                              onChange={(e) =>
                                handleUpdateLineQty(line.productId, e.target.value)
                              }
                            />
                          </td>
                          <td className="table-primary-text">{formatMoney(line.lineTotal)}</td>
                          <td>
                            <button
                              type="button"
                              className="btn btn-outline btn-outline-danger"
                              onClick={() => handleRemoveLine(line.productId)}
                            >
                              Remove
                            </button>
                          </td>
                        </tr>
                      ))}
                    </tbody>
                  </table>
                </div>

                <div className="form-row bill-meta-row">
                  <label className="field">
                    <span>Customer Name (Optional)</span>
                    <input
                      type="text"
                      maxLength={120}
                      value={customerName}
                      onChange={(e) => setCustomerName(e.target.value)}
                      placeholder="Walk-in customer or company name"
                    />
                  </label>

                  <label className="field">
                    <span>Payment Method</span>
                    <select
                      value={paymentMethod}
                      onChange={(e) => setPaymentMethod(e.target.value)}
                    >
                      {PAYMENT_METHODS.map((m) => (
                        <option key={m.value} value={m.value}>
                          {m.label}
                        </option>
                      ))}
                    </select>
                  </label>
                </div>

                <label className="field">
                  <span>Notes (Optional)</span>
                  <input
                    type="text"
                    maxLength={500}
                    value={notes}
                    onChange={(e) => setNotes(e.target.value)}
                    placeholder="Order notes or receipt reference"
                  />
                </label>

                <div className="bill-footer">
                  <div>
                    <span className="summary-label">Final Bill Total</span>
                    <div className="bill-total-amount">{formatMoney(finalBillTotal)}</div>
                  </div>
                  <button
                    type="button"
                    className="btn"
                    disabled={submitting}
                    onClick={handleSaveSale}
                  >
                    {submitting ? 'Saving Sale...' : 'Complete & Save Sale'}
                  </button>
                </div>
              </div>
            )}
          </>
        )}
      </section>

      <section className="card">
        <div className="card-header">
          <h3 className="card-title">Previous Sales</h3>
          <span className="badge badge-muted">{sales.length} Records</span>
        </div>

        {loading && sales.length === 0 ? (
          <p className="meta">Loading sales history...</p>
        ) : sales.length === 0 ? (
          <p className="meta">No sales recorded for {business.name} yet.</p>
        ) : (
          <div className="table-wrap">
            <table className="data-table">
              <thead>
                <tr>
                  <th>Sale #</th>
                  <th>Date &amp; Time</th>
                  <th>Customer</th>
                  <th>Payment</th>
                  <th>Items</th>
                  <th>Final Bill</th>
                  <th>Receipt</th>
                </tr>
              </thead>
              <tbody>
                {sales.map((sale) => {
                  const isExpanded = expandedSaleId === sale.id;
                  return (
                    <Fragment key={sale.id}>
                      <tr>
                        <td className="table-primary-text">#{sale.id}</td>
                        <td>{formatDateTime(sale.soldAt)}</td>
                        <td>{sale.customerName || 'Walk-in Customer'}</td>
                        <td>
                          <span className="badge badge-muted">{sale.paymentMethod}</span>
                        </td>
                        <td>
                          {sale.items.length} item{sale.items.length === 1 ? '' : 's'}
                        </td>
                        <td className="table-primary-text">{formatMoney(sale.totalAmount)}</td>
                        <td>
                          <button
                            type="button"
                            className="btn btn-outline"
                            onClick={() =>
                              setExpandedSaleId(isExpanded ? null : sale.id)
                            }
                          >
                            {isExpanded ? 'Hide Items' : 'View Items'}
                          </button>
                        </td>
                      </tr>
                      {isExpanded && (
                        <tr key={`receipt-${sale.id}`} className="receipt-row">
                          <td colSpan={7}>
                            <div className="receipt-box">
                              <div className="receipt-header">
                                <strong>Sale #{sale.id} Line Items</strong>
                                {sale.notes && (
                                  <span className="table-sub-text">Notes: {sale.notes}</span>
                                )}
                              </div>
                              <table className="data-table receipt-subtable">
                                <thead>
                                  <tr>
                                    <th>Product</th>
                                    <th>Sale Price (at time of sale)</th>
                                    <th>Quantity</th>
                                    <th>Item Total</th>
                                  </tr>
                                </thead>
                                <tbody>
                                  {sale.items.map((item) => (
                                    <tr key={item.id}>
                                      <td>
                                        {item.productName} ({item.unit})
                                      </td>
                                      <td>{formatMoney(item.unitPrice)}</td>
                                      <td>{item.quantity}</td>
                                      <td className="table-primary-text">
                                        {formatMoney(item.lineTotal)}
                                      </td>
                                    </tr>
                                  ))}
                                </tbody>
                              </table>
                            </div>
                          </td>
                        </tr>
                      )}
                    </Fragment>
                  );
                })}
              </tbody>
            </table>
          </div>
        )}
      </section>
    </section>
  );
}
