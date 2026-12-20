import { useEffect, useState } from 'react';
import { Link, useNavigate, useParams } from 'react-router-dom';
import BusinessForm from '../components/BusinessForm';
import { useAuth } from '../context/AuthContext';
import { useBusinesses } from '../context/BusinessContext';
import { getBusiness } from '../services/businessApi';

export default function BusinessEditPage() {
  const { businessId } = useParams();
  const { token } = useAuth();
  const { editBusiness } = useBusinesses();
  const navigate = useNavigate();

  const [business, setBusiness] = useState(null);
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState('');

  useEffect(() => {
    let active = true;
    async function load() {
      setLoading(true);
      setError('');
      try {
        const data = await getBusiness(token, businessId);
        if (active) {
          setBusiness(data);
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
    load();
    return () => {
      active = false;
    };
  }, [token, businessId]);

  async function handleUpdate(payload) {
    const updated = await editBusiness(business.id, payload);
    navigate('/businesses', {
      state: {
        notice: `Updated "${updated.name}" successfully.`,
      },
    });
  }

  return (
    <main className="form-container">
      <header className="header">
        <div>
          <h1>Edit Business Details</h1>
          <p className="subtitle">Update your Bakery or Stationery store profile.</p>
        </div>
        <Link to="/businesses" className="btn btn-outline">
          Back to My Businesses
        </Link>
      </header>

      {loading ? (
        <div className="card">Loading business details...</div>
      ) : error ? (
        <div className="card">
          <div className="alert alert-error">{error}</div>
          <Link to="/businesses" className="btn">
            Return to My Businesses
          </Link>
        </div>
      ) : (
        <section className="card">
          <BusinessForm
            initialValues={business}
            submitLabel="Save Changes"
            submittingLabel="Saving..."
            onSubmit={handleUpdate}
            onCancel={() => navigate('/businesses')}
          />
        </section>
      )}
    </main>
  );
}
