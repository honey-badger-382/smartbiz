import React, { useEffect, useState } from 'react';
import { useAuth } from '../context/AuthContext';
import { useLanguage } from '../context/LanguageContext';
import {
  createExpense,
  deleteExpense,
  listExpenses,
  restoreExpense,
  updateExpense,
} from '../services/operationsApi';

const EXPENSE_CATEGORIES = [
  'RENT',
  'UTILITIES',
  'SALARY',
  'RAW_MATERIALS',
  'TRANSPORT',
  'MAINTENANCE',
  'MARKETING',
  'OTHER',
];

export default function ExpensesPanel({ business }) {
  const { token } = useAuth();
  const { t } = useLanguage();
  const [expenses, setExpenses] = useState([]);
  const [includeArchived, setIncludeArchived] = useState(false);
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState('');
  const [notice, setNotice] = useState('');

  const [editingId, setEditingId] = useState(null);
  const [category, setCategory] = useState('UTILITIES');
  const [amount, setAmount] = useState('');
  const [expenseDate, setExpenseDate] = useState(new Date().toISOString().slice(0, 10));
  const [description, setDescription] = useState('');
  const [submitting, setSubmitting] = useState(false);

  async function loadExpenses() {
    setLoading(true);
    setError('');
    try {
      const data = await listExpenses(token, business.id, includeArchived);
      setExpenses(data || []);
    } catch (err) {
      setError(err.message || 'Failed to load expenses');
    } finally {
      setLoading(false);
    }
  }

  useEffect(() => {
    loadExpenses();
  }, [business.id, includeArchived]);

  function startEdit(exp) {
    setEditingId(exp.id);
    setCategory(exp.category || 'OTHER');
    setAmount(String(exp.amount || ''));
    setExpenseDate(exp.expenseDate || new Date().toISOString().slice(0, 10));
    setDescription(exp.description || '');
  }

  function resetForm() {
    setEditingId(null);
    setCategory('UTILITIES');
    setAmount('');
    setExpenseDate(new Date().toISOString().slice(0, 10));
    setDescription('');
  }

  async function handleSubmit(e) {
    e.preventDefault();
    setError('');
    setNotice('');
    if (Number(amount) <= 0) {
      setError('Expense amount must be greater than zero.');
      return;
    }
    setSubmitting(true);
    try {
      const payload = {
        category,
        amount: Number(amount),
        expenseDate,
        description: description.trim() || null,
      };
      if (editingId) {
        await updateExpense(token, business.id, editingId, payload);
        setNotice('Expense updated.');
      } else {
        await createExpense(token, business.id, payload);
        setNotice('Expense recorded.');
      }
      resetForm();
      await loadExpenses();
    } catch (err) {
      setError(err.message || 'Failed to save expense');
    } finally {
      setSubmitting(false);
    }
  }

  async function handleArchive(id) {
    setError('');
    try {
      await deleteExpense(token, business.id, id);
      setNotice('Expense archived.');
      await loadExpenses();
    } catch (err) {
      setError(err.message || 'Failed to archive expense');
    }
  }

  async function handleRestore(id) {
    setError('');
    try {
      await restoreExpense(token, business.id, id);
      setNotice('Expense restored.');
      await loadExpenses();
    } catch (err) {
      setError(err.message || 'Failed to restore expense');
    }
  }

  return (
    <div className="panel-stack">
      <div className="card">
        <h2>{editingId ? 'Edit Expense' : `${t('modules.expenses')} — Record Expense`}</h2>
        {error && <div className="alert alert-error">{error}</div>}
        {notice && <div className="alert alert-success">{notice}</div>}

        <form onSubmit={handleSubmit} className="form-grid-2">
          <label className="form-field">
            <span>Category *</span>
            <select value={category} onChange={(e) => setCategory(e.target.value)}>
              {EXPENSE_CATEGORIES.map((cat) => (
                <option key={cat} value={cat}>
                  {cat}
                </option>
              ))}
            </select>
          </label>

          <label className="form-field">
            <span>Amount (₹) *</span>
            <input
              type="number"
              min="0.01"
              step="0.01"
              required
              value={amount}
              onChange={(e) => setAmount(e.target.value)}
            />
          </label>

          <label className="form-field">
            <span>Expense Date *</span>
            <input
              type="date"
              required
              value={expenseDate}
              onChange={(e) => setExpenseDate(e.target.value)}
            />
          </label>

          <label className="form-field">
            <span>Description</span>
            <input
              type="text"
              value={description}
              onChange={(e) => setDescription(e.target.value)}
              placeholder="Electricity bill, staff wages, etc."
            />
          </label>

          <div className="form-span-2 form-actions-row">
            <button type="submit" className="btn btn-primary" disabled={submitting}>
              {submitting ? t('common.loading') : editingId ? 'Update Expense' : 'Add Expense'}
            </button>
            {editingId && (
              <button type="button" className="btn btn-secondary" onClick={resetForm}>
                {t('common.cancel')}
              </button>
            )}
          </div>
        </form>
      </div>

      <div className="card">
        <div className="panel-header-row">
          <h3>Expense Ledger</h3>
          <label className="checkbox-row">
            <input
              type="checkbox"
              checked={includeArchived}
              onChange={(e) => setIncludeArchived(e.target.checked)}
            />
            <span>Show archived</span>
          </label>
        </div>

        {loading ? (
          <p className="muted">{t('common.loading')}</p>
        ) : expenses.length === 0 ? (
          <p className="muted">No expenses found.</p>
        ) : (
          <div className="table-scroll">
            <table className="data-table">
              <thead>
                <tr>
                  <th>Date</th>
                  <th>Category</th>
                  <th>Description</th>
                  <th>Amount</th>
                  <th>Status</th>
                  <th>Actions</th>
                </tr>
              </thead>
              <tbody>
                {expenses.map((exp) => (
                  <tr key={exp.id}>
                    <td>{exp.expenseDate}</td>
                    <td>{exp.category}</td>
                    <td>{exp.description || '—'}</td>
                    <td>₹{Number(exp.amount || 0).toFixed(2)}</td>
                    <td>{exp.archived ? 'Archived' : 'Active'}</td>
                    <td className="action-cell">
                      {!exp.archived ? (
                        <>
                          <button
                            type="button"
                            className="btn btn-secondary btn-sm"
                            onClick={() => startEdit(exp)}
                          >
                            Edit
                          </button>
                          <button
                            type="button"
                            className="btn btn-danger btn-sm"
                            onClick={() => handleArchive(exp.id)}
                          >
                            Archive
                          </button>
                        </>
                      ) : (
                        <button
                          type="button"
                          className="btn btn-secondary btn-sm"
                          onClick={() => handleRestore(exp.id)}
                        >
                          Restore
                        </button>
                      )}
                    </td>
                  </tr>
                ))}
              </tbody>
            </table>
          </div>
        )}
      </div>
    </div>
  );
}
