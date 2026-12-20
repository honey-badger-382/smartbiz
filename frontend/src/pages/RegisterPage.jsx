import React, { useState } from 'react';
import { Link, useNavigate } from 'react-router-dom';
import { useAuth } from '../context/AuthContext';
import { useLanguage } from '../context/LanguageContext';
import { registerOwner } from '../services/authApi';

export default function RegisterPage() {
  const { login } = useAuth();
  const { language, t } = useLanguage();
  const navigate = useNavigate();

  const [fullName, setFullName] = useState('');
  const [mobileNumber, setMobileNumber] = useState('');
  const [gender, setGender] = useState('');
  const [dateOfBirth, setDateOfBirth] = useState('');
  const [email, setEmail] = useState('');
  const [password, setPassword] = useState('');
  const [confirmPassword, setConfirmPassword] = useState('');
  const [showPassword, setShowPassword] = useState(false);
  const [showConfirmPassword, setShowConfirmPassword] = useState(false);
  const [acceptedTerms, setAcceptedTerms] = useState(false);
  const [error, setError] = useState('');
  const [submitting, setSubmitting] = useState(false);

  async function handleSubmit(e) {
    e.preventDefault();
    setError('');

    if (!fullName.trim()) {
      setError('Full name is required.');
      return;
    }
    if (!mobileNumber.trim() || !/^[0-9+\-\s]{8,15}$/.test(mobileNumber.trim())) {
      setError('Please enter a valid mobile number (8-15 digits).');
      return;
    }
    if (!email.trim()) {
      setError('Email address is required.');
      return;
    }
    if (password.length < 8) {
      setError('Password must be at least 8 characters long.');
      return;
    }
    if (password !== confirmPassword) {
      setError(t('auth.passwordMismatch'));
      return;
    }
    if (!acceptedTerms) {
      setError('Please accept the Terms & Consent to create your account.');
      return;
    }

    setSubmitting(true);
    try {
      await registerOwner({
        fullName: fullName.trim(),
        email: email.trim(),
        password,
        mobileNumber: mobileNumber.trim(),
        gender: gender || null,
        dateOfBirth: dateOfBirth || null,
        preferredLanguage: language || 'en',
      });
      await login({ email: email.trim(), password });
      navigate('/businesses/new', {
        state: {
          welcomeNotification: {
            fullName: fullName.trim(),
            email: email.trim(),
          },
        },
      });
    } catch (err) {
      setError(err.message || 'Registration failed');
    } finally {
      setSubmitting(false);
    }
  }

  return (
    <div className="register-fullscreen">
      <div className="register-banner">
        <div className="register-banner-inner">
          <span className="badge badge-light">SmartBiz Retail &amp; AI Platform</span>
          <h1>{t('auth.registerTitle')}</h1>
          <p>{t('auth.registerBannerSubtitle')}</p>
        </div>
      </div>

      <div className="register-form-container">
        <div className="card register-card">
          {error && <div className="alert alert-error">{error}</div>}

          <form onSubmit={handleSubmit} className="form-grid-2">
            <label className="form-field">
              <span>{t('auth.fullName')} *</span>
              <input
                type="text"
                required
                value={fullName}
                onChange={(e) => setFullName(e.target.value)}
                placeholder="e.g. Rajesh Kumar"
              />
            </label>

            <label className="form-field">
              <span>{t('auth.mobile')} *</span>
              <input
                type="tel"
                required
                value={mobileNumber}
                onChange={(e) => setMobileNumber(e.target.value)}
                placeholder="+91 9876543210"
              />
            </label>

            <label className="form-field">
              <span>{t('auth.gender')}</span>
              <select value={gender} onChange={(e) => setGender(e.target.value)}>
                <option value="">Select gender...</option>
                <option value="Male">Male</option>
                <option value="Female">Female</option>
                <option value="Other">Other</option>
                <option value="Prefer not to say">Prefer not to say</option>
              </select>
            </label>

            <label className="form-field">
              <span>{t('auth.dob')}</span>
              <input
                type="date"
                value={dateOfBirth}
                onChange={(e) => setDateOfBirth(e.target.value)}
                max={new Date().toISOString().split('T')[0]}
              />
            </label>

            <label className="form-field form-span-2">
              <span>{t('auth.email')} *</span>
              <input
                type="email"
                required
                value={email}
                onChange={(e) => setEmail(e.target.value)}
                placeholder="owner@smartbiz.local"
              />
            </label>

            <label className="form-field">
              <span>{t('auth.password')} *</span>
              <div className="password-input-wrap">
                <input
                  type={showPassword ? 'text' : 'password'}
                  required
                  minLength={8}
                  value={password}
                  onChange={(e) => setPassword(e.target.value)}
                  placeholder="Minimum 8 characters"
                />
                <button
                  type="button"
                  className="password-toggle-btn"
                  onClick={() => setShowPassword((prev) => !prev)}
                >
                  {showPassword ? 'Hide' : 'Show'}
                </button>
              </div>
            </label>

            <label className="form-field">
              <span>{t('auth.confirmPassword')} *</span>
              <div className="password-input-wrap">
                <input
                  type={showConfirmPassword ? 'text' : 'password'}
                  required
                  minLength={8}
                  value={confirmPassword}
                  onChange={(e) => setConfirmPassword(e.target.value)}
                  placeholder="Re-enter password"
                />
                <button
                  type="button"
                  className="password-toggle-btn"
                  onClick={() => setShowConfirmPassword((prev) => !prev)}
                >
                  {showConfirmPassword ? 'Hide' : 'Show'}
                </button>
              </div>
            </label>

            <label className="checkbox-row form-span-2">
              <input
                type="checkbox"
                checked={acceptedTerms}
                onChange={(e) => setAcceptedTerms(e.target.checked)}
              />
              <span>
                I agree to the{' '}
                <Link
                  to="/terms"
                  target="_blank"
                  rel="noopener noreferrer"
                  style={{ color: '#2563eb', textDecoration: 'underline', fontWeight: 600 }}
                >
                  Terms and Conditions
                </Link>
              </span>
            </label>

            <div className="form-span-2 form-actions-row">
              <button type="submit" className="btn btn-primary btn-lg" disabled={submitting}>
                {submitting ? t('common.loading') : t('auth.createAccount')}
              </button>
              <span className="muted">
                {t('auth.haveAccount')} <Link to="/login">{t('nav.login')}</Link>
              </span>
            </div>
          </form>
        </div>
      </div>
    </div>
  );
}
