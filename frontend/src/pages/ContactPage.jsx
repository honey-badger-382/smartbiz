import React, { useState } from 'react';
import { useLanguage } from '../context/LanguageContext';

export default function ContactPage() {
  const { t } = useLanguage();
  const [name, setName] = useState('');
  const [email, setEmail] = useState('');
  const [message, setMessage] = useState('');
  const [submittedData, setSubmittedData] = useState(null);

  function handleSubmit(e) {
    e.preventDefault();
    if (!name.trim() || !email.trim() || !message.trim()) return;
    setSubmittedData({
      name: name.trim(),
      email: email.trim(),
      message: message.trim(),
    });
    setName('');
    setEmail('');
    setMessage('');
  }

  const mailtoHref = submittedData
    ? `mailto:supportsmartbiz.local@gmail.com?subject=${encodeURIComponent(
        `SmartBiz Support Inquiry from ${submittedData.name}`
      )}&body=${encodeURIComponent(
        `Name: ${submittedData.name}\nEmail: ${submittedData.email}\n\nMessage:\n${submittedData.message}`
      )}`
    : 'mailto:supportsmartbiz.local@gmail.com';

  return (
    <div className="page-container">
      <div className="grid-2">
        <div className="card">
          <span className="badge">Support</span>
          <h1 className="page-title">{t('nav.contact')}</h1>
          <p className="muted">
            Need help setting up your Bakery or Stationery shop, importing CSV data, or interpreting
            ML forecasts? Reach out to the SmartBiz support team.
          </p>
          <div className="detail-list" style={{ marginTop: '1.25rem', display: 'grid', gap: '0.65rem' }}>
            <div>
              <strong>Support Name:</strong> SmartBiz
            </div>
            <div>
              <strong>Support Email:</strong>{' '}
              <a
                href="mailto:supportsmartbiz.local@gmail.com"
                style={{ color: '#2563eb', textDecoration: 'underline', fontWeight: 500 }}
              >
                supportsmartbiz.local@gmail.com
              </a>
            </div>
            <div>
              <strong>Helpline Numbers:</strong>{' '}
              <a href="tel:+916301945266" style={{ color: '#2563eb', textDecoration: 'underline' }}>
                6301945266
              </a>{' '}
              |{' '}
              <a href="tel:+916303853331" style={{ color: '#2563eb', textDecoration: 'underline' }}>
                6303853331
              </a>
            </div>
            <div>
              <strong>Hours:</strong> Mon – Sat, 9:00 AM – 7:00 PM IST
            </div>
          </div>
        </div>

        <div className="card">
          <h2>Send a Message</h2>
          {submittedData && (
            <div className="alert alert-success">
              <div>
                Thank you, <strong>{submittedData.name}</strong>, for contacting SmartBiz. Your
                inquiry is ready to send to{' '}
                <a
                  href={mailtoHref}
                  style={{ color: '#1d4ed8', textDecoration: 'underline', fontWeight: 600 }}
                >
                  supportsmartbiz.local@gmail.com
                </a>
                .
              </div>
            </div>
          )}
          <form onSubmit={handleSubmit} className="form-stack">
            <label className="form-field">
              <span>{t('auth.fullName')}</span>
              <input
                type="text"
                required
                value={name}
                onChange={(e) => setName(e.target.value)}
                placeholder="Your full name"
              />
            </label>
            <label className="form-field">
              <span>{t('auth.email')}</span>
              <input
                type="email"
                required
                value={email}
                onChange={(e) => setEmail(e.target.value)}
                placeholder="you@example.com"
              />
            </label>
            <label className="form-field">
              <span>Message</span>
              <textarea
                rows={4}
                required
                value={message}
                onChange={(e) => setMessage(e.target.value)}
                placeholder="How can we assist your shop?"
              />
            </label>
            <button type="submit" className="btn btn-primary">
              {t('common.submit')}
            </button>
          </form>
        </div>
      </div>
    </div>
  );
}
