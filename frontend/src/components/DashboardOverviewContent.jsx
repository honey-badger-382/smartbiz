import React, { useEffect, useState } from 'react';
import { Link } from 'react-router-dom';
import {
  Area,
  AreaChart,
  CartesianGrid,
  ResponsiveContainer,
  Tooltip,
  XAxis,
  YAxis,
} from 'recharts';
import { useAuth } from '../context/AuthContext';
import { useLanguage } from '../context/LanguageContext';
import { getDashboardSummary } from '../services/operationsApi';

export default function DashboardOverviewContent({ business, basePath, accentColor = '#2563eb' }) {
  const { token } = useAuth();
  const { t } = useLanguage();
  const [summary, setSummary] = useState(null);
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState('');

  useEffect(() => {
    let active = true;
    async function load() {
      setLoading(true);
      setError('');
      try {
        const data = await getDashboardSummary(token, business.id);
        if (active) setSummary(data);
      } catch (err) {
        if (active) setError(err.message || 'Failed to load dashboard metrics');
      } finally {
        if (active) setLoading(false);
      }
    }
    load();
    return () => {
      active = false;
    };
  }, [token, business.id]);

  const profitSeries = summary?.monthlyProfitGraph || summary?.monthlyProfitSeries || [];

  return (
    <div className="panel-stack">
      <div className="card">
        <div className="panel-header-row">
          <div>
            <span className="badge">
              {business.businessType === 'BAKERY' ? 'Bakery Operations' : 'Stationery Operations'}
            </span>
            <h1 className="page-title" style={{ marginTop: '0.35rem' }}>
              {business.shopName || business.name}
            </h1>
            <p className="muted">
              {[business.localArea, business.district, business.state, business.pinCode]
                .filter(Boolean)
                .join(', ') || business.address || 'Active SmartBiz Shop'}
            </p>
          </div>
          {business.shopImage && (
            <img src={business.shopImage} alt={business.name} className="dashboard-shop-thumb" />
          )}
        </div>

        {error && <div className="alert alert-error">{error}</div>}

        {loading ? (
          <p className="muted">{t('common.loading')}</p>
        ) : summary ? (
          <>
            <div className="stats-grid">
              <div className="stat-box">
                <span className="stat-label">{t('dashboard.totalSales')}</span>
                <strong className="stat-value">
                  ₹{Number(summary.totalSales ?? summary.totalRevenue ?? 0).toFixed(2)}
                </strong>
              </div>
              <div className="stat-box">
                <span className="stat-label">{t('dashboard.totalExpenses')}</span>
                <strong className="stat-value">
                  ₹{Number(summary.totalExpenses ?? 0).toFixed(2)}
                </strong>
              </div>
              <div className="stat-box">
                <span className="stat-label">{t('dashboard.profit')}</span>
                <strong
                  className="stat-value"
                  style={{
                    color:
                      Number(summary.netProfit ?? summary.profit ?? 0) >= 0
                        ? '#059669'
                        : '#dc2626',
                  }}
                >
                  ₹{Number(summary.netProfit ?? summary.profit ?? 0).toFixed(2)}
                </strong>
              </div>
              <div className="stat-box">
                <span className="stat-label">{t('dashboard.previousDaySales')}</span>
                <strong className="stat-value">
                  ₹{Number(summary.previousDaySales ?? 0).toFixed(2)}
                </strong>
              </div>
              <div className="stat-box">
                <span className="stat-label">{t('dashboard.remainingInventory')}</span>
                <strong className="stat-value">
                  {summary.remainingInventoryUnits ?? summary.remainingInventory ?? summary.totalStockUnits ?? 0} units
                </strong>
              </div>
              <div className="stat-box">
                <span className="stat-label">{t('dashboard.lowStock')}</span>
                <strong className="stat-value" style={{ color: '#d97706' }}>
                  {summary.lowStockCount ?? 0} ({summary.outOfStockCount ?? 0} out)
                </strong>
              </div>
            </div>

            <div className="panel-subtle" style={{ marginTop: '1.25rem' }}>
              <h3 style={{ marginTop: 0 }}>{t('dashboard.monthlyProfitGraph')}</h3>
              {profitSeries.length === 0 ? (
                <p className="muted">No monthly sales/expense history yet.</p>
              ) : (
                <div style={{ width: '100%', height: 260 }}>
                  <ResponsiveContainer>
                    <AreaChart data={profitSeries}>
                      <CartesianGrid strokeDasharray="3 3" />
                      <XAxis dataKey="month" />
                      <YAxis />
                      <Tooltip />
                      <Area
                        type="monotone"
                        dataKey="netProfit"
                        name="Net Profit (₹)"
                        stroke={accentColor}
                        fill={accentColor}
                        fillOpacity={0.18}
                      />
                    </AreaChart>
                  </ResponsiveContainer>
                </div>
              )}
            </div>
          </>
        ) : null}
      </div>

      <div className="daily-updates-cta-card">
        <div>
          <span className="badge badge-light">Daily Operations</span>
          <h2 style={{ margin: '0.35rem 0' }}>{t('modules.dailyUpdates')}</h2>
          <p style={{ margin: 0, opacity: 0.92 }}>
            Record today&apos;s products sold, quantities, prices, and daily expenses in one place
            with automatic duplicate prevention.
          </p>
        </div>
        <Link to={`${basePath}/daily-updates`} className="btn btn-light btn-lg">
          Open Daily Updates →
        </Link>
      </div>
    </div>
  );
}
