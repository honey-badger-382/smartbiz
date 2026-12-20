import React, { useEffect, useState } from 'react';
import { useAuth } from '../context/AuthContext';
import { useLanguage } from '../context/LanguageContext';
import { listProducts } from '../services/productApi';
import { createPurchase, listPurchases } from '../services/operationsApi';

export default function PurchasesPanel({ business }) {
  const { token } = useAuth();
  const { t } = useLanguage();
  const [products, setProducts] = useState([]);
  const [purchases, setPurchases] = useState([]);
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState('');
  const [notice, setNotice] = useState('');

  const [productId, setProductId] = useState('');
  const [supplierName, setSupplierName] = useState('');
  const [quantity, setQuantity] = useState('');
  const [unitCost, setUnitCost] = useState('');
  const [purchaseDate, setPurchaseDate] = useState(new Date().toISOString().slice(0, 10));
  const [notes, setNotes] = useState('');
  const [submitting, setSubmitting] = useState(false);

  async function loadData() {
    setLoading(true);
    setError('');
    try {
      const [prodList, purList] = await Promise.all([
        listProducts(token, business.id, { active: true }),
        listPurchases(token, business.id),
      ]);
      setProducts(prodList || []);
      setPurchases(purList || []);
      if (prodList?.length && !productId) {
        setProductId(String(prodList[0].id));
      }
    } catch (err) {
      setError(err.message || 'Failed to load purchases');
    } finally {
      setLoading(false);
    }
  }

  useEffect(() => {
    loadData();
  }, [business.id]);

  async function handleSubmit(e) {
    e.preventDefault();
    setError('');
    setNotice('');
    if (!productId || Number(quantity) <= 0 || Number(unitCost) < 0) {
      setError('Select a product and enter valid positive quantity and cost.');
      return;
    }
    setSubmitting(true);
    try {
      await createPurchase(token, business.id, {
        productId: Number(productId),
        purchaseDate,
        quantity: Number(quantity),
        unitBuyingPrice: Number(unitCost),
        supplierNote: [supplierName.trim(), notes.trim()].filter(Boolean).join(' — ') || null,
      });
      setNotice('Purchase recorded and product stock updated.');
      setSupplierName('');
      setQuantity('');
      setUnitCost('');
      setNotes('');
      await loadData();
    } catch (err) {
      setError(err.message || 'Failed to record purchase');
    } finally {
      setSubmitting(false);
    }
  }

  return (
    <div className="panel-stack">
      <div className="card">
        <h2>{t('modules.purchases')} — Stock-In Entry</h2>
        <p className="muted">
          Record supplier purchases to automatically increment inventory stock and track cost outlays.
        </p>
        {error && <div className="alert alert-error">{error}</div>}
        {notice && <div className="alert alert-success">{notice}</div>}

        <form onSubmit={handleSubmit} className="form-grid-3">
          <label className="form-field">
            <span>Product *</span>
            <select value={productId} onChange={(e) => setProductId(e.target.value)} required>
              <option value="">Select product...</option>
              {products.map((p) => (
                <option key={p.id} value={p.id}>
                  {p.name} (Stock: {p.stockQuantity})
                </option>
              ))}
            </select>
          </label>

          <label className="form-field">
            <span>Supplier Name</span>
            <input
              type="text"
              value={supplierName}
              onChange={(e) => setSupplierName(e.target.value)}
              placeholder="e.g. Metro Wholesale"
            />
          </label>

          <label className="form-field">
            <span>Purchase Date *</span>
            <input
              type="date"
              required
              value={purchaseDate}
              onChange={(e) => setPurchaseDate(e.target.value)}
            />
          </label>

          <label className="form-field">
            <span>Quantity *</span>
            <input
              type="number"
              min="1"
              step="1"
              required
              value={quantity}
              onChange={(e) => setQuantity(e.target.value)}
            />
          </label>

          <label className="form-field">
            <span>Unit Cost (₹) *</span>
            <input
              type="number"
              min="0"
              step="0.01"
              required
              value={unitCost}
              onChange={(e) => setUnitCost(e.target.value)}
            />
          </label>

          <label className="form-field">
            <span>Notes</span>
            <input
              type="text"
              value={notes}
              onChange={(e) => setNotes(e.target.value)}
              placeholder="Invoice ref / batch note"
            />
          </label>

          <div className="form-span-3">
            <button type="submit" className="btn btn-primary" disabled={submitting}>
              {submitting ? t('common.loading') : 'Record Purchase'}
            </button>
          </div>
        </form>
      </div>

      <div className="card">
        <h3>Purchase History</h3>
        {loading ? (
          <p className="muted">{t('common.loading')}</p>
        ) : purchases.length === 0 ? (
          <p className="muted">No purchases recorded yet.</p>
        ) : (
          <div className="table-scroll">
            <table className="data-table">
              <thead>
                <tr>
                  <th>Date</th>
                  <th>Product</th>
                  <th>Supplier / Note</th>
                  <th>Qty</th>
                  <th>Unit Buying Price</th>
                  <th>Total</th>
                </tr>
              </thead>
              <tbody>
                {purchases.map((pur) => (
                  <tr key={pur.id}>
                    <td>{pur.purchaseDate}</td>
                    <td>{pur.productName || `#${pur.productId}`}</td>
                    <td>{pur.supplierNote || '—'}</td>
                    <td>{pur.quantity}</td>
                    <td>₹{Number(pur.unitBuyingPrice || 0).toFixed(2)}</td>
                    <td>₹{Number(pur.totalCost || 0).toFixed(2)}</td>
                  </tr>
                ))}
              </tbody>
            </table>
          </div>
        )}
      </div>
    </div>
  );
}
