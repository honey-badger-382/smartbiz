import { createContext, useCallback, useContext, useEffect, useState } from 'react';
import { useAuth } from './AuthContext';
import {
  createBusiness,
  deleteBusiness,
  getStoredSelectedBusinessId,
  listBusinesses,
  selectBusiness,
  setStoredSelectedBusinessId,
  updateBusiness,
} from '../services/businessApi';

const BusinessContext = createContext(null);

export function BusinessProvider({ children }) {
  const { isAuthenticated, token, user } = useAuth();
  const [businesses, setBusinesses] = useState([]);
  const [selectedBusiness, setSelectedBusiness] = useState(null);
  const [loadingBusinesses, setLoadingBusinesses] = useState(false);
  const [businessError, setBusinessError] = useState('');

  const refreshBusinesses = useCallback(async () => {
    if (!isAuthenticated || !token) {
      setBusinesses([]);
      setSelectedBusiness(null);
      setBusinessError('');
      return [];
    }

    setLoadingBusinesses(true);
    setBusinessError('');
    try {
      const items = await listBusinesses(token);
      setBusinesses(items);

      const storedId = getStoredSelectedBusinessId();
      if (storedId) {
        const matched = items.find((item) => item.id === storedId) || null;
        setSelectedBusiness(matched);
        if (!matched) {
          setStoredSelectedBusinessId(null);
        }
      } else {
        setSelectedBusiness(null);
      }

      return items;
    } catch (err) {
      setBusinessError(err.message);
      return [];
    } finally {
      setLoadingBusinesses(false);
    }
  }, [isAuthenticated, token]);

  useEffect(() => {
    if (!isAuthenticated || !token) {
      setBusinesses([]);
      setSelectedBusiness(null);
      setStoredSelectedBusinessId(null);
      setBusinessError('');
      return;
    }
    refreshBusinesses();
  }, [isAuthenticated, token, user?.id, refreshBusinesses]);

  const addBusiness = useCallback(
    async (payload) => {
      const created = await createBusiness(token, payload);
      setBusinesses((prev) => [created, ...prev]);
      return created;
    },
    [token]
  );

  const chooseBusiness = useCallback(
    async (businessId) => {
      const chosen = await selectBusiness(token, businessId);
      setSelectedBusiness(chosen);
      setStoredSelectedBusinessId(chosen.id);
      return chosen;
    },
    [token]
  );

  const editBusiness = useCallback(
    async (businessId, payload) => {
      const updated = await updateBusiness(token, businessId, payload);
      setBusinesses((prev) => prev.map((b) => (b.id === updated.id ? updated : b)));
      setSelectedBusiness((prev) => (prev && prev.id === updated.id ? updated : prev));
      return updated;
    },
    [token]
  );

  const removeBusiness = useCallback(
    async (businessId) => {
      await deleteBusiness(token, businessId);
      setBusinesses((prev) => prev.filter((b) => b.id !== businessId));
      setSelectedBusiness((prev) => {
        if (prev && prev.id === businessId) {
          setStoredSelectedBusinessId(null);
          return null;
        }
        return prev;
      });
    },
    [token]
  );

  const markActiveBusiness = useCallback((business) => {
    setSelectedBusiness(business);
    setStoredSelectedBusinessId(business ? business.id : null);
  }, []);

  return (
    <BusinessContext.Provider
      value={{
        businesses,
        selectedBusiness,
        loadingBusinesses,
        businessError,
        refreshBusinesses,
        addBusiness,
        chooseBusiness,
        editBusiness,
        removeBusiness,
        markActiveBusiness,
      }}
    >
      {children}
    </BusinessContext.Provider>
  );
}

export function useBusinesses() {
  const ctx = useContext(BusinessContext);
  if (!ctx) {
    throw new Error('useBusinesses must be used inside BusinessProvider');
  }
  return ctx;
}
