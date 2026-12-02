import React, { useState, useEffect } from 'react';
import { useConfirm } from '../context/ConfirmContext';
import { useToast } from '../context/ToastContext';
import platformService from '../services/platformService';
import { extractApiError } from '../utils/apiError';

/**
 * Modules another selected module brings with it, mirroring EntitlementRegistry.IMPLIED_BY on the
 * server: booking needs the OPD workflow, and an admission is always billed and settled at
 * discharge, so IPD needs Billing. A required module is locked on while its dependant is selected.
 */
const IMPLIES = { APPOINTMENTS: ['OPD'], IPD: ['BILLING'] };

export const normalizePlanModules = (modules) => {
  const normalized = new Set(modules);
  Object.entries(IMPLIES).forEach(([mod, implied]) => {
    if (normalized.has(mod)) implied.forEach((m) => normalized.add(m));
  });
  return [...normalized];
};

/** The selected module that keeps `mod` switched on, if any. */
export const lockedBy = (mod, modules) =>
  Object.keys(IMPLIES).find((dep) => modules.includes(dep) && IMPLIES[dep].includes(mod)) || null;
/** Capacity a plan can cap (PlanLimit on the server). Blank = unlimited, 0 = not included. */
export const PLAN_LIMITS = [
  { key: 'BEDS', label: 'Beds', short: 'beds' },
  { key: 'ICU_BEDS', label: 'ICU beds', short: 'ICU beds' },
  { key: 'DOCTORS', label: 'Doctors', short: 'doctors' },
  { key: 'STAFF_LOGINS', label: 'Staff logins (admin included)', short: 'logins' },
  { key: 'OT_THEATRES', label: 'Operation theatres', short: 'theatres' },
];

const emptyLimits = () => Object.fromEntries(PLAN_LIMITS.map((l) => [l.key, '']));

/** "10 beds · 3 doctors", or "Unlimited" when the plan caps nothing. */
export const limitsSummary = (limits) => {
  const parts = PLAN_LIMITS.filter(
    (l) => limits?.[l.key] !== null && limits?.[l.key] !== undefined
  ).map((l) => `${limits[l.key]} ${l.short}`);
  return parts.length ? parts.join(' · ') : 'Unlimited';
};

const emptyForm = {
  name: '',
  type: 'HOSPITAL',
  monthlyPrice: '',
  yearlyPrice: '',
  modules: [],
  features: '',
  inClinic: false,
  multiOutlet: false,
  maxOutlets: '',
  limits: emptyLimits(),
};

export default function PlansTab({ hospitalType = null }) {
  const { success } = useToast();
  const confirm = useConfirm();
  const [plans, setPlans] = useState([]);
  const [loading, setLoading] = useState(true);
  const [showModal, setShowModal] = useState(false);
  const [editingPlan, setEditingPlan] = useState(null);
  const [form, setForm] = useState(emptyForm);
  const [error, setError] = useState('');
  const [submitting, setSubmitting] = useState(false);
  const [capabilities, setCapabilities] = useState([]);
  const [catalogError, setCatalogError] = useState('');

  // The tab is always opened from a tenant-type group (Hospital / Clinic /
  // Pharmacy), so the plan type comes from the tab — never from the user.
  const planType = hospitalType || 'HOSPITAL';

  useEffect(() => {
    void loadPlans();
    void loadCapabilities();
  }, [hospitalType]);

  const loadPlans = async () => {
    setLoading(true);
    try {
      const data = await platformService.getPlans(planType);
      setPlans(data);
    } catch {
      setError('Failed to load plans');
    } finally {
      setLoading(false);
    }
  };

  const loadCapabilities = async () => {
    setCatalogError('');
    try {
      setCapabilities(await platformService.getPlanCapabilities(planType));
    } catch {
      setCapabilities([]);
      setCatalogError('Plan capabilities are unavailable. Refresh and try again.');
    }
  };

  const selectableKeys = new Set(capabilities.map((capability) => capability.key));
  const pharmacyTiers = capabilities.filter((capability) => capability.pharmacyTier);
  const pharmacyTierKeys = pharmacyTiers.map((capability) => capability.key);
  const standardModules = capabilities.filter((capability) => !capability.pharmacyTier);

  const openCreate = () => {
    setEditingPlan(null);
    setForm({ ...emptyForm, type: planType });
    setError('');
    setShowModal(true);
  };

  const openEdit = (plan) => {
    setEditingPlan(plan);
    setForm({
      name: plan.name,
      type: plan.type,
      monthlyPrice: plan.monthlyPrice,
      yearlyPrice: plan.yearlyPrice,
      modules: normalizePlanModules(
        (plan.modules || []).filter((module) => selectableKeys.has(module))
      ),
      features: (plan.features || []).join('\n'),
      inClinic: plan.inClinic || false,
      multiOutlet: plan.multiOutlet || false,
      maxOutlets: plan.maxOutlets ?? '',
      limits: Object.fromEntries(PLAN_LIMITS.map((l) => [l.key, plan.limits?.[l.key] ?? ''])),
    });
    setError('');
    setShowModal(true);
  };

  const handleModuleToggle = (mod) => {
    setForm((prev) => {
      if (lockedBy(mod, prev.modules)) return prev;
      const modules = prev.modules.includes(mod)
        ? prev.modules.filter((m) => m !== mod)
        : [...prev.modules, mod];
      return { ...prev, modules: normalizePlanModules(modules) };
    });
  };

  const handleSubmit = async (e) => {
    e.preventDefault();
    if (!form.name.trim()) {
      setError('Plan name is required');
      return;
    }
    if (!form.monthlyPrice || !form.yearlyPrice) {
      setError('Both prices are required');
      return;
    }

    setSubmitting(true);
    setError('');
    const payload = {
      name: form.name.trim(),
      type: form.type,
      monthlyPrice: parseFloat(form.monthlyPrice),
      yearlyPrice: parseFloat(form.yearlyPrice),
      modules: normalizePlanModules(form.modules.filter((module) => selectableKeys.has(module))),
      features: form.features
        .split('\n')
        .map((f) => f.trim())
        .filter(Boolean),
      inClinic: form.inClinic,
      multiOutlet: form.type === 'PHARMACY' && form.modules.includes('MULTI_PHARMACY'),
      maxOutlets:
        form.type === 'PHARMACY' &&
        form.modules.includes('MULTI_PHARMACY') &&
        form.maxOutlets !== ''
          ? parseInt(form.maxOutlets, 10)
          : null,
      limits: Object.fromEntries(
        PLAN_LIMITS.map((l) => [
          l.key,
          form.limits[l.key] === '' || form.limits[l.key] === null
            ? null
            : Number.parseInt(form.limits[l.key], 10),
        ])
      ),
    };

    try {
      if (editingPlan) {
        await platformService.updatePlan(editingPlan.publicId, payload);
        success('Plan updated successfully');
      } else {
        await platformService.createPlan(payload);
        success('Plan created successfully');
      }
      setShowModal(false);
      void loadPlans();
    } catch (err) {
      setError(extractApiError(err, 'Failed to save plan'));
    } finally {
      setSubmitting(false);
    }
  };

  const handleDelete = async (plan) => {
    if (
      !(await confirm({
        title: `Delete plan ${plan.name}?`,
        message: 'This cannot be undone.',
        confirmLabel: 'Delete plan',
      }))
    )
      return;
    try {
      await platformService.deletePlan(plan.publicId);
      success('Plan deleted');
      void loadPlans();
    } catch (err) {
      setError(extractApiError(err, 'Failed to delete plan'));
    }
  };

  const typeBadge = (type) => {
    const colors = {
      HOSPITAL: 'bg-blue-100 text-blue-700',
      CLINIC: 'bg-green-100 text-green-700',
      PHARMACY: 'bg-purple-100 text-purple-700',
    };
    return (
      <span
        className={`px-2 py-0.5 rounded-full text-xs font-semibold ${colors[type] || 'bg-gray-100 text-gray-600'}`}
      >
        {type}
      </span>
    );
  };

  return (
    <div>
      {error && (
        <div className="mb-4 p-3 bg-red-50 border border-red-200 text-red-700 text-sm rounded">
          {error}
        </div>
      )}
      {catalogError && (
        <div className="mb-4 p-3 bg-red-50 border border-red-200 text-red-700 text-sm rounded">
          {catalogError}
        </div>
      )}

      <div className="flex items-center justify-end mb-4">
        <button
          type="button"
          onClick={openCreate}
          disabled={Boolean(catalogError)}
          className="px-4 py-2 bg-gray-900 text-white text-sm font-medium hover:bg-gray-700 transition-colors"
        >
          + Create Plan
        </button>
      </div>

      {loading ? (
        <div className="text-center py-12 text-gray-500">Loading plans...</div>
      ) : plans.length === 0 ? (
        <div className="text-center py-12 text-gray-500">
          No plans found. Create one to get started.
        </div>
      ) : (
        <div className="bg-white border border-gray-200 overflow-x-auto">
          <table className="min-w-full">
            <thead className="bg-gray-50">
              <tr>
                <th className="px-4 py-3 text-left text-xs font-medium text-gray-600 uppercase">
                  Name
                </th>
                <th className="px-4 py-3 text-left text-xs font-medium text-gray-600 uppercase">
                  Type
                </th>
                <th className="px-4 py-3 text-left text-xs font-medium text-gray-600 uppercase">
                  Monthly ₹
                </th>
                <th className="px-4 py-3 text-left text-xs font-medium text-gray-600 uppercase">
                  Yearly ₹
                </th>
                <th className="px-4 py-3 text-left text-xs font-medium text-gray-600 uppercase">
                  Modules
                </th>
                <th className="px-4 py-3 text-left text-xs font-medium text-gray-600 uppercase">
                  Limits
                </th>
                <th className="px-4 py-3 text-right text-xs font-medium text-gray-600 uppercase">
                  Actions
                </th>
              </tr>
            </thead>
            <tbody className="divide-y divide-gray-100">
              {plans.map((plan) => (
                <tr key={plan.publicId} className="hover:bg-gray-50">
                  <td className="px-4 py-3 text-sm font-medium text-gray-900">{plan.name}</td>
                  <td className="px-4 py-3">{typeBadge(plan.type)}</td>
                  <td className="px-4 py-3 text-sm text-gray-700">₹{plan.monthlyPrice}</td>
                  <td className="px-4 py-3 text-sm text-gray-700">₹{plan.yearlyPrice}</td>
                  <td className="px-4 py-3 text-sm text-gray-600">
                    {(plan.modules || []).join(', ') || '—'}
                  </td>
                  <td className="px-4 py-3 text-sm text-gray-600">{limitsSummary(plan.limits)}</td>
                  <td className="px-4 py-3 text-right">
                    <button
                      type="button"
                      onClick={() => openEdit(plan)}
                      className="mr-2 px-3 py-1 text-xs font-medium text-blue-600 border border-blue-200 rounded hover:bg-blue-50"
                    >
                      Edit
                    </button>
                    <button
                      type="button"
                      onClick={() => handleDelete(plan)}
                      className="px-3 py-1 text-xs font-medium text-red-600 border border-red-200 rounded hover:bg-red-50"
                    >
                      Delete
                    </button>
                  </td>
                </tr>
              ))}
            </tbody>
          </table>
        </div>
      )}

      {showModal && (
        <div className="fixed inset-0 bg-black/50 flex items-center justify-center z-50 p-4">
          <div className="bg-white w-full max-w-lg max-h-[90vh] overflow-y-auto rounded-xl shadow-xl">
            <div className="flex items-center justify-between px-6 py-4 border-b">
              <h3 className="text-lg font-bold text-gray-900">
                {editingPlan ? 'Edit Plan' : 'Create Plan'}{' '}
                {typeBadge(editingPlan ? form.type : planType)}
              </h3>
              <button
                type="button"
                onClick={() => setShowModal(false)}
                className="text-gray-400 hover:text-gray-600 text-xl"
              >
                ×
              </button>
            </div>
            <form onSubmit={handleSubmit} className="p-6 space-y-4">
              {error && <p className="text-sm text-red-600">{error}</p>}

              <div>
                <label htmlFor="fld-26" className="block text-sm font-medium text-gray-700 mb-1">
                  Plan Name <span className="text-red-600">*</span>
                </label>
                <input
                  id="fld-26"
                  value={form.name}
                  onChange={(e) => setForm((p) => ({ ...p, name: e.target.value }))}
                  className="w-full border border-gray-300 rounded-lg px-3 py-2 text-sm focus:outline-none focus:ring-2 focus:ring-gray-900"
                  placeholder="e.g. Clinic Essential"
                />
              </div>

              <div className="grid grid-cols-2 gap-4">
                <div>
                  <label htmlFor="fld-25" className="block text-sm font-medium text-gray-700 mb-1">
                    Monthly Price (₹) <span className="text-red-600">*</span>
                  </label>
                  <input
                    id="fld-25"
                    type="number"
                    min="0"
                    step="0.01"
                    value={form.monthlyPrice}
                    onChange={(e) => setForm((p) => ({ ...p, monthlyPrice: e.target.value }))}
                    className="w-full border border-gray-300 rounded-lg px-3 py-2 text-sm focus:outline-none focus:ring-2 focus:ring-gray-900"
                  />
                </div>
                <div>
                  <label htmlFor="fld-24" className="block text-sm font-medium text-gray-700 mb-1">
                    Yearly Price (₹) <span className="text-red-600">*</span>
                  </label>
                  <input
                    id="fld-24"
                    type="number"
                    min="0"
                    step="0.01"
                    value={form.yearlyPrice}
                    onChange={(e) => setForm((p) => ({ ...p, yearlyPrice: e.target.value }))}
                    className="w-full border border-gray-300 rounded-lg px-3 py-2 text-sm focus:outline-none focus:ring-2 focus:ring-gray-900"
                  />
                </div>
              </div>

              {form.type === 'PHARMACY' ? (
                <div>
                  <span className="block text-sm font-medium text-gray-700 mb-2">
                    Pharmacy Plan Type
                  </span>
                  <div className="flex flex-col gap-2">
                    {pharmacyTiers.map(({ key, label }) => (
                      <label key={key} className="flex items-center gap-2 cursor-pointer">
                        <input
                          type="radio"
                          name="pharmacyTier"
                          checked={form.modules.includes(key)}
                          onChange={() =>
                            setForm((p) => ({
                              // tiers are mutually exclusive; drop any other tier, keep non-tier modules
                              ...p,
                              modules: [
                                ...p.modules.filter((m) => !pharmacyTierKeys.includes(m)),
                                key,
                              ],
                              maxOutlets: key === 'MULTI_PHARMACY' ? p.maxOutlets : '',
                            }))
                          }
                          className="accent-gray-900"
                        />
                        <span className="text-sm text-gray-700">{label}</span>
                      </label>
                    ))}
                  </div>
                </div>
              ) : (
                <div>
                  <span className="block text-sm font-medium text-gray-700 mb-2">
                    Enabled Modules
                  </span>
                  <div className="flex flex-wrap gap-2">
                    {standardModules.map(({ key: mod, label }) => (
                      <button
                        type="button"
                        key={mod}
                        onClick={() => handleModuleToggle(mod)}
                        disabled={Boolean(lockedBy(mod, form.modules))}
                        title={
                          lockedBy(mod, form.modules)
                            ? `Included with ${lockedBy(mod, form.modules)}`
                            : undefined
                        }
                        className={`px-3 py-1 text-xs font-medium rounded-full border transition-colors ${
                          form.modules.includes(mod)
                            ? 'bg-gray-900 text-white border-gray-900'
                            : 'bg-white text-gray-600 border-gray-300 hover:bg-gray-50'
                        }`}
                      >
                        {label}
                      </button>
                    ))}
                  </div>
                </div>
              )}

              {form.type !== 'PHARMACY' && (
                <div>
                  <label
                    htmlFor="fld-10006"
                    className="block text-sm font-medium text-gray-700 mb-1"
                  >
                    In-Clinic Medicine
                  </label>
                  <label className="flex items-center gap-2 cursor-pointer">
                    <input
                      id="fld-10006"
                      type="checkbox"
                      checked={form.inClinic}
                      onChange={(e) => setForm((p) => ({ ...p, inClinic: e.target.checked }))}
                      className="rounded"
                    />
                    <span className="text-sm text-gray-700">
                      Enable in-clinic medicine option for this plan
                    </span>
                  </label>
                </div>
              )}

              {form.type === 'PHARMACY' && form.modules.includes('MULTI_PHARMACY') && (
                <div>
                  <label htmlFor="fld-23" className="block text-sm font-medium text-gray-700 mb-1">
                    Maximum Outlets
                  </label>
                  <input
                    id="fld-23"
                    type="number"
                    min="1"
                    step="1"
                    value={form.maxOutlets}
                    onChange={(e) => setForm((p) => ({ ...p, maxOutlets: e.target.value }))}
                    placeholder="Leave blank for unlimited"
                    className="w-56 border border-gray-300 rounded-lg px-3 py-2 text-sm focus:outline-none focus:ring-2 focus:ring-gray-900"
                  />
                  <p className="text-xs text-gray-400 mt-1">
                    Number of pharmacy outlets (medical shops) allowed under one owner. Blank =
                    unlimited.
                  </p>
                </div>
              )}

              {form.type !== 'PHARMACY' && (
                <fieldset>
                  <legend className="block text-sm font-medium text-gray-700 mb-1">Limits</legend>
                  <p className="text-xs text-gray-500 mb-2">
                    Blank = unlimited. 0 = not included. A hospital that reaches a limit is told to
                    call support to upgrade.
                  </p>
                  <div className="grid grid-cols-2 sm:grid-cols-3 gap-3">
                    {PLAN_LIMITS.map((l) => (
                      <label key={l.key} className="text-xs text-gray-600">
                        {l.label}
                        <input
                          type="number"
                          min="0"
                          step="1"
                          value={form.limits[l.key]}
                          onChange={(e) =>
                            setForm((p) => ({
                              ...p,
                              limits: { ...p.limits, [l.key]: e.target.value },
                            }))
                          }
                          placeholder="Unlimited"
                          className="mt-1 w-full border border-gray-300 rounded-lg px-3 py-2 text-sm focus:outline-none focus:ring-2 focus:ring-gray-900"
                        />
                      </label>
                    ))}
                  </div>
                </fieldset>
              )}

              <div>
                <label htmlFor="fld-10005" className="block text-sm font-medium text-gray-700 mb-1">
                  Feature Labels (one per line, display only)
                </label>
                <textarea
                  id="fld-10005"
                  value={form.features}
                  onChange={(e) => setForm((p) => ({ ...p, features: e.target.value }))}
                  rows={5}
                  className="w-full border border-gray-300 rounded-lg px-3 py-2 text-sm focus:outline-none focus:ring-2 focus:ring-gray-900"
                  placeholder={'OPD Management\nDigital Prescription\nGST Billing'}
                />
              </div>

              <div className="flex justify-end gap-3 pt-2">
                <button
                  type="button"
                  onClick={() => setShowModal(false)}
                  className="px-4 py-2 text-sm font-medium text-gray-700 border border-gray-300 rounded-lg hover:bg-gray-50"
                >
                  Cancel
                </button>
                <button
                  type="submit"
                  disabled={submitting}
                  className="px-4 py-2 text-sm font-medium text-white bg-gray-900 rounded-lg hover:bg-gray-700 disabled:opacity-50"
                >
                  {submitting ? 'Saving...' : editingPlan ? 'Update Plan' : 'Create Plan'}
                </button>
              </div>
            </form>
          </div>
        </div>
      )}
    </div>
  );
}
