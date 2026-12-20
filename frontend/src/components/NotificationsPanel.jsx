import React, { useEffect, useState } from 'react';
import { useAuth } from '../context/AuthContext';
import { useLanguage } from '../context/LanguageContext';
import {
  listNotifications,
  markAllNotificationsRead,
  markNotificationRead,
  refreshNotifications,
} from '../services/operationsApi';

export default function NotificationsPanel({ business }) {
  const { token } = useAuth();
  const { t } = useLanguage();
  const [items, setItems] = useState([]);
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState('');

  async function loadNotifications() {
    setLoading(true);
    setError('');
    try {
      const data = await listNotifications(token, business.id);
      setItems(data || []);
    } catch (err) {
      setError(err.message || 'Failed to load notifications');
    } finally {
      setLoading(false);
    }
  }

  useEffect(() => {
    loadNotifications();
  }, [business.id]);

  async function handleRefreshStockAlerts() {
    try {
      await refreshNotifications(token, business.id);
      await loadNotifications();
    } catch (err) {
      setError(err.message || 'Failed to scan stock alerts');
    }
  }

  async function handleMarkRead(id) {
    try {
      await markNotificationRead(token, business.id, id);
      await loadNotifications();
    } catch (err) {
      setError(err.message || 'Failed to mark notification read');
    }
  }

  async function handleMarkAllRead() {
    try {
      await markAllNotificationsRead(token, business.id);
      await loadNotifications();
    } catch (err) {
      setError(err.message || 'Failed to mark all notifications read');
    }
  }

  return (
    <div className="card">
      <div className="panel-header-row">
        <div>
          <h2>{t('modules.notifications')}</h2>
          <p className="muted">Low-stock alerts, daily reminders, and system notifications.</p>
        </div>
        <div className="action-cell">
          <button type="button" className="btn btn-secondary btn-sm" onClick={handleRefreshStockAlerts}>
            Scan Low Stock
          </button>
          <button type="button" className="btn btn-yellow btn-sm" onClick={handleMarkAllRead}>
            Mark All Read
          </button>
        </div>
      </div>

      {error && <div className="alert alert-error">{error}</div>}

      {loading ? (
        <p className="muted">{t('common.loading')}</p>
      ) : items.length === 0 ? (
        <p className="muted">No notifications right now. Your inventory alerts are clear.</p>
      ) : (
        <div className="notification-list">
          {items.map((n) => (
            <div key={n.id} className={`notification-item ${n.read ? 'is-read' : 'is-unread'}`}>
              <div>
                <div className="notification-title-row">
                  <strong>{n.title}</strong>
                  <span className="badge">{n.notificationType}</span>
                </div>
                <p className="muted" style={{ margin: '0.35rem 0 0' }}>
                  {n.message}
                </p>
              </div>
              {!n.read && (
                <button
                  type="button"
                  className="btn btn-yellow btn-sm"
                  onClick={() => handleMarkRead(n.id)}
                >
                  Mark as Read
                </button>
              )}
            </div>
          ))}
        </div>
      )}
    </div>
  );
}
