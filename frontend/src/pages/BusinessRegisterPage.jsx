import { useState } from 'react';
import { Link, useLocation, useNavigate } from 'react-router-dom';
import BusinessForm from '../components/BusinessForm';
import { useBusinesses } from '../context/BusinessContext';

export default function BusinessRegisterPage() {
  const { addBusiness } = useBusinesses();
  const navigate = useNavigate();
  const location = useLocation();
  const [showWelcome, setShowWelcome] = useState(Boolean(location.state?.welcomeNotification));
  const welcomeInfo = location.state?.welcomeNotification;

  async function handleCreate(payload) {
    const created = await addBusiness(payload);
    navigate('/businesses', {
      state: {
        notice: `Registered "${created.name}" (${created.businessType}) successfully! Select it below to open its dashboard or register another business.`,
      },
    });
  }

  return (
    <main className="form-container">
      {showWelcome && welcomeInfo && (
        <div
          className="alert alert-success"
          role="status"
          style={{
            display: 'flex',
            justifyContent: 'space-between',
            alignItems: 'flex-start',
            gap: '12px',
            marginBottom: '16px',
          }}
        >
          <div>
            <strong style={{ display: 'block', marginBottom: '4px' }}>
              Registration Notification — Welcome to SmartBiz!
            </strong>
            <span>
              Dear <strong>{welcomeInfo.fullName}</strong>, thank you for registering with{' '}
              <strong>SmartBiz</strong>. Your owner account ({welcomeInfo.email}) has been
              successfully created. Please complete your business setup below to access your
              dashboard. For assistance, contact{' '}
              <a
                href="mailto:supportsmartbiz.local@gmail.com"
                style={{ color: '#1d4ed8', textDecoration: 'underline' }}
              >
                supportsmartbiz.local@gmail.com
              </a>{' '}
              or call 6301945266 / 6303853331.
            </span>
          </div>
          <button
            type="button"
            className="btn btn-secondary btn-sm"
            onClick={() => setShowWelcome(false)}
          >
            Dismiss
          </button>
        </div>
      )}

      <header className="header">
        <div>
          <h1>Register a Business</h1>
          <p className="subtitle">
            Add a Bakery or Stationery store under your SmartBiz owner account.
          </p>
        </div>
        <Link to="/businesses" className="btn btn-outline">
          Back to My Businesses
        </Link>
      </header>

      <section className="card">
        <BusinessForm
          submitLabel="Register Business"
          submittingLabel="Registering..."
          onSubmit={handleCreate}
          onCancel={() => navigate('/businesses')}
        />
      </section>
    </main>
  );
}
