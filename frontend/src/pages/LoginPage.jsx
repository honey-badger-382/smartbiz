import React, { useState } from 'react';
import { Link, useLocation, useNavigate } from 'react-router-dom';
import { useAuth } from '../context/AuthContext';
import { useLanguage } from '../context/LanguageContext';

export default function LoginPage() {
  const { login } = useAuth();
  const { t } = useLanguage();
  const navigate = useNavigate();
  const location = useLocation();

  const [email, setEmail] = useState('');
  const [password, setPassword] = useState('');
  const [showPassword, setShowPassword] = useState(false);
  const [error, setError] = useState('');
  const [submitting, setSubmitting] = useState(false);

  async function handleSubmit(e) {
    e.preventDefault();
    setError('');
    if (!email.trim() || !password) {
      setError('Please enter both email and password.');
      return;
    }
    setSubmitting(true);
    try {
      await login({ email: email.trim(), password });
      const nextRoute = location.state?.from?.pathname || '/businesses';
      navigate(nextRoute, { replace: true });
    } catch (err) {
      setError(err.message || 'Invalid email or password');
    } finally {
      setSubmitting(false);
    }
  }

  return (
    <div className="login-split-page">
      <div className="login-visual-panel">
        <div className="login-visual-content">
          <span className="badge badge-light">SmartBiz Operations &amp; AI</span>
          <h2>Run Your Bakery &amp; Stationery Shop with Confidence</h2>
          <p>
            Track daily sales, purchases, expenses, inventory health, and AI-powered demand &amp;
            pricing forecasts from one unified workspace.
          </p>
          <svg
            viewBox="0 0 420 240"
            className="login-illustration"
            role="img"
            aria-label="SmartBiz store analytics illustration"
          >
            <rect x="16" y="20" width="388" height="200" rx="18" fill="rgba(255,255,255,0.12)" />
            <rect x="38" y="46" width="160" height="72" rx="10" fill="rgba(255,255,255,0.18)" />
            <rect x="216" y="46" width="166" height="72" rx="10" fill="rgba(255,255,255,0.18)" />
            <path
              d="M44 185 L110 155 L176 168 L242 132 L308 144 L374 102"
              fill="none"
              stroke="#34d399"
              strokeWidth="5"
              strokeLinecap="round"
            />
            <circle cx="110" cy="155" r="5" fill="#fff" />
            <circle cx="242" cy="132" r="5" fill="#fff" />
            <circle cx="374" cy="102" r="6" fill="#34d399" />
            <text x="52" y="76" fill="#fff" fontSize="13" fontWeight="600">
              Bakery &amp; Stationery
            </text>
            <text x="52" y="98" fill="#cbd5e1" fontSize="11">
              Live Stock + Daily Updates
            </text>
            <text x="230" y="76" fill="#fff" fontSize="13" fontWeight="600">
              AI Forecast Engine
            </text>
            <text x="230" y="98" fill="#cbd5e1" fontSize="11">
              Stock, P&amp;L &amp; Price Advice
            </text>
          </svg>
        </div>
      </div>

      <div className="login-form-panel">
        <div className="card login-card">
          <h1 className="page-title">{t('auth.loginTitle')}</h1>
          <p className="muted">Sign in to manage your SmartBiz shop and dashboards.</p>

          {error && <div className="alert alert-error">{error}</div>}

          <form onSubmit={handleSubmit} className="form-stack">
            <label className="form-field">
              <span>{t('auth.email')}</span>
              <input
                type="email"
                required
                value={email}
                onChange={(e) => setEmail(e.target.value)}
                placeholder="owner@smartbiz.local"
                autoComplete="email"
              />
            </label>

            <label className="form-field">
              <span>{t('auth.loginPassword')}</span>
              <div className="password-input-wrap">
                <input
                  type={showPassword ? 'text' : 'password'}
                  required
                  value={password}
                  onChange={(e) => setPassword(e.target.value)}
                  placeholder="Enter your password"
                  autoComplete="current-password"
                />
                <button
                  type="button"
                  className="password-toggle-btn"
                  onClick={() => setShowPassword((prev) => !prev)}
                >
                  {showPassword ? 'Hide' : 'Show'}
                </button>
              </div>
            </label>

            <button type="submit" className="btn btn-primary btn-lg" disabled={submitting}>
              {submitting ? t('common.loading') : t('auth.signIn')}
            </button>
          </form>

          <p className="muted" style={{ marginTop: '1.25rem' }}>
            {t('auth.noAccount')} <Link to="/register">{t('nav.register')}</Link>
          </p>
        </div>
      </div>
    </div>
  );
}
