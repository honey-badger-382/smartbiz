import { useCallback, useEffect, useState } from 'react';
import { Link } from 'react-router-dom';
import {
  Bar,
  BarChart,
  CartesianGrid,
  Legend,
  Line,
  LineChart,
  ResponsiveContainer,
  Tooltip,
  XAxis,
  YAxis,
} from 'recharts';
import { useAuth } from '../context/AuthContext';
import { fetchBusinessReports } from '../services/reportApi';

function formatMoney(value) {
  const num = Number(value);
  return Number.isFinite(num) ? `$${num.toFixed(2)}` : '$0.00';
}

function EmptyReportState({ message, actionLabel, actionTo }) {
  return (
    <div className="empty-state compact-empty report-empty">
      <p className="subtitle">{message}</p>
      {actionLabel && actionTo && (
        <Link to={actionTo} className="btn btn-outline">
          {actionLabel}
        </Link>
      )}
    </div>
  );
}

export default function ReportsPanel({ business, basePath }) {
  const { token } = useAuth();
  const isBakery = business.businessType === 'BAKERY';

  const [reports, setReports] = useState(null);
  const [fromDate, setFromDate] = useState('');
  const [toDate, setToDate] = useState('');
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState('');

  const loadReports = useCallback(async () => {
    setLoading(true);
    setError('');
    try {
      const data = await fetchBusinessReports(token, business.id, {
        from: fromDate || undefined,
        to: toDate || undefined,
      });
      setReports(data);
    } catch (err) {
      setError(err.message);
    } finally {
      setLoading(false);
    }
  }, [token, business.id, fromDate, toDate]);

  useEffect(() => {
    loadReports();
  }, [loadReports]);

  function handleResetDates() {
    setFromDate('');
    setToDate('');
  }

  const summary = reports?.salesSummary || {
    totalOrders: 0,
    totalUnitsSold: 0,
    totalRevenue: 0,
    averageOrderValue: 0,
  };
  const dailySales = reports?.dailySales || [];
  const productSales = reports?.productSales || [];
  const inventory = reports?.inventory || [];
  const lowStockItems = reports?.lowStockItems || [];
  const bakeryPredictions = reports?.bakeryPredictions || [];

  const dailyChartData = dailySales.map((row) => ({
    date: row.date,
    revenue: Number(row.totalRevenue),
    units: row.unitsSold,
  }));

  const productChartData = productSales.slice(0, 8).map((row) => ({
    name: row.productName,
    revenue: Number(row.totalRevenue),
    unitsSold: row.unitsSold,
  }));

  const inventoryChartData = inventory.slice(0, 10).map((row) => ({
    name: row.productName,
    currentStock: row.quantity,
    minStock: row.minStockQuantity,
  }));

  const predictionChartData = bakeryPredictions.slice(0, 8).map((row) => ({
    name: `${row.productName} (${row.targetDate})`,
    currentStock: row.currentStock,
    predictedDemand: row.predictedDemand,
  }));

  return (
    <section className="reports-workspace">
      <div className="section-header-row">
        <div>
          <h2 className="section-title">
            {isBakery ? 'Bakery Reports & Analytics' : 'Stationery Reports & Analytics'}
          </h2>
          <p className="subtitle">
            Operational sales, inventory, and {isBakery ? 'demand forecast' : 'low-stock'} reports isolated to {business.name}.
          </p>
        </div>

        <div className="header-actions">
          <button type="button" className="btn btn-outline" onClick={loadReports} disabled={loading}>
            {loading ? 'Refreshing...' : 'Refresh Reports'}
          </button>
        </div>
      </div>

      <section className="card filter-bar-card">
        <div className="report-filter-row">
          <label className="field">
            <span>From Date</span>
            <input
              type="date"
              value={fromDate}
              onChange={(e) => setFromDate(e.target.value)}
            />
          </label>
          <label className="field">
            <span>To Date</span>
            <input
              type="date"
              value={toDate}
              onChange={(e) => setToDate(e.target.value)}
            />
          </label>
          {(fromDate || toDate) && (
            <button type="button" className="btn btn-outline" onClick={handleResetDates}>
              Clear Dates
            </button>
          )}
        </div>
      </section>

      {error && <div className="alert alert-error">{error}</div>}

      {/* 3. Total Sales Calculation */}
      <section className="summary-grid" aria-label="Total Sales Summary">
        <article className="card summary-card">
          <span className="summary-label">Total Sales Revenue</span>
          <strong className="summary-value">{formatMoney(summary.totalRevenue)}</strong>
          <span className="summary-sub">Across {summary.totalOrders} completed sale(s)</span>
        </article>

        <article className="card summary-card">
          <span className="summary-label">Total Units Sold</span>
          <strong className="summary-value">{summary.totalUnitsSold}</strong>
          <span className="summary-sub">Avg bill: {formatMoney(summary.averageOrderValue)}</span>
        </article>

        <article className="card summary-card">
          <span className="summary-label">Tracked Inventory</span>
          <strong className="summary-value">{inventory.length} Products</strong>
          <span className="summary-sub">Active &amp; inactive catalog items</span>
        </article>

        <article className="card summary-card">
          <span className="summary-label">Low-Stock Products</span>
          <strong className="summary-value">{lowStockItems.length}</strong>
          <span className="summary-sub">Below configured minimum quantity</span>
        </article>
      </section>

      {/* 1. Daily Sales Report */}
      <section className="card">
        <div className="card-header">
          <div>
            <h3 className="card-title">1. Daily Sales Report</h3>
            <p className="meta">Daily sales revenue and units sold over time.</p>
          </div>
          <span className="badge badge-muted">{dailySales.length} Day(s)</span>
        </div>

        {loading && !reports ? (
          <p className="meta">Loading daily sales report...</p>
        ) : dailySales.length === 0 ? (
          <EmptyReportState
            message={`No sales recorded for ${business.name} in the selected range yet.`}
            actionLabel="Record First Sale"
            actionTo={`${basePath}/sales`}
          />
        ) : (
          <>
            <div className="chart-box">
              <ResponsiveContainer width="100%" height={260}>
                <LineChart data={dailyChartData}>
                  <CartesianGrid strokeDasharray="3 3" stroke="#e2e8f0" />
                  <XAxis dataKey="date" tick={{ fontSize: 12 }} />
                  <YAxis tick={{ fontSize: 12 }} />
                  <Tooltip />
                  <Legend />
                  <Line
                    type="monotone"
                    dataKey="revenue"
                    name="Revenue ($)"
                    stroke="#2563eb"
                    strokeWidth={2.5}
                  />
                  <Line
                    type="monotone"
                    dataKey="units"
                    name="Units Sold"
                    stroke="#16a34a"
                    strokeWidth={2}
                  />
                </LineChart>
              </ResponsiveContainer>
            </div>

            <div className="table-wrap">
              <table className="data-table">
                <thead>
                  <tr>
                    <th>Date</th>
                    <th>Sales Count</th>
                    <th>Units Sold</th>
                    <th>Total Revenue</th>
                  </tr>
                </thead>
                <tbody>
                  {dailySales.map((row) => (
                    <tr key={row.date}>
                      <td className="table-primary-text">{row.date}</td>
                      <td>{row.orderCount}</td>
                      <td>{row.unitsSold}</td>
                      <td className="table-primary-text">{formatMoney(row.totalRevenue)}</td>
                    </tr>
                  ))}
                </tbody>
              </table>
            </div>
          </>
        )}
      </section>

      {/* 2. Product-Wise Sales Report */}
      <section className="card">
        <div className="card-header">
          <div>
            <h3 className="card-title">2. Product-Wise Sales Report</h3>
            <p className="meta">Sales revenue and units sold per product.</p>
          </div>
          <span className="badge badge-muted">{productSales.length} Product(s)</span>
        </div>

        {loading && !reports ? (
          <p className="meta">Loading product sales report...</p>
        ) : productSales.length === 0 ? (
          <EmptyReportState
            message="No product-level sales data available yet."
            actionLabel="Go to Sales Management"
            actionTo={`${basePath}/sales`}
          />
        ) : (
          <>
            <div className="chart-box">
              <ResponsiveContainer width="100%" height={260}>
                <BarChart data={productChartData}>
                  <CartesianGrid strokeDasharray="3 3" stroke="#e2e8f0" />
                  <XAxis dataKey="name" tick={{ fontSize: 12 }} />
                  <YAxis tick={{ fontSize: 12 }} />
                  <Tooltip />
                  <Legend />
                  <Bar dataKey="revenue" name="Revenue ($)" fill="#2563eb" radius={[4, 4, 0, 0]} />
                  <Bar dataKey="unitsSold" name="Units Sold" fill="#f59e0b" radius={[4, 4, 0, 0]} />
                </BarChart>
              </ResponsiveContainer>
            </div>

            <div className="table-wrap">
              <table className="data-table">
                <thead>
                  <tr>
                    <th>Product</th>
                    <th>Category</th>
                    <th>Units Sold</th>
                    <th>Total Revenue</th>
                  </tr>
                </thead>
                <tbody>
                  {productSales.map((row) => (
                    <tr key={row.productId}>
                      <td className="table-primary-text">{row.productName}</td>
                      <td>{row.category}</td>
                      <td>
                        {row.unitsSold} {row.unit}
                      </td>
                      <td className="table-primary-text">{formatMoney(row.totalRevenue)}</td>
                    </tr>
                  ))}
                </tbody>
              </table>
            </div>
          </>
        )}
      </section>

      {/* 4 & 5. Current Inventory & Low-Stock Report */}
      <section className="card">
        <div className="card-header">
          <div>
            <h3 className="card-title">3. Current Inventory &amp; Low-Stock Report</h3>
            <p className="meta">On-hand quantities compared against minimum stock thresholds.</p>
          </div>
          <span className={`badge ${lowStockItems.length > 0 ? 'badge-planned' : 'badge-ok'}`}>
            {lowStockItems.length} Low Stock
          </span>
        </div>

        {loading && !reports ? (
          <p className="meta">Loading inventory report...</p>
        ) : inventory.length === 0 ? (
          <EmptyReportState
            message="No products or inventory records exist for this business yet."
            actionLabel="Add Products"
            actionTo={`${basePath}/products`}
          />
        ) : (
          <>
            <div className="chart-box">
              <ResponsiveContainer width="100%" height={260}>
                <BarChart data={inventoryChartData}>
                  <CartesianGrid strokeDasharray="3 3" stroke="#e2e8f0" />
                  <XAxis dataKey="name" tick={{ fontSize: 12 }} />
                  <YAxis tick={{ fontSize: 12 }} />
                  <Tooltip />
                  <Legend />
                  <Bar dataKey="currentStock" name="Current Stock" fill="#16a34a" radius={[4, 4, 0, 0]} />
                  <Bar dataKey="minStock" name="Minimum Stock" fill="#ef4444" radius={[4, 4, 0, 0]} />
                </BarChart>
              </ResponsiveContainer>
            </div>

            {lowStockItems.length === 0 ? (
              <div className="alert alert-info">
                All active products are currently at or above their minimum stock thresholds.
              </div>
            ) : (
              <div className="table-wrap">
                <h4 className="subtable-heading">Low-Stock Products ({lowStockItems.length})</h4>
                <table className="data-table">
                  <thead>
                    <tr>
                      <th>Product</th>
                      <th>Current Stock</th>
                      <th>Minimum Stock</th>
                      <th>Shortfall</th>
                    </tr>
                  </thead>
                  <tbody>
                    {lowStockItems.map((item) => (
                      <tr key={item.productId}>
                        <td className="table-primary-text">{item.productName}</td>
                        <td className="text-danger">
                          {item.quantity} {item.unit}
                        </td>
                        <td>
                          {item.minStockQuantity} {item.unit}
                        </td>
                        <td>
                          <span className="badge badge-planned">
                            {item.shortfall} {item.unit} below min
                          </span>
                        </td>
                      </tr>
                    ))}
                  </tbody>
                </table>
              </div>
            )}

            <div className="table-wrap">
              <h4 className="subtable-heading">Current Inventory Snapshot ({inventory.length})</h4>
              <table className="data-table">
                <thead>
                  <tr>
                    <th>Product</th>
                    <th>Category</th>
                    <th>Current Qty</th>
                    <th>Minimum Qty</th>
                    <th>Status</th>
                  </tr>
                </thead>
                <tbody>
                  {inventory.map((item) => (
                    <tr key={item.productId}>
                      <td className="table-primary-text">{item.productName}</td>
                      <td>{item.category}</td>
                      <td>
                        {item.quantity} {item.unit}
                      </td>
                      <td>
                        {item.minStockQuantity} {item.unit}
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
                    </tr>
                  ))}
                </tbody>
              </table>
            </div>
          </>
        )}
      </section>

      {/* 6. Bakery Predicted Demand Report */}
      {isBakery && (
        <section className="card">
          <div className="card-header">
            <div>
              <h3 className="card-title">4. Bakery Predicted Demand Report</h3>
              <p className="meta">
                Saved ML demand forecasts vs. current stock (predictions are estimates, not guaranteed).
              </p>
            </div>
            <span className="badge badge-bakery">{bakeryPredictions.length} Forecast(s)</span>
          </div>

          {loading && !reports ? (
            <p className="meta">Loading bakery prediction report...</p>
          ) : bakeryPredictions.length === 0 ? (
            <EmptyReportState
              message="No bakery demand predictions have been saved yet."
              actionLabel="Generate ML Forecast"
              actionTo={`${basePath}/stock-prediction`}
            />
          ) : (
            <>
              <div className="chart-box">
                <ResponsiveContainer width="100%" height={260}>
                  <BarChart data={predictionChartData}>
                    <CartesianGrid strokeDasharray="3 3" stroke="#e2e8f0" />
                    <XAxis dataKey="name" tick={{ fontSize: 11 }} />
                    <YAxis tick={{ fontSize: 12 }} />
                    <Tooltip />
                    <Legend />
                    <Bar dataKey="currentStock" name="Current Stock" fill="#64748b" radius={[4, 4, 0, 0]} />
                    <Bar dataKey="predictedDemand" name="Predicted Demand" fill="#d97706" radius={[4, 4, 0, 0]} />
                  </BarChart>
                </ResponsiveContainer>
              </div>

              <div className="table-wrap">
                <table className="data-table">
                  <thead>
                    <tr>
                      <th>Product</th>
                      <th>Target Date</th>
                      <th>Current Stock</th>
                      <th>Predicted Demand</th>
                      <th>Recommended Add</th>
                      <th>Source / Model</th>
                    </tr>
                  </thead>
                  <tbody>
                    {bakeryPredictions.map((pred) => (
                      <tr key={pred.id}>
                        <td className="table-primary-text">{pred.productName}</td>
                        <td>{pred.targetDate}</td>
                        <td>
                          {pred.currentStock} {pred.unit}
                        </td>
                        <td className="table-primary-text">
                          {pred.predictedDemand} {pred.unit}
                        </td>
                        <td>
                          {pred.recommendedAdditionalUnits > 0 ? (
                            <span className="badge badge-bakery">
                              +{pred.recommendedAdditionalUnits} {pred.unit}
                            </span>
                          ) : (
                            <span className="badge badge-ok">Sufficient</span>
                          )}
                        </td>
                        <td>
                          {pred.dataSource} ({pred.modelName})
                        </td>
                      </tr>
                    ))}
                  </tbody>
                </table>
              </div>
            </>
          )}
        </section>
      )}
    </section>
  );
}
