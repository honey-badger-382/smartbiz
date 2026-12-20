import { useState } from 'react';
import { Link, useParams } from 'react-router-dom';
import DailyUpdatesPanel from '../components/DailyUpdatesPanel';
import DashboardLayout, { useDashboardBusiness } from '../components/DashboardLayout';
import DashboardOverviewContent from '../components/DashboardOverviewContent';
import ExpensesPanel from '../components/ExpensesPanel';
import InventoryManagementPanel from '../components/InventoryManagementPanel';
import MlStockPredictionPanel from '../components/MlStockPredictionPanel';
import NotificationsPanel from '../components/NotificationsPanel';
import ProductManagementPanel from '../components/ProductManagementPanel';
import ProfitLossPanel from '../components/ProfitLossPanel';
import PurchasesPanel from '../components/PurchasesPanel';
import ReportsPanel from '../components/ReportsPanel';
import SalesManagementPanel from '../components/SalesManagementPanel';
import { BAKERY_MODULES } from '../config/dashboardModules';

export default function BakeryDashboardPage() {
  const { businessId, moduleSlug } = useParams();
  const [refreshKey, setRefreshKey] = useState(0);
  const { business, inventorySummary, loading, error } = useDashboardBusiness(
    businessId,
    refreshKey
  );

  if (loading) {
    return (
      <main className="page-container">
        <div className="card">Loading Bakery dashboard...</div>
      </main>
    );
  }

  if (error || !business) {
    return (
      <main className="page-container">
        <div className="card">
          <div className="alert alert-error">{error || 'Business not found.'}</div>
          <Link to="/businesses" className="btn btn-primary">
            Back to My Businesses
          </Link>
        </div>
      </main>
    );
  }

  const basePath = `/dashboard/bakery/${business.id}`;
  const activeModule = moduleSlug ? BAKERY_MODULES.find((m) => m.slug === moduleSlug) : null;
  const triggerRefresh = () => setRefreshKey((k) => k + 1);

  return (
    <DashboardLayout
      business={business}
      modules={BAKERY_MODULES}
      basePath={basePath}
      themeClass="theme-bakery"
    >
      {!activeModule ? (
        <DashboardOverviewContent business={business} basePath={basePath} accentColor="#d97706" />
      ) : activeModule.slug === 'products' ? (
        <ProductManagementPanel business={business} onProductsChanged={triggerRefresh} />
      ) : activeModule.slug === 'sales' ? (
        <SalesManagementPanel business={business} onSalesChanged={triggerRefresh} />
      ) : activeModule.slug === 'inventory' ? (
        <InventoryManagementPanel
          business={business}
          inventorySummary={inventorySummary}
          onInventoryChanged={triggerRefresh}
        />
      ) : activeModule.slug === 'purchases' ? (
        <PurchasesPanel business={business} />
      ) : activeModule.slug === 'expenses' ? (
        <ExpensesPanel business={business} />
      ) : activeModule.slug === 'profit-loss' ? (
        <ProfitLossPanel business={business} />
      ) : activeModule.slug === 'daily-updates' ? (
        <DailyUpdatesPanel business={business} onSaved={triggerRefresh} />
      ) : activeModule.slug === 'stock-prediction' ? (
        <MlStockPredictionPanel business={business} />
      ) : activeModule.slug === 'notifications' ? (
        <NotificationsPanel business={business} />
      ) : (
        <ReportsPanel business={business} />
      )}
    </DashboardLayout>
  );
}
