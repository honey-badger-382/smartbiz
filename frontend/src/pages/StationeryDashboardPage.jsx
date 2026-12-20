import { useState } from 'react';
import { Link, useParams } from 'react-router-dom';
import DailyUpdatesPanel from '../components/DailyUpdatesPanel';
import DashboardLayout, { useDashboardBusiness } from '../components/DashboardLayout';
import DashboardOverviewContent from '../components/DashboardOverviewContent';
import ExpensesPanel from '../components/ExpensesPanel';
import InventoryManagementPanel from '../components/InventoryManagementPanel';
import LowStockAlertPanel from '../components/LowStockAlertPanel';
import NotificationsPanel from '../components/NotificationsPanel';
import ProductManagementPanel from '../components/ProductManagementPanel';
import ProfitLossPanel from '../components/ProfitLossPanel';
import PurchasesPanel from '../components/PurchasesPanel';
import ReportsPanel from '../components/ReportsPanel';
import SalesManagementPanel from '../components/SalesManagementPanel';
import StationeryMlPanel from '../components/StationeryMlPanel';
import { STATIONERY_MODULES } from '../config/dashboardModules';

export default function StationeryDashboardPage() {
  const { businessId, moduleSlug } = useParams();
  const [refreshKey, setRefreshKey] = useState(0);
  const { business, inventorySummary, loading, error } = useDashboardBusiness(
    businessId,
    refreshKey
  );

  if (loading) {
    return (
      <main className="page-container">
        <div className="card">Loading Stationery dashboard...</div>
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

  const basePath = `/dashboard/stationery/${business.id}`;
  const activeModule = moduleSlug ? STATIONERY_MODULES.find((m) => m.slug === moduleSlug) : null;
  const triggerRefresh = () => setRefreshKey((k) => k + 1);

  return (
    <DashboardLayout
      business={business}
      modules={STATIONERY_MODULES}
      basePath={basePath}
      themeClass="theme-stationery"
    >
      {!activeModule ? (
        <DashboardOverviewContent business={business} basePath={basePath} accentColor="#2563eb" />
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
      ) : activeModule.slug === 'stationery-ml' ? (
        <StationeryMlPanel business={business} />
      ) : activeModule.slug === 'low-stock-alert' ? (
        <LowStockAlertPanel business={business} inventorySummary={inventorySummary} />
      ) : activeModule.slug === 'notifications' ? (
        <NotificationsPanel business={business} />
      ) : (
        <ReportsPanel business={business} />
      )}
    </DashboardLayout>
  );
}
