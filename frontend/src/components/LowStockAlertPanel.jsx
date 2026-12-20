import { useCallback, useEffect, useState } from 'react';
import { Link } from 'react-router-dom';
import { useAuth } from '../context/AuthContext';
import { listInventory, listLowStock, updateMinStock } from '../services/inventoryApi';

export default function LowStockAlertPanel({ business, basePath }) {
  const { token } = useAuth();

  const [lowStockItems, setLowStockItems] = useState([]);
  const [allItems, setAllItems] = useState([]);
  const [minDrafts, setMinDrafts] = useState({});
  const [loading, setLoading] = useState(true);
  const [savingId, setSavingId] = useState(null);
  const [error, setError] = useState('');
  const [notice, setNotice] = useState('');

  const loadAlerts = useCallback(async () => {
    setLoading(true);
    setError('');
    try {
      const [alerts, inventory] = await Promise.all([
        listLowStock(token, business.id),
        listInventory(token, business.id),
      ]);
      setLowStockItems(alerts);
      const activeInventory = inventory.filter((item) => item.active);
      setAllItems(activeInventory);

      const drafts = {};
      for (const item of activeInventory) {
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
    setNotice('');
    setError('');
    loadAlerts();
  }, [business.id, loadAlerts]);

  async function handleUpdateMin(item) {
    setError('');
    setNotice('');
    const parsed = Number(minDrafts[item.productId]);
    if (!Number.isInteger(parsed) || parsed < 0) {
      setError('Minimum stock quantity must be a whole number of 0 or greater.');
      return;
    }

    setSavingId(item.productId);
    try {
      const updated = await updateMinStock(token, business.id, item.productId, parsed);
      setNotice(
        updated.lowStock
          ? `Updated minimum quantity for "${updated.productName}" to ${updated.minStockQuantity} ${updated.unit}. Alert active (${updated.shortfall} below minimum).`
          : `Updated minimum quantity for "${updated.productName}" to ${updated.minStockQuantity} ${updated.unit}. Stock level is healthy.`
      );
      await loadAlerts();
    } catch (err) {
      setError(err.message);
    } finally {
      setSavingId(null);
    }
  }

  const outOfStockCount = lowStockItems.filter((item) => item.quantity <= 0).length;

  return (
    <section className="inventory-workspace">
      <div className="section-header-row">
        <div>
          <h2 className="section-title">Stationery Low Stock Alert</h2>
          <p className="subtitle">
            Rule-based stock monitoring comparing current stock against each product&apos;s minimum quantity (no ML model used).
          </p>
        </div>
        <div className="header-actions">
          <Link to={`${basePath}/inventory`} className="btn btn-outline">
            Restock in Inventory
          </Link>
          <button
            type="button"
            className="btn btn-outline"
            onClick={loadAlerts}
            disabled={loading}
          >
            {loading ? 'Refreshing...' : 'Refresh Alerts'}
          </button>
        </div>
      </div>

      {notice && <div className="alert alert-success">{notice}</div>}
      {error && <div className="alert alert-error">{error}</div>}

      <div className="stats-bar product-stats">
        <div className="stat-pill">
          <span className="stat-label">Products Below Minimum</span>
          <strong>{lowStockItems.length}</strong>
        </div>
        <div className="stat-pill">
          <span className="stat-label">Out of Stock Alerts</span>
          <strong>{outOfStockCount}</strong>
        </div>
        <div className="stat-pill">
          <span className="stat-label">Active Products Monitored</span>
          <strong>{allItems.length}</strong>
        </div>
      </div>

      {!loading && lowStockItems.length > 0 && (
        <div className="alert alert-warning stationery-low-stock-warning">
          <strong>Low Stock Warning:</strong> {lowStockItems.length} Stationery product
          {lowStockItems.length === 1 ? ' is' : 's are'} currently below minimum stock quantity
          and should be restocked soon.
        </div>
      )}

      <section className="card">
        <div className="card-header">
          <div>
            <h3 className="card-title">Products Below Minimum Stock</h3>
            <p className="meta">Triggered when Current Quantity &lt; Minimum Stock Quantity.</p>
          </div>
          <span className={`badge ${lowStockItems.length > 0 ? 'badge-err' : 'badge-ok'}`}>
            {lowStockItems.length > 0 ? `${lowStockItems.length} Alert(s)` : 'All Healthy'}
          </span>
        </div>

        {loading && allItems.length === 0 ? (
          <p className="meta">Checking low stock alerts...</p>
        ) : lowStockItems.length === 0 ? (
          <div className="empty-state compact-empty">
            <p className="subtitle">
              No Stationery products in {business.name} are below their minimum stock quantity.
            </p>
          </div>
        ) : (
          <div className="table-wrap">
            <table className="data-table">
              <thead>
                <tr>
                  <th>Product</th>
                  <th>Category</th>
                  <th>Current Qty</th>
                  <th>Minimum Qty</th>
                  <th>Shortfall</th>
                  <th>Status</th>
                  <th>Update Minimum</th>
                </tr>
              </thead>
              <tbody>
                {lowStockItems.map((item) => (
                  <tr key={item.productId}>
                    <td className="table-primary-text">{item.productName}</td>
                    <td>{item.category}</td>
                    <td>
                      <strong className="text-danger">{item.quantity}</strong> {item.unit}
                    </td>
                    <td>
                      {item.minStockQuantity} {item.unit}
                    </td>
                    <td>
                      <span className="badge badge-planned">
                        {item.shortfall} {item.unit} below min
                      </span>
                    </td>
                    <td>
                      <span className={`badge ${item.quantity <= 0 ? 'badge-err' : 'badge-planned'}`}>
                        {item.quantity <= 0 ? 'OUT OF STOCK' : 'LOW STOCK'}
                      </span>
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
                          aria-label={`Minimum quantity for ${item.productName}`}
                        />
                        <button
                          type="button"
                          className="btn btn-outline"
                          disabled={savingId === item.productId}
                          onClick={() => handleUpdateMin(item)}
                        >
                          {savingId === item.productId ? 'Saving...' : 'Save Min'}
                        </button>
                      </div>
                    </td>
                  </tr>
                ))}
              </tbody>
            </table>
          </div>
        )}
      </section>

      <section className="card">
        <div className="card-header">
          <div>
            <h3 className="card-title">Configure Minimum Stock Thresholds</h3>
            <p className="meta">
              Update the minimum stock quantity for any active Stationery product.
            </p>
          </div>
          <span className="badge badge-muted">{allItems.length} Active Products</span>
        </div>

        {allItems.length === 0 ? (
          <div className="empty-state compact-empty">
            <p className="subtitle">No active Stationery products found.</p>
            <Link to={`${basePath}/products`} className="btn">
              Add Stationery Products
            </Link>
          </div>
        ) : (
          <div className="table-wrap">
            <table className="data-table">
              <thead>
                <tr>
                  <th>Product</th>
                  <th>Category</th>
                  <th>Current Stock</th>
                  <th>Minimum Quantity</th>
                  <th>Alert State</th>
                </tr>
              </thead>
              <tbody>
                {allItems.map((item) => (
                  <tr key={item.productId}>
                    <td className="table-primary-text">{item.productName}</td>
                    <td>{item.category}</td>
                    <td>
                      {item.quantity} {item.unit}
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
                        />
                        <button
                          type="button"
                          className="btn btn-outline"
                          disabled={savingId === item.productId}
                          onClick={() => handleUpdateMin(item)}
                        >
                          {savingId === item.productId ? 'Saving...' : 'Update Min'}
                        </button>
                      </div>
                    </td>
                    <td>
                      {item.lowStock ? (
                        <span className="badge badge-err">
                          BELOW MIN ({item.shortfall} short)
                        </span>
                      ) : (
                        <span className="badge badge-ok">OK</span>
                      )}
                    </td>
                  </tr>
                ))}
              </tbody>
            </table>
          </div>
        )}
      </section>
    </section>
  );
}
