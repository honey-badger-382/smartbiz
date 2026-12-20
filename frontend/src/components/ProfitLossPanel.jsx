import React, { useEffect, useState } from 'react';
import {
  Bar,
  BarChart,
  CartesianGrid,
  Legend,
  ResponsiveContainer,
  Tooltip,
  XAxis,
  YAxis,
} from 'recharts';
import { useAuth } from '../context/AuthContext';
import { useLanguage } from '../context/LanguageContext';
import { downloadCsvExport, getProfitLoss } from '../services/operationsApi';

export default function ProfitLossPanel({ business }) {
  const { token } = useAuth();
  const { t } = useLanguage();
  const [fromDate, setFromDate] = useState('');
  const [toDate, setToDate] = useState('');
  const [report, setReport] = useState(null);
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState('');

  async function loadReport() {
    setLoading(true);
    setError('');
    try {
      const data = await getProfitLoss(token, business.id, fromDate, toDate);
      setReport(data);
    } catch (err) {
      setError(err.message || 'Failed to load Profit & Loss report');
    } finally {
      setLoading(false);
    }
  }

  useEffect(() => {
    loadReport();
  }, [business.id]);

  return (
    <div className="panel-stack">
      <div className="card">
        <div className="panel-header-row">
          <div>
            <h2>{t('modules.profitLoss')}</h2>
            <p className="muted">
              Verified revenue, cost of goods sold, gross profit, operating expenses, and net profit.
            </p>
          </div>
          <div className="action-cell">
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
          </div>
        </div>

        <div className="filter-bar">
          <label className="form-field">
            <span>From</span>
            <input type="date" value={fromDate} onChange={(e) => setFromDate(e.target.value)} />
          </label>
          <label className="form-field">
            <span>To</span>
            <input type="date" value={toDate} onChange={(e) => setToDate(e.target.value)} />
          </label>
          <button type="button" className="btn btn-primary" onClick={loadReport}>
            Apply Range
          </button>
        </div>

        {error && <div className="alert alert-error">{error}</div>}

        {loading ? (
          <p className="muted">{t('common.loading')}</p>
        ) : report ? (
          <>
            <div className="stats-grid">
              <div className="stat-box">
                <span className="stat-label">Total Revenue</span>
                <strong className="stat-value">₹{Number(report.salesRevenue ?? report.totalRevenue ?? 0).toFixed(2)}</strong>
              </div>
              <div className="stat-box">
                <span className="stat-label">COGS</span>
                <strong className="stat-value">₹{Number(report.cogs || 0).toFixed(2)}</strong>
              </div>
              <div className="stat-box">
                <span className="stat-label">Gross Profit</span>
                <strong className="stat-value">₹{Number(report.grossProfit || 0).toFixed(2)}</strong>
              </div>
              <div className="stat-box">
                <span className="stat-label">Total Expenses</span>
                <strong className="stat-value">₹{Number(report.operatingExpenses ?? report.totalExpenses ?? 0).toFixed(2)}</strong>
              </div>
              <div className="stat-box">
                <span className="stat-label">Net Profit</span>
                <strong
                  className="stat-value"
                  style={{ color: Number(report.netProfit || 0) >= 0 ? '#059669' : '#dc2626' }}
                >
                  ₹{Number(report.netProfit || 0).toFixed(2)}
                </strong>
              </div>
            </div>

            {Array.isArray(report.monthlyBreakdown) && report.monthlyBreakdown.length > 0 && (
              <div style={{ width: '100%', height: 320, marginTop: '1.5rem' }}>
                <ResponsiveContainer>
                  <BarChart data={report.monthlyBreakdown}>
                    <CartesianGrid strokeDasharray="3 3" />
                    <XAxis dataKey="month" />
                    <YAxis />
                    <Tooltip />
                    <Legend />
                    <Bar dataKey="revenue" name="Revenue (₹)" fill="#2563eb" />
                    <Bar dataKey="expenses" name="Expenses (₹)" fill="#f59e0b" />
                    <Bar dataKey="profit" name="Net Profit (₹)" fill="#10b981" />
                  </BarChart>
                </ResponsiveContainer>
              </div>
            )}
          </>
        ) : null}
      </div>
    </div>
  );
}
