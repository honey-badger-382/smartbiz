import React, { useEffect, useState } from 'react';
import { useAuth } from '../context/AuthContext';
import { listProducts } from '../services/productApi';
import {
  addMarketObservation,
  downloadCsvExport,
  predictStationeryCompletionDays,
  predictStationeryFinancialForecast,
  predictStationeryMarketPrices,
  predictStationeryPerformance,
  predictStationeryPriceRecommendations,
  predictStationeryStockRequirements,
  uploadExpensesCsv,
} from '../services/operationsApi';

export default function StationeryMlPanel({ business }) {
  const { token } = useAuth();
  const [products, setProducts] = useState([]);
  const [selectedProductId, setSelectedProductId] = useState('');
  const [categoryName, setCategoryName] = useState('Notebooks');
  const [marketPricesInput, setMarketPricesInput] = useState('45, 48, 50, 52, 55');
  const [obsPrice, setObsPrice] = useState('');
  const [obsSource, setObsSource] = useState('Local Wholesale');

  const [results, setResults] = useState({});
  const [loadingKey, setLoadingKey] = useState('');
  const [error, setError] = useState('');
  const [notice, setNotice] = useState('');

  useEffect(() => {
    async function load() {
      try {
        const list = await listProducts(token, business.id, { active: true });
        setProducts(list || []);
        if (list?.length) {
          setSelectedProductId(String(list[0].id));
        }
      } catch (err) {
        setError(err.message || 'Failed to load products');
      }
    }
    load();
  }, [business.id, token]);

  async function runPrediction(key, fn) {
    setLoadingKey(key);
    setError('');
    setNotice('');
    try {
      const data = await fn();
      setResults((prev) => ({ ...prev, [key]: data }));
    } catch (err) {
      setError(err.message || `Prediction (${key}) failed`);
    } finally {
      setLoadingKey('');
    }
  }

  async function handleAddMarketObservation(e) {
    e.preventDefault();
    if (!obsPrice || Number(obsPrice) <= 0) return;
    setError('');
    setNotice('');
    try {
      await addMarketObservation(token, {
        productName: categoryName,
        area: business.district || business.localArea || 'Default',
        observedPrice: Number(obsPrice),
        source: obsSource,
      });
      setObsPrice('');
      setNotice('Market price observation saved to PostgreSQL.');
    } catch (err) {
      setError(err.message || 'Failed to save market observation');
    }
  }

  async function handleCsvUpload(e) {
    const file = e.target.files?.[0];
    if (!file) return;
    setError('');
    setNotice('');
    try {
      const res = await uploadExpensesCsv(token, business.id, file);
      setNotice(`CSV imported: ${res.importedRows ?? res.count ?? 'completed'}`);
    } catch (err) {
      setError(err.message || 'CSV import failed');
    }
  }

  return (
    <div className="panel-stack">
      <div className="card">
        <h2>Stationery AI/ML Intelligence Suite (v1.1.0)</h2>
        <p className="muted">
          Connected directly to the latest Stationery ML models (`smartbiz_models.joblib`) using your
          live PostgreSQL shop records.
        </p>

        {error && <div className="alert alert-error">{error}</div>}
        {notice && <div className="alert alert-success">{notice}</div>}

        <div className="form-grid-3" style={{ marginBottom: '1rem' }}>
          <label className="form-field">
            <span>Target Product (for single-item models)</span>
            <select
              value={selectedProductId}
              onChange={(e) => setSelectedProductId(e.target.value)}
            >
              <option value="">Select product...</option>
              {products.map((p) => (
                <option key={p.id} value={p.id}>
                  {p.name} (Stock: {p.stockQuantity}, ₹{p.sellingPrice})
                </option>
              ))}
            </select>
          </label>

          <label className="form-field">
            <span>Category (for Market Forecast)</span>
            <input
              type="text"
              value={categoryName}
              onChange={(e) => setCategoryName(e.target.value)}
            />
          </label>

          <label className="form-field">
            <span>Recent Market Prices (comma-separated)</span>
            <input
              type="text"
              value={marketPricesInput}
              onChange={(e) => setMarketPricesInput(e.target.value)}
            />
          </label>
        </div>

        <div className="ml-action-grid">
          <button
            type="button"
            className="btn btn-primary"
            disabled={loadingKey === 'stock' || !selectedProductId}
            onClick={() =>
              runPrediction('stock', () =>
                predictStationeryStockRequirements(token, business.id, {})
              )
            }
          >
            {loadingKey === 'stock' ? 'Running...' : '1. Next-Month Stock Requirement'}
          </button>

          <button
            type="button"
            className="btn btn-primary"
            disabled={loadingKey === 'performance'}
            onClick={() =>
              runPrediction('performance', () =>
                predictStationeryPerformance(token, business.id, {})
              )
            }
          >
            {loadingKey === 'performance' ? 'Running...' : '2. Product Performance & Removal'}
          </button>

          <button
            type="button"
            className="btn btn-primary"
            disabled={loadingKey === 'financial'}
            onClick={() =>
              runPrediction('financial', () =>
                predictStationeryFinancialForecast(token, business.id, {})
              )
            }
          >
            {loadingKey === 'financial' ? 'Running...' : '3. Monthly Financial Forecast'}
          </button>

          <button
            type="button"
            className="btn btn-primary"
            disabled={loadingKey === 'completion'}
            onClick={() =>
              runPrediction('completion', () =>
                predictStationeryCompletionDays(token, business.id, {})
              )
            }
          >
            {loadingKey === 'completion' ? 'Running...' : '4. Stock Completion Days'}
          </button>

          <button
            type="button"
            className="btn btn-primary"
            disabled={loadingKey === 'pricing'}
            onClick={() =>
              runPrediction('pricing', () =>
                predictStationeryPriceRecommendations(token, business.id, {})
              )
            }
          >
            {loadingKey === 'pricing' ? 'Running...' : '5. Selling-Price Review'}
          </button>

          <button
            type="button"
            className="btn btn-primary"
            disabled={loadingKey === 'market'}
            onClick={() =>
              runPrediction('market', () =>
                predictStationeryMarketPrices(
                  token,
                  business.id,
                  business.district || business.localArea || ''
                )
              )
            }
          >
            {loadingKey === 'market' ? 'Running...' : '6. Market-Price Forecast'}
          </button>
        </div>
      </div>

      <div className="grid-2">
        <div className="card">
          <h3>Record Market Price Observation</h3>
          <form onSubmit={handleAddMarketObservation} className="form-grid-2">
            <label className="form-field">
              <span>Observed Price (₹)</span>
              <input
                type="number"
                min="0.01"
                step="0.01"
                required
                value={obsPrice}
                onChange={(e) => setObsPrice(e.target.value)}
              />
            </label>
            <label className="form-field">
              <span>Source</span>
              <input
                type="text"
                value={obsSource}
                onChange={(e) => setObsSource(e.target.value)}
              />
            </label>
            <div className="form-span-2">
              <button type="submit" className="btn btn-secondary">
                Save Observation
              </button>
            </div>
          </form>
        </div>

        <div className="card">
          <h3>CSV Import &amp; Export</h3>
          <div className="action-cell" style={{ flexWrap: 'wrap' }}>
            <button
              type="button"
              className="btn btn-secondary btn-sm"
              onClick={() => downloadCsvExport(token, business.id, 'products')}
            >
              Export Products CSV
            </button>
            <button
              type="button"
              className="btn btn-secondary btn-sm"
              onClick={() => downloadCsvExport(token, business.id, 'sales')}
            >
              Export Sales CSV
            </button>
            <button
              type="button"
              className="btn btn-secondary btn-sm"
              onClick={() => downloadCsvExport(token, business.id, 'expenses')}
            >
              Export Expenses CSV
            </button>
            <label className="btn btn-primary btn-sm">
              Import Expenses CSV
              <input type="file" accept=".csv" hidden onChange={handleCsvUpload} />
            </label>
          </div>
        </div>
      </div>

      {Object.keys(results).length > 0 && (
        <div className="card">
          <h3>Model Outputs</h3>
          <div className="grid-2">
            {Object.entries(results).map(([key, value]) => (
              <div key={key} className="panel-subtle">
                <h4 style={{ textTransform: 'capitalize', marginTop: 0 }}>{key} Prediction</h4>
                <pre className="json-output">{JSON.stringify(value, null, 2)}</pre>
              </div>
            ))}
          </div>
        </div>
      )}
    </div>
  );
}
