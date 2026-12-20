import React from 'react';
import { Link } from 'react-router-dom';
import { useLanguage } from '../context/LanguageContext';

export default function AboutPage() {
  const { t } = useLanguage();

  return (
    <div className="page-container">
      <div className="card">
        <span className="badge">SmartBiz Platform</span>
        <h1 className="page-title">{t('nav.about')}</h1>
        <p className="muted" style={{ fontSize: '1.05rem', lineHeight: 1.65 }}>
          SmartBiz is an integrated, multi-tenant retail operations and AI forecasting platform built for
          local Bakery and Stationery businesses. It unifies inventory, daily sales &amp; expenses,
          purchase ledgers, profit &amp; loss reporting, and business-specific machine learning models
          under a single centralized PostgreSQL database.
        </p>

        <div className="grid-2" style={{ marginTop: '1.5rem' }}>
          <div className="panel-subtle">
            <h3>Bakery Intelligence</h3>
            <p className="muted">
              Tracks daily baked goods production, stock-on-hand, sales velocity, and time-series
              demand forecasting tailored for perishable bakery items.
            </p>
          </div>
          <div className="panel-subtle">
            <h3>Stationery Intelligence</h3>
            <p className="muted">
              Powered by SmartBiz ML v1.1.0 with 6 dedicated prediction services: Next-Month Stock
              Requirement, Product Performance &amp; Removal Advice, Monthly Financial Forecast, Stock
              Completion Days, Selling-Price Review, and Market-Price Forecast.
            </p>
          </div>
        </div>

        <div style={{ marginTop: '1.5rem' }}>
          <Link to="/businesses" className="btn btn-primary">
            {t('nav.home')}
          </Link>
        </div>
      </div>
    </div>
  );
}
