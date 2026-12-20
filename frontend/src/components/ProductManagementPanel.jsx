import { useCallback, useEffect, useMemo, useState } from 'react';
import { useAuth } from '../context/AuthContext';
import {
  activateProduct,
  createProduct,
  deactivateProduct,
  listProducts,
  updateProduct,
} from '../services/productApi';

const TYPE_CONFIG = {
  BAKERY: {
    title: 'Bakery Product Catalog',
    subtitle: 'Manage breads, pastries, cakes, pricing, shelf life, allergens, and batch sizes.',
    addLabel: '+ Add Bakery Product',
    categories: ['Breads', 'Pastries', 'Cakes', 'Cookies', 'Savory', 'Beverages'],
    units: ['piece', 'loaf', 'box', 'dozen', 'kg', 'pack'],
    namePlaceholder: 'e.g. Artisan Sourdough Loaf',
  },
  STATIONERY: {
    title: 'Stationery Product Catalog',
    subtitle: 'Manage notebooks, pens, office supplies, pricing, SKUs, brands, and variants.',
    addLabel: '+ Add Stationery Product',
    categories: ['Notebooks', 'Pens & Pencils', 'Art Supplies', 'Office Supplies', 'Folders & Files', 'Paper'],
    units: ['piece', 'pack', 'box', 'ream', 'set', 'dozen'],
    namePlaceholder: 'e.g. A4 Hardcover Notebook',
  },
};

function createEmptyForm(businessType) {
  return {
    name: '',
    category: '',
    sellingPrice: '',
    costPrice: '',
    unit: businessType === 'BAKERY' ? 'piece' : 'piece',
    stockQuantity: '0',
    description: '',
    shelfLifeDays: '',
    perishable: true,
    allergens: '',
    batchSize: '',
    sku: '',
    brand: '',
    packSize: '',
    variant: '',
  };
}

function productToForm(product) {
  return {
    name: product.name || '',
    category: product.category || '',
    sellingPrice: product.sellingPrice != null ? String(product.sellingPrice) : '',
    costPrice: product.costPrice != null ? String(product.costPrice) : '',
    unit: product.unit || 'piece',
    stockQuantity: product.stockQuantity != null ? String(product.stockQuantity) : '0',
    description: product.description || '',
    shelfLifeDays: product.shelfLifeDays != null ? String(product.shelfLifeDays) : '',
    perishable: product.perishable ?? true,
    allergens: product.allergens || '',
    batchSize: product.batchSize != null ? String(product.batchSize) : '',
    sku: product.sku || '',
    brand: product.brand || '',
    packSize: product.packSize != null ? String(product.packSize) : '',
    variant: product.variant || '',
  };
}

function formatMoney(value) {
  const num = Number(value);
  return Number.isFinite(num) ? `$${num.toFixed(2)}` : '—';
}

export default function ProductManagementPanel({ business }) {
  const { token } = useAuth();
  const isBakery = business.businessType === 'BAKERY';
  const config = TYPE_CONFIG[business.businessType] || TYPE_CONFIG.STATIONERY;

  const [products, setProducts] = useState([]);
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState('');
  const [notice, setNotice] = useState('');

  const [statusFilter, setStatusFilter] = useState('all');
  const [categoryFilter, setCategoryFilter] = useState('');
  const [searchQuery, setSearchQuery] = useState('');

  const [showForm, setShowForm] = useState(false);
  const [editingProduct, setEditingProduct] = useState(null);
  const [form, setForm] = useState(() => createEmptyForm(business.businessType));
  const [formError, setFormError] = useState('');
  const [saving, setSaving] = useState(false);
  const [togglingId, setTogglingId] = useState(null);

  const loadCatalog = useCallback(async () => {
    setLoading(true);
    setError('');
    try {
      const data = await listProducts(token, business.id);
      setProducts(data);
    } catch (err) {
      setError(err.message);
    } finally {
      setLoading(false);
    }
  }, [token, business.id]);

  useEffect(() => {
    setShowForm(false);
    setEditingProduct(null);
    setForm(createEmptyForm(business.businessType));
    setFormError('');
    setNotice('');
    loadCatalog();
  }, [business.id, business.businessType, loadCatalog]);

  function openCreateForm() {
    setEditingProduct(null);
    setForm(createEmptyForm(business.businessType));
    setFormError('');
    setNotice('');
    setShowForm(true);
  }

  function openEditForm(product) {
    setEditingProduct(product);
    setForm(productToForm(product));
    setFormError('');
    setNotice('');
    setShowForm(true);
  }

  function closeForm() {
    setShowForm(false);
    setEditingProduct(null);
    setFormError('');
  }

  function updateField(field, value) {
    setForm((prev) => ({ ...prev, [field]: value }));
  }

  async function handleSubmit(e) {
    e.preventDefault();
    setFormError('');
    setNotice('');

    const trimmedName = form.name.trim();
    const trimmedCategory = form.category.trim();
    const trimmedUnit = form.unit.trim();
    const selling = Number(form.sellingPrice);
    const cost = Number(form.costPrice);
    const stockQty = form.stockQuantity === '' ? 0 : Number(form.stockQuantity);

    if (trimmedName.length < 2 || trimmedName.length > 150) {
      setFormError('Product name must be between 2 and 150 characters.');
      return;
    }
    if (trimmedCategory.length < 2 || trimmedCategory.length > 80) {
      setFormError('Category must be between 2 and 80 characters.');
      return;
    }
    if (!Number.isFinite(selling) || selling <= 0) {
      setFormError('Selling price must be greater than 0.');
      return;
    }
    if (!Number.isFinite(cost) || cost < 0) {
      setFormError('Cost price must be 0 or greater.');
      return;
    }
    if (!trimmedUnit || trimmedUnit.length > 30) {
      setFormError('Unit is required (max 30 characters).');
      return;
    }
    if (!Number.isInteger(stockQty) || stockQty < 0) {
      setFormError('Available stock must be a whole number of 0 or greater.');
      return;
    }

    const payload = {
      name: trimmedName,
      category: trimmedCategory,
      sellingPrice: Number(selling.toFixed(2)),
      costPrice: Number(cost.toFixed(2)),
      unit: trimmedUnit,
      stockQuantity: stockQty,
      description: form.description.trim() || null,
    };

    if (isBakery) {
      if (form.shelfLifeDays !== '') {
        const shelfLife = Number(form.shelfLifeDays);
        if (!Number.isInteger(shelfLife) || shelfLife < 1) {
          setFormError('Shelf life days must be a whole number of at least 1.');
          return;
        }
        payload.shelfLifeDays = shelfLife;
      }
      if (form.batchSize !== '') {
        const batch = Number(form.batchSize);
        if (!Number.isInteger(batch) || batch < 1) {
          setFormError('Batch size must be a whole number of at least 1.');
          return;
        }
        payload.batchSize = batch;
      }
      payload.perishable = Boolean(form.perishable);
      payload.allergens = form.allergens.trim() || null;
    } else {
      if (form.packSize !== '') {
        const pack = Number(form.packSize);
        if (!Number.isInteger(pack) || pack < 1) {
          setFormError('Pack size must be a whole number of at least 1.');
          return;
        }
        payload.packSize = pack;
      }
      payload.sku = form.sku.trim() || null;
      payload.brand = form.brand.trim() || null;
      payload.variant = form.variant.trim() || null;
    }

    setSaving(true);
    try {
      if (editingProduct) {
        const updated = await updateProduct(token, business.id, editingProduct.id, payload);
        setProducts((prev) => prev.map((p) => (p.id === updated.id ? updated : p)));
        setNotice(`Updated "${updated.name}".`);
      } else {
        const created = await createProduct(token, business.id, payload);
        setProducts((prev) => [created, ...prev]);
        setNotice(`Added "${created.name}" to ${business.name}.`);
      }
      closeForm();
    } catch (err) {
      setFormError(err.message);
    } finally {
      setSaving(false);
    }
  }

  async function handleToggleActive(product) {
    setError('');
    setNotice('');
    setTogglingId(product.id);
    try {
      const updated = product.active
        ? await deactivateProduct(token, business.id, product.id)
        : await activateProduct(token, business.id, product.id);
      setProducts((prev) => prev.map((p) => (p.id === updated.id ? updated : p)));
      setNotice(
        updated.active
          ? `Reactivated "${updated.name}".`
          : `Deactivated "${updated.name}".`
      );
    } catch (err) {
      setError(err.message);
    } finally {
      setTogglingId(null);
    }
  }

  const availableCategories = useMemo(() => {
    const unique = new Set(products.map((p) => p.category).filter(Boolean));
    return Array.from(unique).sort((a, b) => a.localeCompare(b));
  }, [products]);

  const filteredProducts = useMemo(() => {
    const query = searchQuery.trim().toLowerCase();
    return products.filter((p) => {
      if (statusFilter === 'active' && !p.active) return false;
      if (statusFilter === 'inactive' && p.active) return false;
      if (categoryFilter && p.category !== categoryFilter) return false;
      if (!query) return true;
      const haystack = [
        p.name,
        p.category,
        p.description,
        p.allergens,
        p.sku,
        p.brand,
        p.variant,
      ]
        .filter(Boolean)
        .join(' ')
        .toLowerCase();
      return haystack.includes(query);
    });
  }, [products, statusFilter, categoryFilter, searchQuery]);

  const activeCount = products.filter((p) => p.active).length;
  const inactiveCount = products.length - activeCount;

  return (
    <section className="product-workspace">
      <div className="section-header-row">
        <div>
          <h2 className="section-title">{config.title}</h2>
          <p className="subtitle">{config.subtitle}</p>
        </div>
        <div className="header-actions">
          <button type="button" className="btn btn-outline" onClick={loadCatalog} disabled={loading}>
            {loading ? 'Refreshing...' : 'Refresh'}
          </button>
          <button type="button" className="btn" onClick={openCreateForm}>
            {config.addLabel}
          </button>
        </div>
      </div>

      {notice && <div className="alert alert-success">{notice}</div>}
      {error && <div className="alert alert-error">{error}</div>}

      <div className="stats-bar product-stats">
        <div className="stat-pill">
          <span className="stat-label">Total Products</span>
          <strong>{products.length}</strong>
        </div>
        <div className="stat-pill">
          <span className="stat-label">Active</span>
          <strong>{activeCount}</strong>
        </div>
        <div className="stat-pill">
          <span className="stat-label">Deactivated</span>
          <strong>{inactiveCount}</strong>
        </div>
      </div>

      {showForm && (
        <section className="card product-form-card">
          <div className="card-header">
            <h3 className="card-title">
              {editingProduct
                ? `Edit Product: ${editingProduct.name}`
                : isBakery
                ? 'New Bakery Product'
                : 'New Stationery Product'}
            </h3>
            <button type="button" className="btn btn-outline" onClick={closeForm}>
              Close
            </button>
          </div>

          {formError && <div className="alert alert-error">{formError}</div>}

          <form onSubmit={handleSubmit} className="form">
            <div className="form-row">
              <label className="field">
                <span>Product Name *</span>
                <input
                  type="text"
                  required
                  minLength={2}
                  maxLength={150}
                  value={form.name}
                  onChange={(e) => updateField('name', e.target.value)}
                  placeholder={config.namePlaceholder}
                />
              </label>

              <label className="field">
                <span>Category *</span>
                <input
                  type="text"
                  required
                  minLength={2}
                  maxLength={80}
                  list={`categories-${business.businessType}`}
                  value={form.category}
                  onChange={(e) => updateField('category', e.target.value)}
                  placeholder={config.categories[0]}
                />
                <datalist id={`categories-${business.businessType}`}>
                  {config.categories.map((cat) => (
                    <option key={cat} value={cat} />
                  ))}
                </datalist>
              </label>
            </div>

            <div className="form-row-3">
              <label className="field">
                <span>Selling Price ($) *</span>
                <input
                  type="number"
                  step="0.01"
                  min="0.01"
                  required
                  value={form.sellingPrice}
                  onChange={(e) => updateField('sellingPrice', e.target.value)}
                  placeholder="0.00"
                />
              </label>

              <label className="field">
                <span>Cost Price ($) *</span>
                <input
                  type="number"
                  step="0.01"
                  min="0"
                  required
                  value={form.costPrice}
                  onChange={(e) => updateField('costPrice', e.target.value)}
                  placeholder="0.00"
                />
              </label>

              <label className="field">
                <span>Unit *</span>
                <input
                  type="text"
                  required
                  maxLength={30}
                  list={`units-${business.businessType}`}
                  value={form.unit}
                  onChange={(e) => updateField('unit', e.target.value)}
                  placeholder={config.units[0]}
                />
                <datalist id={`units-${business.businessType}`}>
                  {config.units.map((unit) => (
                    <option key={unit} value={unit} />
                  ))}
                </datalist>
              </label>

              <label className="field">
                <span>Available Stock</span>
                <input
                  type="number"
                  min="0"
                  step="1"
                  value={form.stockQuantity}
                  onChange={(e) => updateField('stockQuantity', e.target.value)}
                  placeholder="0"
                />
              </label>
            </div>

            {isBakery ? (
              <div className="type-fields-box type-fields-bakery">
                <span className="sidebar-label">Bakery-Specific Product Details</span>
                <div className="form-row">
                  <label className="field">
                    <span>Shelf Life (Days)</span>
                    <input
                      type="number"
                      min="1"
                      value={form.shelfLifeDays}
                      onChange={(e) => updateField('shelfLifeDays', e.target.value)}
                      placeholder="e.g. 3"
                    />
                  </label>

                  <label className="field">
                    <span>Batch Size</span>
                    <input
                      type="number"
                      min="1"
                      value={form.batchSize}
                      onChange={(e) => updateField('batchSize', e.target.value)}
                      placeholder="e.g. 16"
                    />
                  </label>
                </div>

                <div className="form-row">
                  <label className="field">
                    <span>Allergens</span>
                    <input
                      type="text"
                      maxLength={255}
                      value={form.allergens}
                      onChange={(e) => updateField('allergens', e.target.value)}
                      placeholder="e.g. Wheat, Dairy, Tree Nuts"
                    />
                  </label>

                  <label className="checkbox-field">
                    <input
                      type="checkbox"
                      checked={Boolean(form.perishable)}
                      onChange={(e) => updateField('perishable', e.target.checked)}
                    />
                    <span>Perishable item (requires freshness tracking)</span>
                  </label>
                </div>
              </div>
            ) : (
              <div className="type-fields-box type-fields-stationery">
                <span className="sidebar-label">Stationery-Specific Product Details</span>
                <div className="form-row">
                  <label className="field">
                    <span>SKU</span>
                    <input
                      type="text"
                      maxLength={60}
                      value={form.sku}
                      onChange={(e) => updateField('sku', e.target.value)}
                      placeholder="e.g. NB-A4-200"
                    />
                  </label>

                  <label className="field">
                    <span>Brand</span>
                    <input
                      type="text"
                      maxLength={100}
                      value={form.brand}
                      onChange={(e) => updateField('brand', e.target.value)}
                      placeholder="e.g. Classmate, Faber-Castell"
                    />
                  </label>
                </div>

                <div className="form-row">
                  <label className="field">
                    <span>Pack Size</span>
                    <input
                      type="number"
                      min="1"
                      value={form.packSize}
                      onChange={(e) => updateField('packSize', e.target.value)}
                      placeholder="e.g. 10"
                    />
                  </label>

                  <label className="field">
                    <span>Color / Variant</span>
                    <input
                      type="text"
                      maxLength={100}
                      value={form.variant}
                      onChange={(e) => updateField('variant', e.target.value)}
                      placeholder="e.g. Ruled Black, 0.7mm Blue"
                    />
                  </label>
                </div>
              </div>
            )}

            <label className="field">
              <span>Description</span>
              <textarea
                rows={2}
                maxLength={500}
                value={form.description}
                onChange={(e) => updateField('description', e.target.value)}
                placeholder="Optional product notes"
              />
            </label>

            <div className="form-actions">
              <button type="button" className="btn btn-outline" onClick={closeForm} disabled={saving}>
                Cancel
              </button>
              <button type="submit" className="btn" disabled={saving}>
                {saving
                  ? 'Saving...'
                  : editingProduct
                  ? 'Update Product'
                  : 'Save Product'}
              </button>
            </div>
          </form>
        </section>
      )}

      <section className="card">
        <div className="table-toolbar">
          <input
            type="search"
            className="toolbar-input"
            value={searchQuery}
            onChange={(e) => setSearchQuery(e.target.value)}
            placeholder={
              isBakery
                ? 'Search bakery products, categories, allergens...'
                : 'Search stationery products, SKUs, brands...'
            }
          />

          <select
            className="toolbar-select"
            value={categoryFilter}
            onChange={(e) => setCategoryFilter(e.target.value)}
            aria-label="Filter by category"
          >
            <option value="">All Categories</option>
            {availableCategories.map((cat) => (
              <option key={cat} value={cat}>
                {cat}
              </option>
            ))}
          </select>

          <select
            className="toolbar-select"
            value={statusFilter}
            onChange={(e) => setStatusFilter(e.target.value)}
            aria-label="Filter by status"
          >
            <option value="all">All Statuses</option>
            <option value="active">Active Only</option>
            <option value="inactive">Deactivated Only</option>
          </select>
        </div>

        {loading && products.length === 0 ? (
          <p className="meta">Loading products...</p>
        ) : filteredProducts.length === 0 ? (
          <div className="empty-state compact-empty">
            <p className="subtitle">
              {products.length === 0
                ? `No products added to ${business.name} yet.`
                : 'No products match your current filter.'}
            </p>
            {products.length === 0 && (
              <button type="button" className="btn" onClick={openCreateForm}>
                {config.addLabel}
              </button>
            )}
          </div>
        ) : (
          <div className="table-wrap">
            <table className="data-table">
              <thead>
                <tr>
                  <th>Product</th>
                  <th>Category</th>
                  <th>Selling / Cost</th>
                  <th>Unit &amp; Stock</th>
                  <th>{isBakery ? 'Bakery Details' : 'Stationery Details'}</th>
                  <th>Status</th>
                  <th>Actions</th>
                </tr>
              </thead>
              <tbody>
                {filteredProducts.map((product) => (
                  <tr key={product.id} className={product.active ? '' : 'row-inactive'}>
                    <td>
                      <div className="table-primary-text">{product.name}</div>
                      {product.description && (
                        <div className="table-sub-text">{product.description}</div>
                      )}
                    </td>
                    <td>{product.category}</td>
                    <td>
                      <div className="table-primary-text">{formatMoney(product.sellingPrice)}</div>
                      <div className="table-sub-text">
                        Cost: {formatMoney(product.costPrice)} · Margin: {formatMoney(product.profitMargin)}
                      </div>
                    </td>
                    <td>
                      <div className="table-primary-text">{product.stockQuantity ?? 0} {product.unit}</div>
                      <div className="table-sub-text">
                        {(product.stockQuantity ?? 0) > 0 ? 'In stock' : 'Out of stock'}
                      </div>
                    </td>
                    <td>
                      {isBakery ? (
                        <div className="spec-chips">
                          {product.shelfLifeDays != null && (
                            <span className="spec-chip">Shelf life: {product.shelfLifeDays}d</span>
                          )}
                          {product.batchSize != null && (
                            <span className="spec-chip">Batch: {product.batchSize}</span>
                          )}
                          <span className="spec-chip">
                            {product.perishable ? 'Perishable' : 'Non-perishable'}
                          </span>
                          {product.allergens && (
                            <span className="spec-chip">Allergens: {product.allergens}</span>
                          )}
                        </div>
                      ) : (
                        <div className="spec-chips">
                          {product.sku && <span className="spec-chip mono-text">SKU: {product.sku}</span>}
                          {product.brand && <span className="spec-chip">Brand: {product.brand}</span>}
                          {product.packSize != null && (
                            <span className="spec-chip">Pack: {product.packSize}</span>
                          )}
                          {product.variant && (
                            <span className="spec-chip">Variant: {product.variant}</span>
                          )}
                          {!product.sku && !product.brand && product.packSize == null && !product.variant && (
                            <span className="table-sub-text">—</span>
                          )}
                        </div>
                      )}
                    </td>
                    <td>
                      <span className={`badge ${product.active ? 'badge-ok' : 'badge-err'}`}>
                        {product.active ? 'ACTIVE' : 'INACTIVE'}
                      </span>
                    </td>
                    <td>
                      <div className="table-actions">
                        <button
                          type="button"
                          className="btn btn-outline"
                          onClick={() => openEditForm(product)}
                        >
                          Edit
                        </button>
                        <button
                          type="button"
                          className={`btn btn-outline ${
                            product.active ? 'btn-outline-danger' : ''
                          }`}
                          disabled={togglingId === product.id}
                          onClick={() => handleToggleActive(product)}
                        >
                          {togglingId === product.id
                            ? 'Updating...'
                            : product.active
                            ? 'Deactivate'
                            : 'Activate'}
                        </button>
                      </div>
                    </td>
                  </tr>
                ))}
              </tbody>
            </table>
          </div>
        )}
      </section>
    </section>
  );
}
