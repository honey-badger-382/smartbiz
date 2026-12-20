import { useState } from 'react';
import { Link, NavLink, useNavigate } from 'react-router-dom';
import { useBusinesses } from '../context/BusinessContext';

export default function Sidebar({ business, modules, basePath, isOpen, onClose }) {
  const { businesses, chooseBusiness } = useBusinesses();
  const navigate = useNavigate();
  const [switching, setSwitching] = useState(false);

  const isBakery = business.businessType === 'BAKERY';

  async function handleSwitchBusiness(e) {
    const nextId = Number(e.target.value);
    if (!nextId || nextId === business.id) {
      return;
    }
    setSwitching(true);
    try {
      const chosen = await chooseBusiness(nextId);
      onClose?.();
      navigate(chosen.dashboardRoute);
    } finally {
      setSwitching(false);
    }
  }

  return (
    <>
      {isOpen && <div className="sidebar-backdrop" onClick={onClose} aria-hidden="true" />}

      <aside
        className={`dashboard-sidebar ${isBakery ? 'sidebar-bakery' : 'sidebar-stationery'} ${
          isOpen ? 'sidebar-open' : ''
        }`}
        aria-label={`${isBakery ? 'Bakery' : 'Stationery'} Dashboard Navigation`}
      >
        <div className="sidebar-top">
          <div className="sidebar-brand-row">
            <div>
              <span className={`badge ${isBakery ? 'badge-bakery' : 'badge-stationery'}`}>
                {business.businessType}
              </span>
              <h2 className="sidebar-business-name">{business.name}</h2>
            </div>
            <button
              type="button"
              className="btn btn-outline sidebar-close-btn"
              onClick={onClose}
              aria-label="Close navigation menu"
            >
              ✕
            </button>
          </div>

          <div className="sidebar-switcher">
            <label htmlFor="sidebar-business-select" className="sidebar-label">
              Switch Business
            </label>
            <select
              id="sidebar-business-select"
              value={business.id}
              onChange={handleSwitchBusiness}
              disabled={switching || businesses.length <= 1}
            >
              {(businesses.length > 0 ? businesses : [business]).map((item) => (
                <option key={item.id} value={item.id}>
                  {item.name} ({item.businessType})
                </option>
              ))}
            </select>
          </div>
        </div>

        <nav className="sidebar-nav">
          <span className="sidebar-section-label">Dashboard</span>
          <NavLink
            to={basePath}
            end
            onClick={onClose}
            className={({ isActive }) =>
              `sidebar-link ${isActive ? 'sidebar-link-active' : ''}`
            }
          >
            <span>Overview</span>
            <span className="sidebar-link-tag">Live</span>
          </NavLink>

          <span className="sidebar-section-label">
            {isBakery ? 'Bakery Modules' : 'Stationery Modules'}
          </span>
          {modules.map((mod, idx) => (
            <NavLink
              key={mod.slug}
              to={`${basePath}/${mod.slug}`}
              onClick={onClose}
              className={({ isActive }) =>
                `sidebar-link ${isActive ? 'sidebar-link-active' : ''}`
              }
            >
              <span>
                {idx + 1}. {mod.name}
              </span>
              <span className={`sidebar-link-tag ${mod.live ? '' : 'sidebar-link-tag-planned'}`}>
                {mod.live ? 'Live' : 'Planned'}
              </span>
            </NavLink>
          ))}
        </nav>

        <div className="sidebar-footer">
          <Link to="/businesses" className="btn btn-outline btn-full" onClick={onClose}>
            All Businesses
          </Link>
          <Link to={`/businesses/${business.id}/edit`} className="btn btn-outline btn-full" onClick={onClose}>
            Edit Business Info
          </Link>
        </div>
      </aside>
    </>
  );
}
