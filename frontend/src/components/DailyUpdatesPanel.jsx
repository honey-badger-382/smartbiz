import React, { useEffect, useState } from 'react';
import { useAuth } from '../context/AuthContext';
import { useLanguage } from '../context/LanguageContext';
import { listProducts } from '../services/productApi';
import { createDailyUpdate, listDailyUpdates } from '../services/operationsApi';

export default function DailyUpdatesPanel({ business, onSaved }) {
  const { token } = useAuth();
  const { t } = useLanguage();

  const [products, setProducts] = useState([]);
  const [entries, setEntries] = useState([]);
  const [entryDate, setEntryDate] = useState(new Date().toISOString().slice(0, 10));
  const [saleRows, setSaleRows] = useState([{ productId: '', quantitySold: 1, unitPrice: '' }]);
  const [expenseRows, setExpenseRows] = useState([{ category: 'UTILITIES', amount: '', description: '' }]);
  const [notes, setNotes] = useState('');
  const [loading, setLoading] = useState(true);
  const [submitting, setSubmitting] = useState(false);
  const [error, setError] = useState('');
  const [notice, setNotice] = useState('');

  async function loadData() {
    setLoading(true);
    setError('');
    try {
      const [prods, hist] = await Promise.all([
        listProducts(token, business.id, { active: true }),
        listDailyUpdates(token, business.id),
      ]);
      setProducts(prods || []);
      setEntries(hist || []);
      if (prods?.length && saleRows.length === 1 && !saleRows[0].productId) {
        setSaleRows([
          {
            productId: String(prods[0].id),
            quantitySold: 1,
            unitPrice: String(prods[0].sellingPrice || ''),
          },
        ]);
      }
    } catch (err) {
      setError(err.message || 'Failed to load daily updates');
    } finally {
      setLoading(false);
    }
  }

  useEffect(() => {
    loadData();
  }, [business.id]);

  function handleProductChange(index, nextProductId) {
    const prod = products.find((p) => String(p.id) === String(nextProductId));
    setSaleRows((prev) =>
      prev.map((row, idx) =>
        idx === index
          ? {
              ...row,
              productId: nextProductId,
              unitPrice: prod ? String(prod.sellingPrice || '') : row.unitPrice,
            }
          : row
      )
    );
  }

  function addSaleRow() {
    const first = products[0];
    setSaleRows((prev) => [
      ...prev,
      {
        productId: first ? String(first.id) : '',
        quantitySold: 1,
        unitPrice: first ? String(first.sellingPrice || '') : '',
      },
    ]);
  }

  function removeSaleRow(index) {
    setSaleRows((prev) => prev.filter((_, idx) => idx !== index));
  }

  function addExpenseRow() {
    setExpenseRows((prev) => [...prev, { category: 'OTHER', amount: '', description: '' }]);
  }

  function removeExpenseRow(index) {
    setExpenseRows((prev) => prev.filter((_, idx) => idx !== index));
  }

  async function handleSubmit(e) {
    e.preventDefault();
    setError('');
    setNotice('');

    const validSales = saleRows
      .filter((r) => r.productId && Number(r.quantitySold) > 0)
      .map((r) => ({
        productId: Number(r.productId),
        quantity: Number(r.quantitySold),
        unitPrice: r.unitPrice ? Number(r.unitPrice) : null,
      }));

    const validExpenses = expenseRows
      .filter((r) => Number(r.amount) > 0)
      .map((r) => ({
        category: r.category,
        amount: Number(r.amount),
        notes: r.description?.trim() || null,
      }));

    if (validSales.length === 0 && validExpenses.length === 0) {
      setError('Add at least one product sale or daily expense.');
      return;
    }

    setSubmitting(true);
    try {
      await createDailyUpdate(token, business.id, {
        entryDate,
        salesItems: validSales,
        expenses: validExpenses,
        notes: notes.trim() || null,
      });
      setNotice('Daily entry saved! Inventory, sales, and financial totals updated without duplication.');
      setNotes('');
      setExpenseRows([{ category: 'UTILITIES', amount: '', description: '' }]);
      await loadData();
      if (onSaved) onSaved();
    } catch (err) {
      setError(err.message || 'Failed to save daily update');
    } finally {
      setSubmitting(false);
    }
  }

  return (
    <div className="panel-stack">
      <div className="card">
        <h2>{t('modules.dailyUpdates')}</h2>
        <p className="muted">
          Record today&apos;s products sold and daily expenses in one atomic entry. Each date allows
          one consolidated daily update to prevent duplicate transactions or double counting.
        </p>

        {error && <div className="alert alert-error">{error}</div>}
        {notice && <div className="alert alert-success">{notice}</div>}

        <form onSubmit={handleSubmit} className="form-stack">
          <label className="form-field" style={{ maxWidth: 260 }}>
            <span>Entry Date *</span>
            <input
              type="date"
              required
              value={entryDate}
              onChange={(e) => setEntryDate(e.target.value)}
            />
          </label>

          <div className="panel-subtle">
            <div className="panel-header-row">
              <h3>Products Sold</h3>
              <button type="button" className="btn btn-secondary btn-sm" onClick={addSaleRow}>
                + Add Product Row
              </button>
            </div>
            {saleRows.map((row, idx) => (
              <div key={idx} className="inline-entry-row">
                <select
                  value={row.productId}
                  onChange={(e) => handleProductChange(idx, e.target.value)}
                >
                  <option value="">Select product...</option>
                  {products.map((p) => (
                    <option key={p.id} value={p.id}>
                      {p.name} (Avail: {p.stockQuantity})
                    </option>
                  ))}
                </select>
                <input
                  type="number"
                  min="1"
                  placeholder="Qty"
                  value={row.quantitySold}
                  onChange={(e) =>
                    setSaleRows((prev) =>
                      prev.map((r, i) => (i === idx ? { ...r, quantitySold: e.target.value } : r))
                    )
                  }
                />
                <input
                  type="number"
                  min="0"
                  step="0.01"
                  placeholder="Unit Price (₹)"
                  value={row.unitPrice}
                  onChange={(e) =>
                    setSaleRows((prev) =>
                      prev.map((r, i) => (i === idx ? { ...r, unitPrice: e.target.value } : r))
                    )
                  }
                />
                {saleRows.length > 1 && (
                  <button
                    type="button"
                    className="btn btn-danger btn-sm"
                    onClick={() => removeSaleRow(idx)}
                  >
                    Remove
                  </button>
                )}
              </div>
            ))}
          </div>

          <div className="panel-subtle">
            <div className="panel-header-row">
              <h3>Daily Expenses</h3>
              <button type="button" className="btn btn-secondary btn-sm" onClick={addExpenseRow}>
                + Add Expense Row
              </button>
            </div>
            {expenseRows.map((row, idx) => (
              <div key={idx} className="inline-entry-row">
                <select
                  value={row.category}
                  onChange={(e) =>
                    setExpenseRows((prev) =>
                      prev.map((r, i) => (i === idx ? { ...r, category: e.target.value } : r))
                    )
                  }
                >
                  <option value="UTILITIES">UTILITIES</option>
                  <option value="RAW_MATERIALS">RAW_MATERIALS</option>
                  <option value="TRANSPORT">TRANSPORT</option>
                  <option value="SALARY">SALARY</option>
                  <option value="MAINTENANCE">MAINTENANCE</option>
                  <option value="OTHER">OTHER</option>
                </select>
                <input
                  type="number"
                  min="0"
                  step="0.01"
                  placeholder="Amount (₹)"
                  value={row.amount}
                  onChange={(e) =>
                    setExpenseRows((prev) =>
                      prev.map((r, i) => (i === idx ? { ...r, amount: e.target.value } : r))
                    )
                  }
                />
                <input
                  type="text"
                  placeholder="Description"
                  value={row.description}
                  onChange={(e) =>
                    setExpenseRows((prev) =>
                      prev.map((r, i) => (i === idx ? { ...r, description: e.target.value } : r))
                    )
                  }
                />
                {expenseRows.length > 1 && (
                  <button
                    type="button"
                    className="btn btn-danger btn-sm"
                    onClick={() => removeExpenseRow(idx)}
                  >
                    Remove
                  </button>
                )}
              </div>
            ))}
          </div>

          <label className="form-field">
            <span>Daily Notes</span>
            <textarea
              rows={2}
              value={notes}
              onChange={(e) => setNotes(e.target.value)}
              placeholder="Summary notes for the day..."
            />
          </label>

          <button type="submit" className="btn btn-primary btn-lg" disabled={submitting}>
            {submitting ? t('common.loading') : 'Save Daily Update'}
          </button>
        </form>
      </div>

      <div className="card">
        <h3>Recent Daily Updates</h3>
        {loading ? (
          <p className="muted">{t('common.loading')}</p>
        ) : entries.length === 0 ? (
          <p className="muted">No daily updates recorded yet.</p>
        ) : (
          <div className="table-scroll">
            <table className="data-table">
              <thead>
                <tr>
                  <th>Date</th>
                  <th>Sales Total</th>
                  <th>Expenses Total</th>
                  <th>Notes</th>
                </tr>
              </thead>
              <tbody>
                {entries.map((item) => (
                  <tr key={item.id}>
                    <td>{item.entryDate}</td>
                    <td>₹{Number(item.totalSalesAmount || 0).toFixed(2)}</td>
                    <td>₹{Number(item.totalExpensesAmount ?? item.totalExpenseAmount ?? 0).toFixed(2)}</td>
                    <td>{item.notes || '—'}</td>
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
