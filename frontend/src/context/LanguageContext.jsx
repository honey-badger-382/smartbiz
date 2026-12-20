import { createContext, useContext, useEffect, useState } from 'react';
import { LANGUAGES, TRANSLATIONS } from '../i18n/translations';

const LANG_KEY = 'smartbiz_lang';
const LanguageContext = createContext(null);

export function LanguageProvider({ children }) {
  const [language, setLanguageState] = useState(() => localStorage.getItem(LANG_KEY) || 'en');
  const [needsSelection, setNeedsSelection] = useState(() => !localStorage.getItem(LANG_KEY));

  useEffect(() => {
    if (localStorage.getItem(LANG_KEY)) {
      document.documentElement.lang = language;
    }
  }, [language]);

  function setLanguage(code) {
    const valid = LANGUAGES.some((l) => l.code === code) ? code : 'en';
    localStorage.setItem(LANG_KEY, valid);
    setLanguageState(valid);
    setNeedsSelection(false);
  }

  const KEY_ALIASES = {
    'nav.home': 'home',
    'nav.about': 'aboutUs',
    'nav.contact': 'contactUs',
    'nav.businesses': 'myBusinesses',
    'nav.registerBusiness': 'registerBusiness',
    'nav.health': 'systemHealth',
    'nav.logout': 'logout',
    'nav.login': 'login',
    'nav.register': 'register',
    'nav.account': 'ownerAccount',
    'auth.registerTitle': 'createAccountTitle',
    'auth.registerBannerSubtitle': 'createAccountBanner',
    'auth.fullName': 'fullName',
    'auth.mobile': 'mobileNumber',
    'auth.gender': 'gender',
    'auth.dob': 'dob',
    'auth.email': 'email',
    'auth.password': 'password',
    'auth.loginPassword': 'loginPassword',
    'auth.confirmPassword': 'confirmPassword',
    'auth.terms': 'termsLabel',
    'auth.createAccount': 'register',
    'auth.haveAccount': 'alreadyHaveAccount',
    'auth.loginTitle': 'login',
    'auth.signIn': 'login',
    'auth.noAccount': 'noAccount',
    'auth.passwordMismatch': 'passwordMismatch',
    'common.loading': 'loading',
    'common.save': 'saveChanges',
    'common.cancel': 'cancel',
    'common.submit': 'submit',
  };

  function t(key) {
    const mapped = KEY_ALIASES[key] || key;
    return (
      TRANSLATIONS[language]?.[mapped] ||
      TRANSLATIONS[language]?.[key] ||
      TRANSLATIONS.en[mapped] ||
      TRANSLATIONS.en[key] ||
      key.split('.').pop()
    );
  }

  return (
    <LanguageContext.Provider value={{ language, setLanguage, needsSelection, setNeedsSelection, t, languages: LANGUAGES }}>
      {children}
      {needsSelection && (
        <div className="lang-modal-backdrop" role="dialog" aria-modal="true" aria-label="Language Selection">
          <div className="lang-modal-card">
            <h2>{t('chooseLanguageTitle')}</h2>
            <p className="subtitle">{t('chooseLanguageSub')}</p>
            <div className="lang-options-grid">
              {LANGUAGES.map((lang) => (
                <button
                  key={lang.code}
                  type="button"
                  className={`lang-option-btn ${language === lang.code ? 'active' : ''}`}
                  onClick={() => setLanguage(lang.code)}
                >
                  <strong>{lang.native}</strong>
                  <span>{lang.name}</span>
                </button>
              ))}
            </div>
          </div>
        </div>
      )}
    </LanguageContext.Provider>
  );
}

export function useLanguage() {
  const ctx = useContext(LanguageContext);
  if (!ctx) throw new Error('useLanguage must be used inside LanguageProvider');
  return ctx;
}
