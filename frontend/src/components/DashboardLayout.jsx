import { useEffect, useState } from 'react';
import { Link } from 'react-router-dom';
import { useAuth } from '../context/AuthContext';
import { useBusinesses } from '../context/BusinessContext';
import { getBusiness } from '../services/businessApi';
import { getInventorySummary } from '../services/inventoryApi';
import Sidebar from './Sidebar';

export function useDashboardBusiness(businessId, refreshKey = '') {
  const { token } = useAuth();
  const { markActiveBusiness } = useBusinesses();

  const [business, setBusiness] = useState(null);
  const [inventorySummary, setInventorySummary] = useState(null);
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState('');

  useEffect(() => {
    let active = true;
    async function loadBusiness() {
      setLoading(true);
      setError('');
      try {
        const [data, summary] = await Promise.all([
          getBusiness(token, businessId),
          getInventorySummary(token, businessId).catch(() => null),
        ]);
        if (active) {
          setBusiness(data);
          setInventorySummary(summary);
          markActiveBusiness(data);
        }
      } catch (err) {
        if (active) {
          setError(err.message);
        }
      } finally {
        if (active) {
          setLoading(false);
        }
      }
    }
    loadBusiness();
    return () => {
      active = false;
    };
  }, [token, businessId, refreshKey, markActiveBusiness]);

  return { business, inventorySummary, loading, error };
}

export function ModulePendingCard({ business, mod, basePath }) {
  return (
    <section className="card module-pending-panel">
      <div className="card-header">
        <div>
          <span className="badge badge-planned">{mod.status}</span>
          <h2 className="module-pending-title">{mod.name}</h2>
        </div>
        <Link to={basePath} className="btn btn-outline">
          Back to Overview
        </Link>
      </div>

      <p className="subtitle">{mod.summary}</p>

      <div className="alert alert-info">
        <strong>Module Not Implemented Yet:</strong> This UI screen is a Phase 4 navigation
        placeholder for <strong>{business.name}</strong> ({business.businessType}). No fake
        backend data is generated here; live APIs will be connected in upcoming phases.
      </div>

      <div className="planned-list-box">
        <h3>Planned Scope for {business.businessType === 'BAKERY' ? 'Bakery' : 'Stationery'}</h3>
        <ul>
          {mod.plannedCapabilities.map((item) => (
            <li key={item}>{item}</li>
          ))}
        </ul>
      </div>
    </section>
  );
}

export default function DashboardLayout({ business, modules, basePath, themeClass, children }) {
  const [sidebarOpen, setSidebarOpen] = useState(false);

  return (
    <div className={`dashboard-shell ${themeClass}`}>
      <Sidebar
        business={business}
        modules={modules}
        basePath={basePath}
        isOpen={sidebarOpen}
        onClose={() => setSidebarOpen(false)}
      />

      <main className="dashboard-main">
        <div className="dashboard-mobile-bar">
          <button
            type="button"
            className="btn btn-outline"
            onClick={() => setSidebarOpen(true)}
          >
            ☰ {business.businessType === 'BAKERY' ? 'Bakery' : 'Stationery'} Modules
          </button>
          <span className="mobile-biz-name">{business.name}</span>
        </div>

        {children}
      </main>
    </div>
  );
}
