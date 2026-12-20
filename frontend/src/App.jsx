import { BrowserRouter, Navigate, Route, Routes } from 'react-router-dom';
import Navbar from './components/Navbar';
import ProtectedRoute from './components/ProtectedRoute';
import { AuthProvider } from './context/AuthContext';
import { BusinessProvider } from './context/BusinessContext';
import { LanguageProvider } from './context/LanguageContext';
import { ThemeProvider } from './context/ThemeContext';
import AboutPage from './pages/AboutPage';
import AccountPage from './pages/AccountPage';
import BakeryDashboardPage from './pages/BakeryDashboardPage';
import BusinessEditPage from './pages/BusinessEditPage';
import BusinessesPage from './pages/BusinessesPage';
import BusinessRegisterPage from './pages/BusinessRegisterPage';
import ContactPage from './pages/ContactPage';
import HealthPage from './pages/HealthPage';
import LoginPage from './pages/LoginPage';
import RegisterPage from './pages/RegisterPage';
import StationeryDashboardPage from './pages/StationeryDashboardPage';
import TermsPage from './pages/TermsPage';

export default function App() {
  return (
    <BrowserRouter>
      <LanguageProvider>
        <AuthProvider>
          <ThemeProvider>
            <BusinessProvider>
          <div className="app-shell">
            <Navbar />
            <main className="main-content">
              <Routes>
                <Route path="/" element={<Navigate to="/businesses" replace />} />
                <Route path="/register" element={<RegisterPage />} />
                <Route path="/login" element={<LoginPage />} />
                <Route path="/about" element={<AboutPage />} />
                <Route path="/contact" element={<ContactPage />} />
                <Route path="/terms" element={<TermsPage />} />
                <Route
                  path="/health"
                  element={
                    <ProtectedRoute>
                      <HealthPage />
                    </ProtectedRoute>
                  }
                />
                <Route
                  path="/account"
                  element={
                    <ProtectedRoute>
                      <AccountPage />
                    </ProtectedRoute>
                  }
                />
                <Route
                  path="/businesses"
                  element={
                    <ProtectedRoute>
                      <BusinessesPage />
                    </ProtectedRoute>
                  }
                />
                <Route
                  path="/businesses/new"
                  element={
                    <ProtectedRoute>
                      <BusinessRegisterPage />
                    </ProtectedRoute>
                  }
                />
                <Route
                  path="/businesses/:businessId/edit"
                  element={
                    <ProtectedRoute>
                      <BusinessEditPage />
                    </ProtectedRoute>
                  }
                />
                <Route
                  path="/dashboard/bakery/:businessId"
                  element={
                    <ProtectedRoute>
                      <BakeryDashboardPage />
                    </ProtectedRoute>
                  }
                />
                <Route
                  path="/dashboard/bakery/:businessId/:moduleSlug"
                  element={
                    <ProtectedRoute>
                      <BakeryDashboardPage />
                    </ProtectedRoute>
                  }
                />
                <Route
                  path="/dashboard/stationery/:businessId"
                  element={
                    <ProtectedRoute>
                      <StationeryDashboardPage />
                    </ProtectedRoute>
                  }
                />
                <Route
                  path="/dashboard/stationery/:businessId/:moduleSlug"
                  element={
                    <ProtectedRoute>
                      <StationeryDashboardPage />
                    </ProtectedRoute>
                  }
                />
                <Route path="*" element={<Navigate to="/businesses" replace />} />
              </Routes>
            </main>
          </div>
            </BusinessProvider>
          </ThemeProvider>
        </AuthProvider>
      </LanguageProvider>
    </BrowserRouter>
  );
}
