import { useState } from 'react';
import { Link, useLocation, useNavigate } from 'react-router-dom';
import { useBusinesses } from '../context/BusinessContext';

export default function BusinessesPage() {
  const {
    businesses,
    selectedBusiness,
    loadingBusinesses,
    businessError,
    refreshBusinesses,
    chooseBusiness,
    removeBusiness,
  } = useBusinesses();

  const navigate = useNavigate();
  const location = useLocation();
  const [selectingId, setSelectingId] = useState(null);
  const [confirmDeleteId, setConfirmDeleteId] = useState(null);
  const [deletingId, setDeletingId] = useState(null);
  const [actionError, setActionError] = useState('');
  const [notice, setNotice] = useState(location.state?.notice || '');

  async function handleSelect(business) {
    setActionError('');
    setSelectingId(business.id);
    try {
      const selected = await chooseBusiness(business.id);
      navigate(selected.dashboardRoute);
    } catch (err) {
      setActionError(err.message);
    } finally {
      setSelectingId(null);
    }
  }

  async function handleDelete(business) {
    setActionError('');
    setNotice('');
    setDeletingId(business.id);
    try {
      await removeBusiness(business.id);
      setConfirmDeleteId(null);
      setNotice(`Removed "${business.name}".`);
    } catch (err) {
      setActionError(err.message);
    } finally {
      setDeletingId(null);
    }
  }

  const bakeryCount = businesses.filter((b) => b.businessType === 'BAKERY').length;
  const stationeryCount = businesses.filter((b) => b.businessType === 'STATIONERY').length;

  return (
    <main className="container">
      <header className="header">
        <div>
          <h1>My Businesses</h1>
          <p className="subtitle">
            Select a business to open its dedicated dashboard, or register additional Bakery and Stationery stores.
          </p>
        </div>
        <div className="header-actions">
          <button
            type="button"
            className="btn btn-outline"
            onClick={refreshBusinesses}
            disabled={loadingBusinesses}
          >
            {loadingBusinesses ? 'Refreshing...' : 'Refresh'}
          </button>
          <Link to="/businesses/new" className="btn">
            + Register New Business
          </Link>
        </div>
      </header>

      {notice && <div className="alert alert-success">{notice}</div>}
      {(businessError || actionError) && (
        <div className="alert alert-error">{actionError || businessError}</div>
      )}

      {businesses.length > 0 && (
        <section className="stats-bar" aria-label="Business Summary">
          <div className="stat-pill">
            <span className="stat-label">Total Businesses</span>
            <strong>{businesses.length}</strong>
          </div>
          <div className="stat-pill">
            <span className="stat-label">Bakeries</span>
            <strong>{bakeryCount}</strong>
          </div>
          <div className="stat-pill">
            <span className="stat-label">Stationery Stores</span>
            <strong>{stationeryCount}</strong>
          </div>
        </section>
      )}

      {loadingBusinesses && businesses.length === 0 ? (
        <div className="card">Loading your businesses...</div>
      ) : businesses.length === 0 ? (
        <section className="card empty-state">
          <h2>No businesses registered yet</h2>
          <p className="subtitle">
            Create your first Bakery or Stationery business to unlock its management dashboard.
          </p>
          <div className="empty-state-actions">
            <Link to="/businesses/new" className="btn">
              Register Your First Business
            </Link>
          </div>
        </section>
      ) : (
        <section className="grid">
          {businesses.map((business) => {
            const isSelected = selectedBusiness?.id === business.id;
            const isBakery = business.businessType === 'BAKERY';
            const isConfirmingDelete = confirmDeleteId === business.id;

            return (
              <article
                key={business.id}
                className={`card business-card ${isSelected ? 'business-card-selected' : ''}`}
              >
                <div className="card-header">
                  <div>
                    <h2 className="card-title">{business.name}</h2>
                    {isSelected && <span className="active-tag">Currently Selected</span>}
                  </div>
                  <span className={`badge ${isBakery ? 'badge-bakery' : 'badge-stationery'}`}>
                    {business.businessType}
                  </span>
                </div>

                <p className="business-desc">
                  {business.description || 'No description provided.'}
                </p>

                <dl className="business-meta-list">
                  <div>
                    <dt>Address</dt>
                    <dd>{business.address || '—'}</dd>
                  </div>
                  <div>
                    <dt>Phone</dt>
                    <dd>{business.phone || '—'}</dd>
                  </div>
                  <div>
                    <dt>Dashboard</dt>
                    <dd className="mono-text">{business.dashboardRoute}</dd>
                  </div>
                </dl>

                <div className="business-card-actions">
                  <button
                    type="button"
                    className="btn btn-full"
                    disabled={selectingId === business.id}
                    onClick={() => handleSelect(business)}
                  >
                    {selectingId === business.id
                      ? 'Opening Dashboard...'
                      : `Select ${isBakery ? 'Bakery' : 'Stationery'} & Open Dashboard`}
                  </button>

                  <div className="secondary-actions">
                    <Link to={`/businesses/${business.id}/edit`} className="btn btn-outline">
                      Edit Details
                    </Link>

                    {isConfirmingDelete ? (
                      <div className="confirm-inline">
                        <button
                          type="button"
                          className="btn btn-sm btn-danger"
                          disabled={deletingId === business.id}
                          onClick={() => handleDelete(business)}
                        >
                          {deletingId === business.id ? 'Deleting...' : 'Confirm'}
                        </button>
                        <button
                          type="button"
                          className="btn btn-outline"
                          disabled={deletingId === business.id}
                          onClick={() => setConfirmDeleteId(null)}
                        >
                          Cancel
                        </button>
                      </div>
                    ) : (
                      <button
                        type="button"
                        className="btn btn-outline btn-outline-danger"
                        onClick={() => setConfirmDeleteId(business.id)}
                      >
                        Delete
                      </button>
                    )}
                  </div>
                </div>
              </article>
            );
          })}
        </section>
      )}
    </main>
  );
}
