import React, { useMemo, useState } from 'react';
import { ALL_STATES, INDIA_STATES_DISTRICTS } from '../data/indiaLocations';
import { useLanguage } from '../context/LanguageContext';

function levenshtein(a, b) {
  const m = a.length;
  const n = b.length;
  const dp = Array.from({ length: m + 1 }, () => Array(n + 1).fill(0));
  for (let i = 0; i <= m; i++) dp[i][0] = i;
  for (let j = 0; j <= n; j++) dp[0][j] = j;
  for (let i = 1; i <= m; i++) {
    for (let j = 1; j <= n; j++) {
      const cost = a[i - 1] === b[j - 1] ? 0 : 1;
      dp[i][j] = Math.min(dp[i - 1][j] + 1, dp[i][j - 1] + 1, dp[i - 1][j - 1] + cost);
    }
  }
  return dp[m][n];
}

function matchBusinessTypeFuzzy(raw) {
  const cleaned = raw.trim().toLowerCase();
  if (!cleaned) return { exact: null, suggestion: null };
  if (cleaned === 'bakery') return { exact: 'BAKERY', suggestion: null };
  if (cleaned === 'stationery') return { exact: 'STATIONERY', suggestion: null };

  const bakeryDist = levenshtein(cleaned, 'bakery');
  const stationeryDist = levenshtein(cleaned, 'stationery');
  if (cleaned.includes('bak') || bakeryDist <= 3) {
    return { exact: null, suggestion: 'BAKERY' };
  }
  if (cleaned.includes('stat') || stationeryDist <= 4) {
    return { exact: null, suggestion: 'STATIONERY' };
  }
  return { exact: null, suggestion: null };
}

export default function BusinessForm({
  initialValues = {},
  submitLabel = 'Save Business',
  submittingLabel = 'Saving...',
  onSubmit,
}) {
  const { t } = useLanguage();
  const isEditing = Boolean(initialValues?.id);
  const originalType = initialValues?.businessType || '';

  const [name, setName] = useState(initialValues.name || '');
  const [shopName, setShopName] = useState(initialValues.shopName || initialValues.name || '');
  const [ownerName, setOwnerName] = useState(initialValues.ownerName || '');
  const [contactNumber, setContactNumber] = useState(
    initialValues.contactNumber || initialValues.phone || ''
  );
  const [localArea, setLocalArea] = useState(
    initialValues.localArea || initialValues.address || ''
  );
  const [stateName, setStateName] = useState(initialValues.state || '');
  const [stateSearch, setStateSearch] = useState(initialValues.state || '');
  const [district, setDistrict] = useState(initialValues.district || '');
  const [districtSearch, setDistrictSearch] = useState(initialValues.district || '');
  const [pinCode, setPinCode] = useState(initialValues.pinCode || '');
  const [openingTime, setOpeningTime] = useState(initialValues.openingTime || '08:00');
  const [closingTime, setClosingTime] = useState(initialValues.closingTime || '21:00');
  const [businessType, setBusinessType] = useState(initialValues.businessType || 'BAKERY');
  const [typeInput, setTypeInput] = useState(
    initialValues.businessType === 'STATIONERY' ? 'Stationery' : 'Bakery'
  );
  const [fuzzySuggestion, setFuzzySuggestion] = useState(null);
  const [confirmTypeChange, setConfirmTypeChange] = useState(false);
  const [description, setDescription] = useState(initialValues.description || '');
  const [shopImage, setShopImage] = useState(initialValues.shopImage || '');
  const [error, setError] = useState('');
  const [submitting, setSubmitting] = useState(false);

  const filteredStates = useMemo(() => {
    const q = stateSearch.trim().toLowerCase();
    if (!q) return ALL_STATES;
    return ALL_STATES.filter((st) => st.toLowerCase().includes(q));
  }, [stateSearch]);

  const availableDistricts = useMemo(() => {
    return INDIA_STATES_DISTRICTS[stateName] || [];
  }, [stateName]);

  const filteredDistricts = useMemo(() => {
    const q = districtSearch.trim().toLowerCase();
    if (!q) return availableDistricts;
    return availableDistricts.filter((d) => d.toLowerCase().includes(q));
  }, [availableDistricts, districtSearch]);

  function handleTypeInputChange(val) {
    setTypeInput(val);
    const { exact, suggestion } = matchBusinessTypeFuzzy(val);
    if (exact) {
      setBusinessType(exact);
      setFuzzySuggestion(null);
    } else if (suggestion) {
      setFuzzySuggestion(suggestion);
    } else {
      setFuzzySuggestion(null);
    }
  }

  function acceptFuzzySuggestion() {
    if (!fuzzySuggestion) return;
    setBusinessType(fuzzySuggestion);
    setTypeInput(fuzzySuggestion === 'BAKERY' ? 'Bakery' : 'Stationery');
    setFuzzySuggestion(null);
  }

  function handleImageUpload(e) {
    const file = e.target.files?.[0];
    if (!file) return;
    if (!file.type.startsWith('image/')) {
      setError('Please upload a valid image file (PNG, JPG, WEBP).');
      return;
    }
    if (file.size > 1.5 * 1024 * 1024) {
      setError('Shop image must be smaller than 1.5 MB.');
      return;
    }
    const reader = new FileReader();
    reader.onload = () => {
      setShopImage(String(reader.result || ''));
      setError('');
    };
    reader.readAsDataURL(file);
  }

  async function handleSubmit(e) {
    e.preventDefault();
    setError('');

    if (!name.trim()) {
      setError('Business name is required.');
      return;
    }
    if (fuzzySuggestion) {
      setError(`Please confirm the suggested business type (${fuzzySuggestion}) before saving.`);
      return;
    }
    if (pinCode && !/^\d{6}$/.test(pinCode.trim())) {
      setError('PIN code must be a 6-digit number.');
      return;
    }
    if (isEditing && originalType && businessType !== originalType && !confirmTypeChange) {
      setError('Please confirm the business type change warning below before saving.');
      return;
    }

    setSubmitting(true);
    try {
      const fullAddress = [localArea, district, stateName, pinCode].filter(Boolean).join(', ');
      await onSubmit({
        name: name.trim(),
        shopName: (shopName || name).trim(),
        ownerName: ownerName.trim() || null,
        contactNumber: contactNumber.trim() || null,
        phone: contactNumber.trim() || null,
        localArea: localArea.trim() || null,
        district: district.trim() || null,
        state: stateName.trim() || null,
        pinCode: pinCode.trim() || null,
        address: fullAddress || null,
        openingTime: openingTime || null,
        closingTime: closingTime || null,
        businessType,
        description: description.trim() || null,
        shopImage: shopImage || null,
      });
    } catch (err) {
      setError(err.message || 'Failed to save business');
    } finally {
      setSubmitting(false);
    }
  }

  const typeChanged = isEditing && originalType && businessType !== originalType;

  return (
    <form onSubmit={handleSubmit} className="form-grid-2">
      {error && <div className="alert alert-error form-span-2">{error}</div>}

      <label className="form-field">
        <span>{t('business.name')} *</span>
        <input
          type="text"
          required
          value={name}
          onChange={(e) => setName(e.target.value)}
          placeholder="e.g. Sri Lakshmi Enterprises"
        />
      </label>

      <label className="form-field">
        <span>{t('business.shopName')}</span>
        <input
          type="text"
          value={shopName}
          onChange={(e) => setShopName(e.target.value)}
          placeholder="e.g. Sri Lakshmi Bakery / Stationery"
        />
      </label>

      <label className="form-field">
        <span>{t('business.ownerName')}</span>
        <input
          type="text"
          value={ownerName}
          onChange={(e) => setOwnerName(e.target.value)}
          placeholder="Owner full name"
        />
      </label>

      <label className="form-field">
        <span>{t('business.contact')}</span>
        <input
          type="tel"
          value={contactNumber}
          onChange={(e) => setContactNumber(e.target.value)}
          placeholder="+91 9876543210"
        />
      </label>

      <label className="form-field form-span-2">
        <span>{t('business.localArea')}</span>
        <input
          type="text"
          value={localArea}
          onChange={(e) => setLocalArea(e.target.value)}
          placeholder="Door No, Street, Landmark"
        />
      </label>

      <div className="form-field">
        <span>{t('business.state')}</span>
        <input
          type="text"
          value={stateSearch}
          onChange={(e) => setStateSearch(e.target.value)}
          placeholder="Search state..."
        />
        <select
          value={stateName}
          onChange={(e) => {
            setStateName(e.target.value);
            setStateSearch(e.target.value);
            setDistrict('');
            setDistrictSearch('');
          }}
        >
          <option value="">Select state...</option>
          {filteredStates.map((st) => (
            <option key={st} value={st}>
              {st}
            </option>
          ))}
        </select>
      </div>

      <div className="form-field">
        <span>{t('business.district')}</span>
        <input
          type="text"
          value={districtSearch}
          onChange={(e) => setDistrictSearch(e.target.value)}
          placeholder={stateName ? 'Search district...' : 'Select a state first'}
          disabled={!stateName}
        />
        <select
          value={district}
          disabled={!stateName}
          onChange={(e) => {
            setDistrict(e.target.value);
            setDistrictSearch(e.target.value);
          }}
        >
          <option value="">Select district...</option>
          {filteredDistricts.map((d) => (
            <option key={d} value={d}>
              {d}
            </option>
          ))}
        </select>
      </div>

      <label className="form-field">
        <span>{t('business.pinCode')}</span>
        <input
          type="text"
          maxLength={6}
          value={pinCode}
          onChange={(e) => setPinCode(e.target.value)}
          placeholder="500001"
        />
      </label>

      <div className="form-field">
        <span>{t('business.type')} *</span>
        <div className="type-selector-row">
          <select
            value={businessType}
            onChange={(e) => {
              setBusinessType(e.target.value);
              setTypeInput(e.target.value === 'BAKERY' ? 'Bakery' : 'Stationery');
              setFuzzySuggestion(null);
            }}
          >
            <option value="BAKERY">Bakery</option>
            <option value="STATIONERY">Stationery</option>
          </select>
          <input
            type="text"
            value={typeInput}
            onChange={(e) => handleTypeInputChange(e.target.value)}
            placeholder="Or type Bakery / Stationery..."
            aria-label="Type business category"
          />
        </div>
        {fuzzySuggestion && (
          <div className="alert alert-warning" style={{ marginTop: '0.5rem' }}>
            <span>
              Did you mean <strong>{fuzzySuggestion === 'BAKERY' ? 'Bakery' : 'Stationery'}</strong>?{' '}
            </span>
            <button type="button" className="btn btn-sm btn-primary" onClick={acceptFuzzySuggestion}>
              Confirm {fuzzySuggestion === 'BAKERY' ? 'Bakery' : 'Stationery'}
            </button>
          </div>
        )}
      </div>

      <label className="form-field">
        <span>{t('business.openingTime')}</span>
        <input type="time" value={openingTime} onChange={(e) => setOpeningTime(e.target.value)} />
      </label>

      <label className="form-field">
        <span>{t('business.closingTime')}</span>
        <input type="time" value={closingTime} onChange={(e) => setClosingTime(e.target.value)} />
      </label>

      <label className="form-field form-span-2">
        <span>{t('business.description')}</span>
        <textarea
          rows={3}
          value={description}
          onChange={(e) => setDescription(e.target.value)}
          placeholder="Short description of your shop..."
        />
      </label>

      <div className="form-field form-span-2">
        <span>{t('business.shopImage')}</span>
        <div className="image-upload-box">
          {shopImage ? (
            <div className="image-preview-wrap">
              <img src={shopImage} alt="Shop preview" className="shop-image-preview" />
              <div className="image-actions">
                <label className="btn btn-secondary btn-sm">
                  Change Image
                  <input type="file" accept="image/*" hidden onChange={handleImageUpload} />
                </label>
                <button
                  type="button"
                  className="btn btn-danger btn-sm"
                  onClick={() => setShopImage('')}
                >
                  Remove Image
                </button>
              </div>
            </div>
          ) : (
            <label className="btn btn-secondary btn-sm">
              Upload Shop Image
              <input type="file" accept="image/*" hidden onChange={handleImageUpload} />
            </label>
          )}
        </div>
      </div>

      {typeChanged && (
        <div className="alert alert-warning form-span-2">
          <p style={{ margin: 0 }}>
            <strong>Business Type Change Warning:</strong> Changing from {originalType} to{' '}
            {businessType} will safely preserve all existing products, sales, purchases, expenses,
            and daily updates without deleting any records.
          </p>
          <label className="checkbox-row" style={{ marginTop: '0.5rem' }}>
            <input
              type="checkbox"
              checked={confirmTypeChange}
              onChange={(e) => setConfirmTypeChange(e.target.checked)}
            />
            <span>I understand and want to switch the business dashboard type.</span>
          </label>
        </div>
      )}

      <div className="form-span-2">
        <button type="submit" className="btn btn-primary btn-lg" disabled={submitting}>
          {submitting ? submittingLabel : submitLabel}
        </button>
      </div>
    </form>
  );
}
