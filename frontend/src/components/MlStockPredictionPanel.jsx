import { useCallback, useEffect, useState } from 'react';
import { Link } from 'react-router-dom';
import { useAuth } from '../context/AuthContext';
import { listProducts } from '../services/productApi';
import { generatePrediction, listPredictions } from '../services/predictionApi';

function getTomorrowIso() {
  const tomorrow = new Date();
  tomorrow.setDate(tomorrow.getDate() + 1);
  return tomorrow.toISOString().slice(0, 10);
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

function DataSourceBadge({ dataSource }) {
  if (dataSource === 'REAL_SALES') {
    return <span className="badge badge-ok">Real Store Sales (RF)</span>;
  }
  if (dataSource === 'BASELINE_REAL_DATA') {
    return <span className="badge badge-stationery">Real Sales Baseline</span>;
  }
  if (dataSource === 'DEMO_SYNTHETIC') {
    return <span className="badge badge-planned">Demonstration Data</span>;
  }
  return <span className="badge badge-muted">Insufficient Data</span>;
}

export default function MlStockPredictionPanel({ business, basePath }) {
  const { token } = useAuth();

  const [products, setProducts] = useState([]);
  const [predictions, setPredictions] = useState([]);
  const [latestPrediction, setLatestPrediction] = useState(null);

  const [selectedProductId, setSelectedProductId] = useState('');
  const [targetDate, setTargetDate] = useState(getTomorrowIso);
  const [useDemoFallback, setUseDemoFallback] = useState(false);

  const [loading, setLoading] = useState(true);
  const [predicting, setPredicting] = useState(false);
  const [error, setError] = useState('');

  const loadData = useCallback(async () => {
    setLoading(true);
    setError('');
    try {
      const [activeProducts, savedPredictions] = await Promise.all([
        listProducts(token, business.id, { active: true }),
        listPredictions(token, business.id),
      ]);
      setProducts(activeProducts);
      setPredictions(savedPredictions);
      setLatestPrediction((prev) =>
        prev && prev.businessId === business.id ? prev : savedPredictions[0] || null
      );
      if (activeProducts.length > 0) {
        setSelectedProductId((prev) => prev || String(activeProducts[0].id));
      }
    } catch (err) {
      setError(err.message);
    } finally {
      setLoading(false);
    }
  }, [token, business.id]);

  useEffect(() => {
    setLatestPrediction(null);
    setSelectedProductId('');
    setError('');
    loadData();
  }, [business.id, loadData]);

  async function handlePredict(e) {
    e.preventDefault();
    setError('');
    const productId = Number(selectedProductId);
    if (!productId) {
      setError('Please select a bakery product.');
      return;
    }

    setPredicting(true);
    try {
      const result = await generatePrediction(token, business.id, productId, {
        targetDate,
        useDemoFallback,
        forceRetrain: false,
      });
      setLatestPrediction(result);
      setPredictions((prev) => [result, ...prev]);
    } catch (err) {
      setError(err.message);
    } finally {
      setPredicting(false);
    }
  }

  return (
    <section className="prediction-workspace">
      <div className="section-header-row">
        <div>
          <h2 className="section-title">Bakery ML Stock Prediction</h2>
          <p className="subtitle">
            Forecast upcoming daily demand with Python, Pandas &amp; Scikit-learn Random Forest using historical sales data.
          </p>
        </div>
        <div className="header-actions">
          <Link to={`${basePath}/sales`} className="btn btn-outline">
            Record Sales
          </Link>
          <Link to={`${basePath}/inventory`} className="btn btn-outline">
            View Inventory
          </Link>
        </div>
      </div>

      <div className="alert alert-info">
        <strong>Forecast Notice:</strong> Predictions are statistical estimates based on past
        sales patterns and are not guaranteed. Random Forest training requires at least 14 days
        of real sales; shorter histories use a simple moving-average baseline unless demonstration
        data is explicitly enabled below.
      </div>

      {error && <div className="alert alert-error">{error}</div>}

      <section className="card">
        <div className="card-header">
          <h3 className="card-title">Generate Daily Demand Forecast</h3>
          <span className="badge badge-bakery">Bakery Exclusive</span>
        </div>

        {loading && products.length === 0 ? (
          <p className="meta">Loading bakery products...</p>
        ) : products.length === 0 ? (
          <div className="empty-state compact-empty">
            <p className="subtitle">
              Add active bakery products first to generate ML demand predictions.
            </p>
            <Link to={`${basePath}/products`} className="btn">
              Go to Product Management
            </Link>
          </div>
        ) : (
          <form onSubmit={handlePredict} className="form">
            <div className="form-row">
              <label className="field">
                <span>Bakery Product *</span>
                <select
                  value={selectedProductId}
                  onChange={(e) => setSelectedProductId(e.target.value)}
                  required
                >
                  {products.map((product) => (
                    <option key={product.id} value={product.id}>
                      {product.name} (Current stock: {product.stockQuantity} {product.unit})
                    </option>
                  ))}
                </select>
              </label>

              <label className="field">
                <span>Target Forecast Date *</span>
                <input
                  type="date"
                  required
                  value={targetDate}
                  onChange={(e) => setTargetDate(e.target.value)}
                />
              </label>
            </div>

            <label className="checkbox-inline-filter">
              <input
                type="checkbox"
                checked={useDemoFallback}
                onChange={(e) => setUseDemoFallback(e.target.checked)}
              />
              <span>
                Use clearly labeled demonstration data if store has fewer than 14 days of real sales
              </span>
            </label>

            <div className="form-actions">
              <button type="submit" className="btn" disabled={predicting}>
                {predicting ? 'Running ML Forecast...' : 'Predict Demand & Stock Recommendation'}
              </button>
            </div>
          </form>
        )}
      </section>

      {latestPrediction && (
        <section
          className={`card prediction-result-card ${
            latestPrediction.demoData ? 'prediction-demo-border' : ''
          }`}
        >
          <div className="card-header">
            <div>
              <h3 className="card-title">
                Forecast Result: {latestPrediction.productName} ({latestPrediction.targetDate})
              </h3>
              <p className="meta">
                Model: <strong>{latestPrediction.modelName}</strong> · History used:{' '}
                {latestPrediction.historyDaysUsed} day(s)
              </p>
            </div>
            <DataSourceBadge dataSource={latestPrediction.dataSource} />
          </div>

          {latestPrediction.demoData && (
            <div className="alert alert-warning">
              <strong>Demonstration Data Used:</strong> This prediction was trained on synthetic
              sample bakery sales because real store history has fewer than 14 days. It does not
              represent real store sales.
            </div>
          )}

          <div className="summary-grid prediction-metrics-grid">
            <div className="summary-card">
              <span className="summary-label">Current Stock</span>
              <strong className="summary-value">
                {latestPrediction.currentStock} {latestPrediction.unit}
              </strong>
            </div>
            <div className="summary-card">
              <span className="summary-label">Predicted Demand</span>
              <strong className="summary-value">
                {latestPrediction.predictedDemand} {latestPrediction.unit}
              </strong>
            </div>
            <div className="summary-card">
              <span className="summary-label">Recommended Additional</span>
              <strong className="summary-value">
                +{latestPrediction.recommendedAdditionalUnits} {latestPrediction.unit}
              </strong>
            </div>
          </div>

          <div className="recommendation-banner">
            <strong>Recommendation:</strong> {latestPrediction.recommendationMessage}
          </div>

          {(latestPrediction.mae != null || latestPrediction.rmse != null) && (
            <div className="evaluation-row">
              <span>
                <strong>Model MAE:</strong> {Number(latestPrediction.mae).toFixed(2)} units
              </span>
              <span>
                <strong>Model RMSE:</strong> {Number(latestPrediction.rmse).toFixed(2)} units
              </span>
              {latestPrediction.baselineMae != null && (
                <span>
                  <strong>Baseline MAE:</strong>{' '}
                  {Number(latestPrediction.baselineMae).toFixed(2)} units
                </span>
              )}
            </div>
          )}

          <p className="table-sub-text">{latestPrediction.disclaimer}</p>
        </section>
      )}

      <section className="card">
        <div className="card-header">
          <h3 className="card-title">Saved Prediction History</h3>
          <span className="badge badge-muted">{predictions.length} Saved</span>
        </div>

        {predictions.length === 0 ? (
          <p className="meta">No predictions generated for {business.name} yet.</p>
        ) : (
          <div className="table-wrap">
            <table className="data-table">
              <thead>
                <tr>
                  <th>Product</th>
                  <th>Target Date</th>
                  <th>Current Stock</th>
                  <th>Predicted Demand</th>
                  <th>Recommendation</th>
                  <th>Data Source</th>
                  <th>MAE / RMSE</th>
                  <th>Created</th>
                </tr>
              </thead>
              <tbody>
                {predictions.map((pred) => (
                  <tr key={pred.id}>
                    <td className="table-primary-text">{pred.productName}</td>
                    <td>{pred.targetDate}</td>
                    <td>{pred.currentStock}</td>
                    <td className="table-primary-text">{pred.predictedDemand}</td>
                    <td>{pred.recommendationMessage}</td>
                    <td>
                      <DataSourceBadge dataSource={pred.dataSource} />
                    </td>
                    <td>
                      {pred.mae != null
                        ? `${Number(pred.mae).toFixed(2)} / ${Number(pred.rmse).toFixed(2)}`
                        : '—'}
                    </td>
                    <td>{formatDateTime(pred.createdAt)}</td>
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
