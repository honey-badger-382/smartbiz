import { useCallback, useEffect, useMemo, useState } from 'react';
import { Link } from 'react-router-dom';
import { useAuth } from '../context/AuthContext';
import {
  adjustStock,
  listAdjustments,
  listInventory,
  updateMinStock,
} from '../services/inventoryApi';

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

export default function InventoryManagementPanel({
  business,
  basePath,
  lowStockOnly = false,
}) {
  const { token } = useAuth();
  const isBakery = business.businessType === 'BAKERY';

  const [items, setItems] = useState([]);
  const [adjustments, setAdjustments] = useState([]);
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState('');
  const [notice, setNotice] = useState('');

  const [showLowOnlyFilter, setShowLowOnlyFilter] = useState(lowStockOnly);
  const [searchQuery, setSearchQuery] = useState('');

  const [showAdjustForm, setShowAdjustForm] = useState(false);
  const [adjustProductId, setAdjustProductId] = useState('');
  const [adjustDirection, setAdjustDirection] = useState('add');
  const [adjustAmount, setAdjustAmount] = useState('');
  const [adjustReason, setAdjustReason] = useState('');
  const [adjustError, setAdjustError] = useState('');
  const [adjustSaving, setAdjustSaving] = useState(false);

  const [minDrafts, setMinDrafts] = useState({});
  const [savingMinId, setSavingMinId] = useState(null);

  useEffect(() => {
    setShowLowOnlyFilter(lowStockOnly);
  }, [lowStockOnly]);

  const loadInventoryData = useCallback(async () => {
    setLoading(true);
    setError('');
    try {
      const [invItems, adjHistory] = await Promise.all([
        listInventory(token, business.id),
        listAdjustments(token, business.id),
      ]);
      setItems(invItems);
      setAdjustments(adjHistory);

      const drafts = {};
      for (const item of invItems) {
        drafts[item.productId] = String(item.minStockQuantity);
      }
      setMinDrafts(drafts);
    } catch (err) {
      setError(err.message);
    } finally {
      setLoading(false);
    }
  }, [token, business.id]);

  useEffect(() => {
    setShowAdjustForm(false);
    setAdjustError('');
    setNotice('');
    loadInventoryData();
  }, [business.id, loadInventoryData]);

  function openAdjustmentFor(productId, direction = 'add') {
    setAdjustProductId(productId ? String(productId) : '');
    setAdjustDirection(direction);
    setAdjustAmount('');
    setAdjustReason('');
    setAdjustError('');
    setNotice('');
    setShowAdjustForm(true);
  }

  async function handleAdjustSubmit(e) {
    e.preventDefault();
    setAdjustError('');
    setNotice('');

    const productId = Number(adjustProductId);
    if (!productId) {
      setAdjustError('Please select a product.');
      return;
    }

    const amount = Number(adjustAmount);
    if (!Number.isInteger(amount) || amount < 1) {
      setAdjustError('Adjustment quantity must be a whole number of at least 1.');
      return;
    }

    const trimmedReason = adjustReason.trim();
    if (trimmedReason.length < 2) {
      setAdjustError('Please enter a reason (at least 2 characters).');
      return;
    }

    const quantityChange = adjustDirection === 'remove' ? -amount : amount;

    setAdjustSaving(true);
    try {
      const updated = await adjustStock(token, business.id, productId, {
        quantityChange,
        reason: trimmedReason,
      });
      setShowAdjustForm(false);
      setNotice(
        `Adjusted stock for "${updated.productName}" to ${updated.quantity} ${updated.unit}.`
      );
      await loadInventoryData();
    } catch (err) {
      setAdjustError(err.message);
    } finally {
      setAdjustSaving(false);
    }
  }

  async function handleSaveMinStock(item) {
    setError('');
    setNotice('');
    const raw = minDrafts[item.productId];
    const minQty = Number(raw);
    if (!Number.isInteger(minQty) || minQty < 0) {
      setError('Minimum stock must be a whole number of 0 or greater.');
      return;
    }

    setSavingMinId(item.productId);
    try {
      const updated = await updateMinStock(token, business.id, item.productId, minQty);
      setItems((prev) =>
        prev.map((row) => (row.productId === updated.productId ? updated : row))
      );
      setNotice(
        `Updated minimum stock for "${updated.productName}" to ${updated.minStockQuantity} ${updated.unit}.`
      );
    } catch (err) {
      setError(err.message);
    } finally {
      setSavingMinId(null);
    }
  }

  const lowStockItems = useMemo(() => items.filter((item) => item.lowStock), [items]);
  const totalUnits = useMemo(
    () => items.reduce((sum, item) => sum + item.quantity, 0),
    [items]
  );
  const outOfStockCount = useMemo(
    () => items.filter((item) => item.active && item.quantity <= 0).length,
    [items]
  );

  const visibleItems = useMemo(() => {
    const q = searchQuery.trim().toLowerCase();
    return items.filter((item) => {
      if (showLowOnlyFilter && !item.lowStock) {
        return false;
      }
      if (!q) {
        return true;
      }
      return (
        item.productName.toLowerCase().includes(q) ||
        item.category.toLowerCase().includes(q)
      );
    });
  }, [items, showLowOnlyFilter, searchQuery]);

  return (
    <section className="inventory-workspace">
      <div className="section-header-row">
        <div>
          <h2 className="section-title">
            {lowStockOnly
              ? 'Low Stock Alert Center'
              : isBakery
              ? 'Bakery Inventory Management'
              : 'Stationery Inventory Management'}
          </h2>
          <p className="subtitle">
            {lowStockOnly
              ? `Products in ${business.name} at or below their minimum stock threshold.`
              : `Monitor current stock, set minimum stock thresholds, and log manual stock adjustments for ${business.name}.`}
          </p>
        </div>
        <div className="header-actions">
          <Link to={`${basePath}/sales`} className="btn btn-outline">
            Go to Sales
          </Link>
          <button
            type="button"
            className="btn btn-outline"
            onClick={loadInventoryData}
            disabled={loading}
          >
            {loading ? 'Refreshing...' : 'Refresh'}
          </button>
          <button
            type="button"
            className="btn"
            onClick={() => openAdjustmentFor(items[0]?.productId || '', 'add')}
            disabled={items.length === 0}
          >
            + Manual Stock Adjustment
          </button>
        </div>
      </div>

      {notice && <div className="alert alert-success">{notice}</div>}
      {error && <div className="alert alert-error">{error}</div>}

      <div className="stats-bar product-stats">
        <div className="stat-pill">
          <span className="stat-label">Tracked Products</span>
          <strong>{items.length}</strong>
        </div>
        <div className="stat-pill">
          <span className="stat-label">Total Units in Stock</span>
          <strong>{totalUnits}</strong>
        </div>
        <div className="stat-pill">
          <span className="stat-label">Low Stock Alerts</span>
          <strong>{lowStockItems.length}</strong>
        </div>
        <div className="stat-pill">
          <span className="stat-label">Out of Stock</span>
          <strong>{outOfStockCount}</strong>
        </div>
      </div>

      {lowStockItems.length > 0 && (
        <section className="card low-stock-panel">
          <div className="card-header">
            <div>
              <h3 className="card-title">
                Low Stock Products ({lowStockItems.length})
              </h3>
              <p className="meta">
                Active products whose current stock is at or below their minimum stock quantity.
              </p>
            </div>
            <span className="badge badge-planned">Action Recommended</span>
          </div>

          <div className="low-stock-chips">
            {lowStockItems.map((item) => (
              <div key={item.productId} className="low-stock-item-card">
                <div>
                  <div className="table-primary-text">{item.productName}</div>
                  <div className="table-sub-text">
                    Current: <strong>{item.quantity}</strong> {item.unit} · Minimum:{' '}
                    <strong>{item.minStockQuantity}</strong> {item.unit}
                  </div>
                </div>
                <button
                  type="button"
                  className="btn btn-sm"
                  onClick={() => openAdjustmentFor(item.productId, 'add')}
                >
                  Restock
                </button>
              </div>
            ))}
          </div>
        </section>
      )}

      {showAdjustForm && (
        <section className="card product-form-card">
          <div className="card-header">
            <h3 className="card-title">Manual Stock Adjustment</h3>
            <button
              type="button"
              className="btn btn-outline"
              onClick={() => setShowAdjustForm(false)}
            >
              Close
            </button>
          </div>

          {adjustError && <div className="alert alert-error">{adjustError}</div>}

          <form onSubmit={handleAdjustSubmit} className="form">
            <div className="form-row-3">
              <label className="field">
                <span>Product *</span>
                <select
                  required
                  value={adjustProductId}
                  onChange={(e) => setAdjustProductId(e.target.value)}
                >
                  <option value="">Select product...</option>
                  {items.map((item) => (
                    <option key={item.productId} value={item.productId}>
                      {item.productName} (Current: {item.quantity} {item.unit})
                    </option>
                  ))}
                </select>
              </label>

              <label className="field">
                <span>Adjustment Type *</span>
                <select
                  value={adjustDirection}
                  onChange={(e) => setAdjustDirection(e.target.value)}
                >
                  <option value="add">Add Stock (+)</option>
                  <option value="remove">Remove Stock (-)</option>
                </select>
              </label>

              <label className="field">
                <span>Quantity *</span>
                <input
                  type="number"
                  min="1"
                  step="1"
                  required
                  value={adjustAmount}
                  onChange={(e) => setAdjustAmount(e.target.value)}
                  placeholder="e.g. 10"
                />
              </label>
            </div>

            <label className="field">
              <span>Reason *</span>
              <input
                type="text"
                required
                minLength={2}
                maxLength={255}
                value={adjustReason}
                onChange={(e) => setAdjustReason(e.target.value)}
                placeholder={
                  isBakery
                    ? 'e.g. Fresh morning batch, End-of-day spoilage, Physical recount'
                    : 'e.g. Supplier delivery, Damaged items, Stock audit correction'
                }
              />
            </label>

            <div className="form-actions">
              <button
                type="button"
                className="btn btn-outline"
                onClick={() => setShowAdjustForm(false)}
                disabled={adjustSaving}
              >
                Cancel
              </button>
              <button type="submit" className="btn" disabled={adjustSaving}>
                {adjustSaving ? 'Applying...' : 'Save Adjustment'}
              </button>
            </div>
          </form>
        </section>
      )}

      <section className="card">
        <div className="table-toolbar">
          <input
            type="search"
            className="toolbar-input"
            value={searchQuery}
            onChange={(e) => setSearchQuery(e.target.value)}
            placeholder="Search products or categories..."
          />

          <label className="checkbox-inline-filter">
            <input
              type="checkbox"
              checked={showLowOnlyFilter}
              onChange={(e) => setShowLowOnlyFilter(e.target.checked)}
            />
            <span>Low-stock only</span>
          </label>
        </div>

        {loading && items.length === 0 ? (
          <p className="meta">Loading inventory...</p>
        ) : visibleItems.length === 0 ? (
          <div className="empty-state compact-empty">
            <p className="subtitle">
              {items.length === 0
                ? `No products registered in ${business.name} yet.`
                : showLowOnlyFilter
                ? 'No low-stock products right now.'
                : 'No products match your filter.'}
            </p>
            {items.length === 0 && (
              <Link to={`${basePath}/products`} className="btn">
                Add Products
              </Link>
            )}
          </div>
        ) : (
          <div className="table-wrap">
            <table className="data-table">
              <thead>
                <tr>
                  <th>Product</th>
                  <th>Category</th>
                  <th>Current Stock</th>
                  <th>Minimum Stock</th>
                  <th>Status</th>
                  <th>Action</th>
                </tr>
              </thead>
              <tbody>
                {visibleItems.map((item) => (
                  <tr key={item.productId} className={item.active ? '' : 'row-inactive'}>
                    <td>
                      <div className="table-primary-text">{item.productName}</div>
                      {!item.active && (
                        <div className="table-sub-text">Deactivated product</div>
                      )}
                    </td>
                    <td>{item.category}</td>
                    <td>
                      <span className="table-primary-text">{item.quantity}</span>{' '}
                      <span className="table-sub-text">{item.unit}</span>
                    </td>
                    <td>
                      <div className="min-stock-inline">
                        <input
                          type="number"
                          min="0"
                          step="1"
                          className="qty-inline-input"
                          value={minDrafts[item.productId] ?? String(item.minStockQuantity)}
                          onChange={(e) =>
                            setMinDrafts((prev) => ({
                              ...prev,
                              [item.productId]: e.target.value,
                            }))
                          }
                          aria-label={`Minimum stock for ${item.productName}`}
                        />
                        <button
                          type="button"
                          className="btn btn-outline"
                          disabled={savingMinId === item.productId}
                          onClick={() => handleSaveMinStock(item)}
                        >
                          {savingMinId === item.productId ? 'Saving...' : 'Set Min'}
                        </button>
                      </div>
                    </td>
                    <td>
                      {!item.active ? (
                        <span className="badge badge-muted">INACTIVE</span>
                      ) : item.quantity <= 0 ? (
                        <span className="badge badge-err">OUT OF STOCK</span>
                      ) : item.lowStock ? (
                        <span className="badge badge-planned">LOW STOCK</span>
                      ) : (
                        <span className="badge badge-ok">IN STOCK</span>
                      )}
                    </td>
                    <td>
                      <button
                        type="button"
                        className="btn btn-outline"
                        onClick={() => openAdjustmentFor(item.productId, 'add')}
                      >
                        Adjust Stock
                      </button>
                    </td>
                  </tr>
                ))}
              </tbody>
            </table>
          </div>
        )}
      </section>

      {!lowStockOnly && (
        <section className="card">
          <div className="card-header">
            <h3 className="card-title">Manual Stock Adjustment Log</h3>
            <span className="badge badge-muted">{adjustments.length} Entries</span>
          </div>

          {adjustments.length === 0 ? (
            <p className="meta">No manual stock adjustments recorded yet.</p>
          ) : (
            <div className="table-wrap">
              <table className="data-table">
                <thead>
                  <tr>
                    <th>Date &amp; Time</th>
                    <th>Product</th>
                    <th>Change</th>
                    <th>Stock Level</th>
                    <th>Reason</th>
                  </tr>
                </thead>
                <tbody>
                  {adjustments.map((adj) => (
                    <tr key={adj.id}>
                      <td>{formatDateTime(adj.adjustedAt)}</td>
                      <td className="table-primary-text">{adj.productName}</td>
                      <td>
                        <span
                          className={`badge ${
                            adj.adjustmentChange > 0 ? 'badge-ok' : 'badge-err'
                          }`}
                        >
                          {adj.adjustmentChange > 0
                            ? `+${adj.adjustmentChange}`
                            : adj.adjustmentChange}{' '}
                          {adj.unit}
                        </span>
                      </td>
                      <td>
                        {adj.previousQuantity} → <strong>{adj.newQuantity}</strong> {adj.unit}
                      </td>
                      <td>{adj.reason}</td>
                    </tr>
                  ))}
                </tbody>
              </table>
            </div>
          )}
        </section>
      )}
    </section>
  );
}
