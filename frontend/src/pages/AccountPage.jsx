import React, { useEffect, useState } from 'react';
import { useNavigate } from 'react-router-dom';
import { useAuth } from '../context/AuthContext';
import { useBusinesses } from '../context/BusinessContext';
import { useLanguage } from '../context/LanguageContext';

export default function AccountPage() {
  const { user, updateUserProfile, changeUserPassword, deleteUserAccount } = useAuth();
  const { markActiveBusiness } = useBusinesses();
  const { language, setLanguage, t } = useLanguage();
  const navigate = useNavigate();

  const [fullName, setFullName] = useState('');
  const [mobileNumber, setMobileNumber] = useState('');
  const [gender, setGender] = useState('');
  const [dateOfBirth, setDateOfBirth] = useState('');
  const [preferredLanguage, setPreferredLanguage] = useState(language || 'en');
  const [profilePhoto, setProfilePhoto] = useState('');
  const [removeProfilePhoto, setRemoveProfilePhoto] = useState(false);

  const [profileMsg, setProfileMsg] = useState('');
  const [profileErr, setProfileErr] = useState('');
  const [savingProfile, setSavingProfile] = useState(false);

  const [currentPassword, setCurrentPassword] = useState('');
  const [newPassword, setNewPassword] = useState('');
  const [confirmNewPassword, setConfirmNewPassword] = useState('');
  const [pwdMsg, setPwdMsg] = useState('');
  const [pwdErr, setPwdErr] = useState('');
  const [savingPwd, setSavingPwd] = useState(false);

  const [deletePassword, setDeletePassword] = useState('');
  const [confirmDelete, setConfirmDelete] = useState(false);
  const [deleteErr, setDeleteErr] = useState('');
  const [deleting, setDeleting] = useState(false);

  useEffect(() => {
    if (user) {
      setFullName(user.fullName || '');
      setMobileNumber(user.mobileNumber || '');
      setGender(user.gender || '');
      setDateOfBirth(user.dateOfBirth || '');
      setPreferredLanguage(user.preferredLanguage || language || 'en');
      setProfilePhoto(user.profilePhoto || '');
      setRemoveProfilePhoto(false);
    }
  }, [user, language]);

  function handlePhotoUpload(e) {
    const file = e.target.files?.[0];
    if (!file) return;
    if (!file.type.startsWith('image/')) {
      setProfileErr('Please select a valid image file.');
      return;
    }
    if (file.size > 1.5 * 1024 * 1024) {
      setProfileErr('Profile photo must be smaller than 1.5 MB.');
      return;
    }
    const reader = new FileReader();
    reader.onload = () => {
      setProfilePhoto(String(reader.result || ''));
      setRemoveProfilePhoto(false);
      setProfileErr('');
    };
    reader.readAsDataURL(file);
  }

  async function handleSaveProfile(e) {
    e.preventDefault();
    setProfileMsg('');
    setProfileErr('');
    setSavingProfile(true);
    try {
      await updateUserProfile({
        fullName: fullName.trim(),
        mobileNumber: mobileNumber.trim() || null,
        gender: gender || null,
        dateOfBirth: dateOfBirth || null,
        preferredLanguage,
        profilePhoto: removeProfilePhoto ? null : profilePhoto || null,
        removeProfilePhoto,
      });
      setLanguage(preferredLanguage);
      setProfileMsg('Profile updated successfully.');
    } catch (err) {
      setProfileErr(err.message || 'Failed to update profile');
    } finally {
      setSavingProfile(false);
    }
  }

  async function handleChangePassword(e) {
    e.preventDefault();
    setPwdMsg('');
    setPwdErr('');
    if (newPassword.length < 8) {
      setPwdErr('New password must be at least 8 characters.');
      return;
    }
    if (newPassword !== confirmNewPassword) {
      setPwdErr('New passwords do not match.');
      return;
    }
    setSavingPwd(true);
    try {
      await changeUserPassword({ currentPassword, newPassword });
      setPwdMsg('Password changed successfully.');
      setCurrentPassword('');
      setNewPassword('');
      setConfirmNewPassword('');
    } catch (err) {
      setPwdErr(err.message || 'Failed to change password');
    } finally {
      setSavingPwd(false);
    }
  }

  async function handleDeleteAccount(e) {
    e.preventDefault();
    setDeleteErr('');
    if (!confirmDelete) {
      setDeleteErr('Please check the confirmation box to delete your account.');
      return;
    }
    if (!deletePassword) {
      setDeleteErr('Please enter your current password to confirm deletion.');
      return;
    }
    setDeleting(true);
    try {
      await deleteUserAccount({ password: deletePassword, confirmDelete: true });
      markActiveBusiness(null);
      navigate('/login');
    } catch (err) {
      setDeleteErr(err.message || 'Failed to delete account');
    } finally {
      setDeleting(false);
    }
  }

  return (
    <div className="page-container">
      <h1 className="page-title">{t('nav.account')}</h1>

      <div className="grid-2">
        <div className="card">
          <h2>Owner Profile Details</h2>
          {profileMsg && <div className="alert alert-success">{profileMsg}</div>}
          {profileErr && <div className="alert alert-error">{profileErr}</div>}

          <form onSubmit={handleSaveProfile} className="form-stack">
            <div className="profile-photo-row">
              {profilePhoto && !removeProfilePhoto ? (
                <img src={profilePhoto} alt="Owner avatar" className="account-avatar-large" />
              ) : (
                <div className="account-avatar-placeholder">
                  {(fullName || 'SB').slice(0, 2).toUpperCase()}
                </div>
              )}
              <div className="image-actions">
                <label className="btn btn-secondary btn-sm">
                  Upload Photo
                  <input type="file" accept="image/*" hidden onChange={handlePhotoUpload} />
                </label>
                {profilePhoto && !removeProfilePhoto && (
                  <button
                    type="button"
                    className="btn btn-danger btn-sm"
                    onClick={() => {
                      setProfilePhoto('');
                      setRemoveProfilePhoto(true);
                    }}
                  >
                    Remove Photo
                  </button>
                )}
              </div>
            </div>

            <label className="form-field">
              <span>{t('auth.fullName')} *</span>
              <input
                type="text"
                required
                value={fullName}
                onChange={(e) => setFullName(e.target.value)}
              />
            </label>

            <label className="form-field">
              <span>{t('auth.email')}</span>
              <input type="email" value={user?.email || ''} disabled />
            </label>

            <label className="form-field">
              <span>{t('auth.mobile')}</span>
              <input
                type="tel"
                value={mobileNumber}
                onChange={(e) => setMobileNumber(e.target.value)}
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
              />
            </label>

            <label className="form-field">
              <span>Preferred Language</span>
              <select
                value={preferredLanguage}
                onChange={(e) => setPreferredLanguage(e.target.value)}
              >
                <option value="en">English</option>
                <option value="te">తెలుగు (Telugu)</option>
                <option value="hi">हिन्दी (Hindi)</option>
              </select>
            </label>

            <button type="submit" className="btn btn-primary" disabled={savingProfile}>
              {savingProfile ? t('common.loading') : t('common.save')}
            </button>
          </form>
        </div>

        <div className="form-stack">
          <div className="card">
            <h2>Change Password</h2>
            {pwdMsg && <div className="alert alert-success">{pwdMsg}</div>}
            {pwdErr && <div className="alert alert-error">{pwdErr}</div>}

            <form onSubmit={handleChangePassword} className="form-stack">
              <label className="form-field">
                <span>Current Password</span>
                <input
                  type="password"
                  required
                  value={currentPassword}
                  onChange={(e) => setCurrentPassword(e.target.value)}
                />
              </label>
              <label className="form-field">
                <span>New Password</span>
                <input
                  type="password"
                  required
                  minLength={8}
                  value={newPassword}
                  onChange={(e) => setNewPassword(e.target.value)}
                />
              </label>
              <label className="form-field">
                <span>Confirm New Password</span>
                <input
                  type="password"
                  required
                  minLength={8}
                  value={confirmNewPassword}
                  onChange={(e) => setConfirmNewPassword(e.target.value)}
                />
              </label>
              <button type="submit" className="btn btn-primary" disabled={savingPwd}>
                {savingPwd ? t('common.loading') : 'Update Password'}
              </button>
            </form>
          </div>

          <div className="card danger-zone-card">
            <h2>Delete Account</h2>
            <p className="muted">
              Deactivate and permanently remove access to your SmartBiz owner account. This requires
              your password and explicit confirmation.
            </p>
            {deleteErr && <div className="alert alert-error">{deleteErr}</div>}

            <form onSubmit={handleDeleteAccount} className="form-stack">
              <label className="form-field">
                <span>Confirm Password</span>
                <input
                  type="password"
                  value={deletePassword}
                  onChange={(e) => setDeletePassword(e.target.value)}
                />
              </label>
              <label className="checkbox-row">
                <input
                  type="checkbox"
                  checked={confirmDelete}
                  onChange={(e) => setConfirmDelete(e.target.checked)}
                />
                <span>I confirm I want to delete my account.</span>
              </label>
              <button type="submit" className="btn btn-danger" disabled={deleting}>
                {deleting ? t('common.loading') : 'Delete My Account'}
              </button>
            </form>
          </div>
        </div>
      </div>
    </div>
  );
}
