import { createContext, useContext, useEffect, useState } from 'react';
import { useAuth } from './AuthContext';

const THEME_KEY = 'smartbiz_theme';
const ThemeContext = createContext(null);

export function ThemeProvider({ children }) {
  const { isAuthenticated } = useAuth();
  const [theme, setThemeState] = useState(() => {
    const saved = localStorage.getItem(THEME_KEY);
    return saved === 'dark' ? 'dark' : 'light';
  });

  useEffect(() => {
    if (isAuthenticated && theme === 'dark') {
      document.documentElement.setAttribute('data-theme', 'dark');
    } else {
      document.documentElement.removeAttribute('data-theme');
    }
  }, [isAuthenticated, theme]);

  function setTheme(next) {
    const valid = next === 'dark' ? 'dark' : 'light';
    localStorage.setItem(THEME_KEY, valid);
    setThemeState(valid);
  }

  function toggleTheme() {
    setTheme(theme === 'dark' ? 'light' : 'dark');
  }

  return (
    <ThemeContext.Provider
      value={{
        theme,
        isDark: isAuthenticated && theme === 'dark',
        setTheme,
        toggleTheme,
      }}
    >
      {children}
    </ThemeContext.Provider>
  );
}

export function useTheme() {
  const ctx = useContext(ThemeContext);
  if (!ctx) {
    throw new Error('useTheme must be used inside ThemeProvider');
  }
  return ctx;
}
