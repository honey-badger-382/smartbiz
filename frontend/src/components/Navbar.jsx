import React from 'react';
import { Link, NavLink, useNavigate } from 'react-router-dom';
import { useAuth } from '../context/AuthContext';
import { useBusinesses } from '../context/BusinessContext';
import { useLanguage } from '../context/LanguageContext';
import { useTheme } from '../context/ThemeContext';

export default function Navbar() {
  const { user, isAuthenticated, logout } = useAuth();
  const { businesses, selectedBusiness, chooseBusiness, markActiveBusiness } = useBusinesses();
  const { language, setLanguage, t } = useLanguage();
  const { theme, toggleTheme } = useTheme();
  const navigate = useNavigate();

  async function handleLogout() {
    markActiveBusiness(null);
    await logout();
    navigate('/login');
  }

  async function handleBusinessSwitch(event) {
    const nextId = Number(event.target.value);
    const chosen = await chooseBusiness(nextId);
    if (chosen) {
      navigate(chosen.dashboardRoute || `/dashboard/${chosen.businessType.toLowerCase()}/${chosen.id}`);
    }
  }

  const homeTarget = selectedBusiness
    ? selectedBusiness.dashboardRoute
    : isAuthenticated
      ? '/businesses'
      : '/login';

  const initials = (user?.fullName || user?.email || 'SB')
    .split(/\s+/)
    .map((p) => p[0])
    .join('')
    .slice(0, 2)
    .toUpperCase();

  return (
    <header className="navbar">
      <div className="navbar-inner">
        <div className="navbar-left-cluster">
          <Link to={homeTarget} className="brand">
            <img src="/smartbiz-logo.jpg" alt="SmartBiz Logo" className="brand-logo-img" />
            <span className="brand-text">SmartBiz</span>
          </Link>

          {isAuthenticated && user && (
            <Link to="/account" className="owner-profile-pill" title={t('nav.account')}>
              {user.profilePhoto ? (
                <img src={user.profilePhoto} alt={user.fullName} className="owner-avatar-img" />
              ) : (
                <span className="owner-avatar-initials">{initials}</span>
              )}
              <span className="owner-profile-meta">
                <strong>{user.fullName}</strong>
                <small>{t('nav.account')}</small>
              </span>
            </Link>
          )}
        </div>

        <nav className="nav-links" aria-label="Main navigation">
          <NavLink
            to={homeTarget}
            end
            className={({ isActive }) => `nav-link ${isActive ? 'nav-link-active' : ''}`}
          >
            {t('nav.home')}
          </NavLink>
          <NavLink
            to="/about"
            className={({ isActive }) => `nav-link ${isActive ? 'nav-link-active' : ''}`}
          >
            {t('nav.about')}
          </NavLink>
          <NavLink
            to="/contact"
            className={({ isActive }) => `nav-link ${isActive ? 'nav-link-active' : ''}`}
          >
            {t('nav.contact')}
          </NavLink>

          <select
            aria-label="Language"
            className="nav-select nav-lang-select"
            value={language}
            onChange={(e) => setLanguage(e.target.value)}
          >
            <option value="en">English</option>
            <option value="te">తెలుగు</option>
            <option value="hi">हिन्दी</option>
          </select>

          {isAuthenticated ? (
            <>
              <NavLink
                to="/businesses"
                end
                className={({ isActive }) => `nav-link ${isActive ? 'nav-link-active' : ''}`}
              >
                {t('nav.businesses')}
              </NavLink>
              <NavLink
                to="/businesses/new"
                className={({ isActive }) => `nav-link ${isActive ? 'nav-link-active' : ''}`}
              >
                {t('nav.registerBusiness')}
              </NavLink>
              {businesses.length > 0 && (
                <select
                  aria-label="Switch active business"
                  className="nav-select"
                  value={selectedBusiness?.id || ''}
                  onChange={handleBusinessSwitch}
                >
                  <option value="" disabled>
                    Select business...
                  </option>
                  {businesses.map((biz) => (
                    <option key={biz.id} value={biz.id}>
                      {biz.name} ({biz.businessType})
                    </option>
                  ))}
                </select>
              )}
              <button
                type="button"
                className="btn btn-secondary btn-sm theme-toggle-btn"
                onClick={toggleTheme}
                aria-label="Toggle light or dark mode"
                title={theme === 'dark' ? 'Switch to Light Mode' : 'Switch to Dark Mode'}
              >
                {theme === 'dark' ? '☀️ Light' : '🌙 Dark'}
              </button>
              <button type="button" className="btn btn-secondary btn-sm" onClick={handleLogout}>
                {t('nav.logout')}
              </button>
            </>
          ) : (
            <>
              <NavLink
                to="/login"
                className={({ isActive }) => `nav-link ${isActive ? 'nav-link-active' : ''}`}
              >
                {t('nav.login')}
              </NavLink>
              <Link to="/register" className="btn btn-primary btn-sm">
                {t('nav.register')}
              </Link>
            </>
          )}
        </nav>
      </div>
    </header>
  );
}
