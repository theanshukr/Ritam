import React, { useState, useEffect, useCallback } from 'react';
import { apiClient } from '../api/client';
import { CheckCircle2, FileDown, Play, RefreshCw, ShieldCheck, XCircle } from 'lucide-react';

export default function ComplianceDecisionView({ selectedProject }) {
  const [assessments, setAssessments] = useState([]);
  const [selected, setSelected] = useState(null);
  const [obligations, setObligations] = useState([]);
  const [evidenceLinks, setEvidenceLinks] = useState([]);
  const [correctiveActions, setCorrectiveActions] = useState([]);
  const [comments, setComments] = useState('');
  const [createGapsInspection, setCreateGapsInspection] = useState(true);

  const [loading, setLoading] = useState(false);
  const [error, setError] = useState('');
  const [notice, setNotice] = useState('');

  const loadData = useCallback(async () => {
    if (!selectedProject?.id) return;
    setLoading(true);
    setError('');
    try {
      const list = await apiClient.listComplianceDecisions(selectedProject.id);
      setAssessments(list || []);
      if (list && list.length > 0) setSelected(list[0]);
      else setSelected(null);
    } catch (err) {
      setError(err.message);
    } finally {
      setLoading(false);
    }
  }, [selectedProject?.id]);

  useEffect(() => {
    loadData();
  }, [loadData]);

  useEffect(() => {
    if (!selectedProject?.id || !selected?.id) {
      setObligations([]);
      setEvidenceLinks([]);
      setCorrectiveActions([]);
      return;
    }
    Promise.all([
      apiClient.getComplianceObligations(selectedProject.id, selected.id),
      apiClient.getComplianceEvidenceLinks(selectedProject.id, selected.id),
      apiClient.getCorrectiveActions(selectedProject.id, selected.id),
    ]).then(([obs, evs, cas]) => {
      setObligations(obs || []);
      setEvidenceLinks(evs || []);
      setCorrectiveActions(cas || []);
    }).catch((e) => setError(e.message));
  }, [selectedProject?.id, selected?.id]);

  const handleGenerate = async () => {
    if (!selectedProject?.id) return;
    setLoading(true);
    setError('');
    setNotice('');
    try {
      const created = await apiClient.generateComplianceDecision(selectedProject.id, {});
      setNotice(`Preliminary compliance decision generated: ${created.overallStatus}`);
      await loadData();
      setSelected(created);
    } catch (err) {
      setError(err.message);
    } finally {
      setLoading(false);
    }
  };

  const handleAuthorityDecision = async (decisionStatus) => {
    if (!selectedProject?.id || !selected?.id) return;
    setError('');
    setNotice('');
    try {
      const updated = await apiClient.applyAuthorityComplianceDecision(selectedProject.id, selected.id, {
        decisionStatus,
        comments,
        createFieldInspectionForGaps: decisionStatus === 'ADDITIONAL_EVIDENCE_REQUIRED' && createGapsInspection,
      });
      setSelected(updated);
      setNotice(`Authority decision recorded: ${updated.decisionStatus}`);
      setComments('');
      await loadData();
    } catch (err) {
      setError(err.message);
    }
  };

  if (!selectedProject) {
    return <div style={{ padding: '32px', color: 'var(--text-secondary)' }}>Select a project to evaluate Phase 8 Obligation Compliance Decisions.</div>;
  }

  return (
    <div style={{ flex: 1, overflowY: 'auto', padding: '24px 32px', backgroundColor: 'var(--bg-canvas)' }}>
      <div style={{ display: 'flex', justifyContent: 'space-between', alignItems: 'center', marginBottom: '20px' }}>
        <div>
          <span className="editorial-kicker" style={{ color: 'var(--color-forest-bright)' }}>
            Phase 8 · Compliance Decision Engine
          </span>
          <h1 style={{ fontFamily: 'var(--font-display)', fontSize: '24px', margin: '4px 0', color: 'var(--text-primary)' }}>
            {selectedProject.name} — Obligation-Wise Compliance Decisions
          </h1>
          <p style={{ fontSize: '13px', color: 'var(--text-secondary)', margin: 0 }}>
            Rule-based deterministic compliance evaluation backed by verified evidence, Phase 5–7 outputs, and mandatory human authority sign-off.
          </p>
        </div>
        <div style={{ display: 'flex', gap: '8px', alignItems: 'center' }}>
          {assessments.length > 0 && (
            <select
              aria-label="Select compliance assessment"
              value={selected?.id || ''}
              onChange={(e) => {
                const match = assessments.find((a) => a.id === e.target.value);
                if (match) setSelected(match);
              }}
              style={{ padding: '7px 10px', borderRadius: '4px', border: '1px solid var(--border-light)', backgroundColor: '#fff', fontSize: '12px' }}
            >
              {assessments.map((a) => (
                <option key={a.id} value={a.id}>
                  {a.overallStatus} · {a.decisionStatus} ({a.createdAt ? new Date(a.createdAt).toLocaleDateString() : 'Draft'})
                </option>
              ))}
            </select>
          )}
          <button onClick={handleGenerate} disabled={loading} style={{ display: 'flex', alignItems: 'center', gap: '6px', padding: '8px 14px', borderRadius: '4px', border: 'none', backgroundColor: 'var(--color-forest)', color: '#fff', fontSize: '12px', fontWeight: 600, cursor: 'pointer' }}>
            <Play size={14} /> Evaluate Compliance
          </button>
          <button onClick={loadData} disabled={loading} style={{ display: 'flex', alignItems: 'center', gap: '6px', padding: '8px 14px', borderRadius: '4px', border: '1px solid var(--border-light)', backgroundColor: '#fff', fontSize: '12px', fontWeight: 600, cursor: 'pointer' }}>
            <RefreshCw size={14} /> Refresh
          </button>
        </div>
      </div>

      {error && <div style={{ padding: '12px 16px', marginBottom: '16px', borderRadius: '4px', backgroundColor: '#fef2f2', border: '1px solid #fecaca', color: '#991b1b', fontSize: '13px' }}>{error}</div>}
      {notice && <div style={{ padding: '12px 16px', marginBottom: '16px', borderRadius: '4px', backgroundColor: '#f0fdf4', border: '1px solid #bbf7d0', color: '#166534', fontSize: '13px' }}>{notice}</div>}

      {/* KPI Strip */}
      <div style={{ display: 'grid', gridTemplateColumns: 'repeat(6, 1fr)', gap: '12px', marginBottom: '20px' }}>
        {[
          { label: 'Overall Status', value: selected?.overallStatus ?? '—' },
          { label: 'Authority Decision', value: selected?.decisionStatus ?? '—' },
          { label: 'Compliant', value: selected?.compliantCount ?? 0 },
          { label: 'Partially Compliant', value: selected?.partiallyCompliantCount ?? 0 },
          { label: 'Non-Compliant / Overdue', value: (selected?.nonCompliantCount ?? 0) + (selected?.overdueCount ?? 0) },
          { label: 'Insufficient / Pending', value: (selected?.insufficientEvidenceCount ?? 0) + (selected?.pendingVerificationCount ?? 0) },
        ].map((c) => (
          <div key={c.label} style={{ backgroundColor: '#fff', border: '1px solid var(--border-light)', borderRadius: '8px', padding: '14px' }}>
            <div style={{ fontSize: '11px', fontWeight: 700, color: 'var(--text-secondary)', textTransform: 'uppercase' }}>{c.label}</div>
            <div style={{ fontSize: '18px', fontWeight: 700, marginTop: '4px' }}>{c.value}</div>
          </div>
        ))}
      </div>

      {!selected ? (
        <div style={{ backgroundColor: '#fff', border: '1px solid var(--border-light)', borderRadius: '8px', padding: '32px', textAlign: 'center', color: 'var(--text-secondary)' }}>
          <ShieldCheck size={28} style={{ opacity: 0.6, marginBottom: '8px' }} />
          <div>Click <strong>Evaluate Compliance</strong> to compute obligation-wise deterministic compliance decisions.</div>
        </div>
      ) : (
        <div style={{ display: 'flex', flexDirection: 'column', gap: '18px' }}>
          <div style={{ backgroundColor: '#fff', border: '1px solid var(--border-light)', borderRadius: '8px', padding: '16px', overflowX: 'auto' }}>
            <div style={{ display: 'flex', justifyContent: 'space-between', alignItems: 'center', marginBottom: '12px' }}>
              <h3 style={{ margin: 0, fontSize: '15px' }}>Obligation-Wise Compliance Matrix ({obligations.length})</h3>
              <a
                href={`${import.meta.env.VITE_API_URL || 'http://localhost:8000/api/v1'}/projects/${selectedProject.id}/compliance-decisions/${selected.id}/report.pdf`}
                target="_blank"
                rel="noreferrer"
                style={{ display: 'flex', alignItems: 'center', gap: '5px', fontSize: '12px', fontWeight: 600, color: 'var(--color-forest)' }}
              >
                <FileDown size={14} /> Download PDF Report
              </a>
            </div>
            <table style={{ width: '100%', borderCollapse: 'collapse', fontSize: '12px' }}>
              <thead>
                <tr style={{ textAlign: 'left', borderBottom: '1px solid var(--border-light)', color: 'var(--text-secondary)' }}>
                  <th style={{ padding: '8px' }}>Obligation</th>
                  <th style={{ padding: '8px' }}>Rule Type</th>
                  <th style={{ padding: '8px' }}>Target / Verified</th>
                  <th style={{ padding: '8px' }}>Method</th>
                  <th style={{ padding: '8px' }}>Compliance Status</th>
                  <th style={{ padding: '8px' }}>Evidence</th>
                </tr>
              </thead>
              <tbody>
                {obligations.map((ob) => (
                  <tr key={ob.id} style={{ borderBottom: '1px solid var(--border-light)' }}>
                    <td style={{ padding: '8px', maxWidth: '280px' }}>{ob.obligationDescription}</td>
                    <td style={{ padding: '8px' }}>{ob.ruleType}</td>
                    <td style={{ padding: '8px' }}>{ob.requiredTarget != null ? `${ob.verifiedAchievement ?? 0} / ${ob.requiredTarget} ${ob.targetUnit || ''}` : 'N/A'}</td>
                    <td style={{ padding: '8px', fontSize: '11px', color: 'var(--text-secondary)' }}>{ob.calculationMethod}</td>
                    <td style={{ padding: '8px', fontWeight: 700 }}>{ob.complianceStatus}</td>
                    <td style={{ padding: '8px' }}>{ob.evidenceSufficiency}</td>
                  </tr>
                ))}
              </tbody>
            </table>
          </div>

          <div style={{ display: 'grid', gridTemplateColumns: '1fr 1fr', gap: '16px' }}>
            <div style={{ backgroundColor: '#fff', border: '1px solid var(--border-light)', borderRadius: '8px', padding: '16px', fontSize: '12px' }}>
              <h4 style={{ margin: '0 0 10px 0', fontSize: '14px' }}>Cross-Phase Evidence Traceability ({evidenceLinks.length})</h4>
              <div style={{ maxHeight: '200px', overflowY: 'auto' }}>
                {evidenceLinks.map((e) => (
                  <div key={e.id} style={{ padding: '6px 0', borderBottom: '1px solid var(--border-light)' }}>
                    <strong>{e.evidenceSourcePhase}</strong> · {e.evidenceType} ({e.verificationStatus})
                  </div>
                ))}
              </div>
            </div>

            <div style={{ backgroundColor: '#fff', border: '1px solid var(--border-light)', borderRadius: '8px', padding: '16px', fontSize: '12px' }}>
              <h4 style={{ margin: '0 0 10px 0', fontSize: '14px' }}>Authority Decision &amp; Gap Inspection Dispatch</h4>
              <input value={comments} onChange={(e) => setComments(e.target.value)} placeholder="Authority decision comments..." style={{ width: '100%', padding: '8px', marginBottom: '8px', border: '1px solid var(--border-light)', borderRadius: '4px' }} />
              <label style={{ display: 'flex', alignItems: 'center', gap: '6px', marginBottom: '10px' }}>
                <input type="checkbox" checked={createGapsInspection} onChange={(e) => setCreateGapsInspection(e.target.checked)} />
                Auto-create Phase 7 Field Inspection for evidence gaps when requesting additional evidence
              </label>
              <div style={{ display: 'flex', gap: '8px', flexWrap: 'wrap' }}>
                <button onClick={() => handleAuthorityDecision('APPROVED')} style={{ display: 'flex', alignItems: 'center', gap: '4px', padding: '8px 12px', backgroundColor: '#15803d', color: '#fff', border: 'none', borderRadius: '4px', fontWeight: 600, cursor: 'pointer' }}>
                  <CheckCircle2 size={14} /> Approve Decision
                </button>
                <button onClick={() => handleAuthorityDecision('ADDITIONAL_EVIDENCE_REQUIRED')} style={{ padding: '8px 12px', backgroundColor: '#b45309', color: '#fff', border: 'none', borderRadius: '4px', fontWeight: 600, cursor: 'pointer' }}>
                  Request Additional Evidence
                </button>
                <button onClick={() => handleAuthorityDecision('REJECTED')} style={{ display: 'flex', alignItems: 'center', gap: '4px', padding: '8px 12px', backgroundColor: '#b91c1c', color: '#fff', border: 'none', borderRadius: '4px', fontWeight: 600, cursor: 'pointer' }}>
                  <XCircle size={14} /> Reject
                </button>
              </div>
              {correctiveActions.length > 0 && (
                <div style={{ marginTop: '10px', borderTop: '1px solid var(--border-light)', paddingTop: '8px' }}>
                  <strong>Corrective Actions:</strong> {correctiveActions.length}
                </div>
              )}
            </div>
          </div>
        </div>
      )}
    </div>
  );
}
