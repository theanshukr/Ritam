import React, { useState, useEffect, useCallback } from 'react';
import { apiClient } from '../api/client';
import { AlertCircle, CheckCircle2, Play, RefreshCw, ShieldAlert, XCircle } from 'lucide-react';

const RISK_COLORS = {
  LOW: { bg: '#f0fdf4', text: '#166534' },
  MODERATE: { bg: '#fffbeb', text: '#b45309' },
  HIGH: { bg: '#fff7ed', text: '#c2410c' },
  CRITICAL: { bg: '#fef2f2', text: '#991b1b' },
};

export default function RiskIntelligenceView({ selectedProject }) {
  const [assessments, setAssessments] = useState([]);
  const [selectedAssessment, setSelectedAssessment] = useState(null);
  const [obligations, setObligations] = useState([]);
  const [selectedObligation, setSelectedObligation] = useState(null);
  const [factors, setFactors] = useState([]);
  const [recommendations, setRecommendations] = useState([]);
  const [evidenceLinks, setEvidenceLinks] = useState([]);
  const [aiInterpretation, setAiInterpretation] = useState(null);
  const [alerts, setAlerts] = useState([]);
  const [reviewHistory, setReviewHistory] = useState([]);

  const [loading, setLoading] = useState(false);
  const [error, setError] = useState('');
  const [notice, setNotice] = useState('');
  const [reviewComment, setReviewComment] = useState('');

  const loadData = useCallback(async () => {
    if (!selectedProject?.id) return;
    setLoading(true);
    setError('');
    try {
      const [list, alertList] = await Promise.all([
        apiClient.listRiskAssessments(selectedProject.id),
        apiClient.getRiskAlerts(selectedProject.id),
      ]);
      setAssessments(list || []);
      setAlerts(alertList || []);
      if (list && list.length > 0) {
        setSelectedAssessment(list[0]);
      } else {
        setSelectedAssessment(null);
      }
    } catch (err) {
      setError(err.message || 'Failed to load risk assessments');
    } finally {
      setLoading(false);
    }
  }, [selectedProject?.id]);

  const loadDetails = useCallback(async (assessment) => {
    if (!selectedProject?.id || !assessment?.id) {
      setObligations([]);
      setFactors([]);
      setRecommendations([]);
      setEvidenceLinks([]);
      setAiInterpretation(null);
      setReviewHistory([]);
      return;
    }
    try {
      const [ob, fac, rec, ev, ai, hist] = await Promise.all([
        apiClient.getRiskObligations(selectedProject.id, assessment.id),
        apiClient.getRiskFactors(selectedProject.id, assessment.id),
        apiClient.getRiskRecommendations(selectedProject.id, assessment.id),
        apiClient.getRiskEvidenceLinks(selectedProject.id, assessment.id),
        apiClient.getRiskAiInterpretation(selectedProject.id, assessment.id),
        apiClient.getRiskHistory(selectedProject.id, assessment.id),
      ]);
      setObligations(ob || []);
      setFactors(fac || []);
      setRecommendations(rec || []);
      setEvidenceLinks(ev || []);
      setAiInterpretation(ai);
      setReviewHistory(hist || []);
      if (ob && ob.length > 0) setSelectedObligation(ob[0]);
    } catch (err) {
      setError(err.message || 'Failed to load risk assessment details');
    }
  }, [selectedProject?.id]);

  useEffect(() => {
    loadData();
  }, [loadData]);

  useEffect(() => {
    loadDetails(selectedAssessment);
  }, [selectedAssessment, loadDetails]);

  const handleCalculateRisk = async () => {
    if (!selectedProject?.id) return;
    setLoading(true);
    setError('');
    setNotice('');
    try {
      const created = await apiClient.createRiskAssessment(selectedProject.id, {});
      setNotice(`Calculated deterministic risk score: ${created.overallRiskScore} (${created.riskCategory})`);
      await loadData();
      setSelectedAssessment(created);
    } catch (err) {
      setError(err.message);
    } finally {
      setLoading(false);
    }
  };

  const handleReviewAction = async (fn, label) => {
    if (!selectedProject?.id || !selectedAssessment?.id) return;
    setError('');
    setNotice('');
    try {
      const updated = await fn(selectedProject.id, selectedAssessment.id, reviewComment);
      setSelectedAssessment(updated);
      setNotice(`Risk assessment ${label}.`);
      setReviewComment('');
      await loadData();
      await loadDetails(updated);
    } catch (err) {
      setError(err.message);
    }
  };

  const handleAlertStatus = async (alertId, status) => {
    if (!selectedProject?.id) return;
    try {
      await apiClient.updateRiskAlertStatus(selectedProject.id, alertId, { status });
      const updatedAlerts = await apiClient.getRiskAlerts(selectedProject.id);
      setAlerts(updatedAlerts || []);
    } catch (err) {
      setError(err.message);
    }
  };

  if (!selectedProject) {
    return (
      <div style={{ padding: '32px', color: 'var(--text-secondary)' }}>
        Select a project to inspect Phase 6 AI Risk Intelligence.
      </div>
    );
  }

  const badge = RISK_COLORS[selectedAssessment?.riskCategory || 'LOW'] || RISK_COLORS.LOW;

  return (
    <div style={{ flex: 1, overflowY: 'auto', padding: '24px 32px', backgroundColor: 'var(--bg-canvas)' }}>
      <div style={{ display: 'flex', justifyContent: 'space-between', alignItems: 'center', marginBottom: '20px' }}>
        <div>
          <span className="editorial-kicker" style={{ color: 'var(--color-forest-bright)' }}>
            Phase 6 · AI Risk Intelligence
          </span>
          <h1 style={{ fontFamily: 'var(--font-display)', fontSize: '24px', margin: '4px 0', color: 'var(--text-primary)' }}>
            {selectedProject.name} — Obligation Fulfilment &amp; Risk Engine
          </h1>
          <p style={{ fontSize: '13px', color: 'var(--text-secondary)', margin: 0 }}>
            Deterministic fulfilment &amp; multi-dimensional risk scoring backed by Phase 1–5 evidence, with advisory Qwen3-VL-2B explanations.
          </p>
        </div>
        <div style={{ display: 'flex', gap: '8px' }}>
          <button
            onClick={handleCalculateRisk}
            disabled={loading}
            style={{ display: 'flex', alignItems: 'center', gap: '6px', padding: '8px 14px', borderRadius: '4px', border: 'none', backgroundColor: 'var(--color-forest)', color: '#fff', fontSize: '12px', fontWeight: 600, cursor: 'pointer' }}
          >
            <Play size={14} /> Run Risk Assessment
          </button>
          <button
            onClick={loadData}
            disabled={loading}
            style={{ display: 'flex', alignItems: 'center', gap: '6px', padding: '8px 14px', borderRadius: '4px', border: '1px solid var(--border-light)', backgroundColor: '#fff', fontSize: '12px', fontWeight: 600, cursor: 'pointer' }}
          >
            <RefreshCw size={14} /> Refresh
          </button>
        </div>
      </div>

      {error && (
        <div style={{ padding: '12px 16px', marginBottom: '16px', borderRadius: '4px', backgroundColor: '#fef2f2', border: '1px solid #fecaca', color: '#991b1b', fontSize: '13px' }}>{error}</div>
      )}
      {notice && (
        <div style={{ padding: '12px 16px', marginBottom: '16px', borderRadius: '4px', backgroundColor: '#f0fdf4', border: '1px solid #bbf7d0', color: '#166534', fontSize: '13px' }}>{notice}</div>
      )}

      {/* A. Project Risk Overview */}
      <div style={{ display: 'grid', gridTemplateColumns: 'repeat(6, 1fr)', gap: '12px', marginBottom: '20px' }}>
        <div style={{ backgroundColor: badge.bg, border: '1px solid var(--border-light)', borderRadius: '8px', padding: '14px' }}>
          <div style={{ fontSize: '11px', fontWeight: 700, color: badge.text }}>OVERALL RISK SCORE</div>
          <div style={{ fontSize: '24px', fontWeight: 800, color: badge.text, marginTop: '4px' }}>
            {selectedAssessment ? `${selectedAssessment.overallRiskScore} (${selectedAssessment.riskCategory})` : '—'}
          </div>
        </div>
        {[
          { label: 'Obligations Assessed', value: selectedAssessment?.obligationsAssessed ?? 0 },
          { label: 'Critical / High', value: (selectedAssessment?.criticalObligations ?? 0) + (selectedAssessment?.highRiskObligations ?? 0) },
          { label: 'Overdue', value: selectedAssessment?.overdueObligations ?? 0 },
          { label: 'Insufficient Evidence', value: selectedAssessment?.insufficientEvidenceObligations ?? 0 },
          { label: 'Open Alerts', value: alerts.filter((a) => a.status === 'OPEN').length },
        ].map((c) => (
          <div key={c.label} style={{ backgroundColor: '#fff', border: '1px solid var(--border-light)', borderRadius: '8px', padding: '14px' }}>
            <div style={{ fontSize: '11px', fontWeight: 700, color: 'var(--text-secondary)', textTransform: 'uppercase' }}>{c.label}</div>
            <div style={{ fontSize: '22px', fontWeight: 700, marginTop: '4px', color: 'var(--text-primary)' }}>{c.value}</div>
          </div>
        ))}
      </div>

      {!selectedAssessment ? (
        <div style={{ backgroundColor: '#fff', border: '1px solid var(--border-light)', borderRadius: '8px', padding: '32px', textAlign: 'center', color: 'var(--text-secondary)' }}>
          <ShieldAlert size={28} style={{ opacity: 0.6, marginBottom: '8px' }} />
          <div>No risk assessment calculated yet. Click <strong>Run Risk Assessment</strong> to evaluate obligations, Phase 5 changes, and evidence gaps.</div>
        </div>
      ) : (
        <div style={{ display: 'flex', flexDirection: 'column', gap: '18px' }}>
          {/* B. Obligation Risk Table */}
          <div style={{ backgroundColor: '#fff', border: '1px solid var(--border-light)', borderRadius: '8px', padding: '16px', overflowX: 'auto' }}>
            <div style={{ display: 'flex', justifyContent: 'space-between', alignItems: 'center', marginBottom: '12px' }}>
              <h3 style={{ margin: 0, fontSize: '15px' }}>Obligation Risk Matrix ({obligations.length})</h3>
              <span style={{ fontSize: '11px', color: 'var(--text-secondary)' }}>
                Completeness: {selectedAssessment.assessmentCompletenessPct}% · Review: {selectedAssessment.reviewStatus}
              </span>
            </div>
            {obligations.length === 0 ? (
              <div style={{ fontSize: '12px', color: 'var(--text-secondary)' }}>No approved environmental obligations mapped to this project yet.</div>
            ) : (
              <table style={{ width: '100%', borderCollapse: 'collapse', fontSize: '12px' }}>
                <thead>
                  <tr style={{ textAlign: 'left', borderBottom: '1px solid var(--border-light)', color: 'var(--text-secondary)' }}>
                    <th style={{ padding: '8px' }}>Obligation</th>
                    <th style={{ padding: '8px' }}>Type</th>
                    <th style={{ padding: '8px' }}>Target / Verified</th>
                    <th style={{ padding: '8px' }}>Fulfilment</th>
                    <th style={{ padding: '8px' }}>Deadline</th>
                    <th style={{ padding: '8px' }}>Risk Score</th>
                    <th style={{ padding: '8px' }}>Evidence</th>
                  </tr>
                </thead>
                <tbody>
                  {obligations.map((ob) => {
                    const obColor = RISK_COLORS[ob.riskCategory] || RISK_COLORS.LOW;
                    return (
                      <tr
                        key={ob.id}
                        onClick={() => setSelectedObligation(ob)}
                        style={{
                          borderBottom: '1px solid var(--border-light)', cursor: 'pointer',
                          backgroundColor: selectedObligation?.id === ob.id ? 'var(--color-sage-bg)' : 'transparent'
                        }}
                      >
                        <td style={{ padding: '8px', maxWidth: '280px' }}>{ob.obligationDescription}</td>
                        <td style={{ padding: '8px', fontWeight: 600 }}>{ob.normalizedType}</td>
                        <td style={{ padding: '8px' }}>
                          {ob.targetQuantity != null ? `${ob.verifiedQuantity ?? 0} / ${ob.targetQuantity} ${ob.targetUnit || ''}` : 'N/A'}
                        </td>
                        <td style={{ padding: '8px' }}>
                          {ob.fulfilmentStatus} {ob.fulfilmentPct != null ? `(${ob.fulfilmentPct}%)` : ''}
                        </td>
                        <td style={{ padding: '8px' }}>
                          {ob.overdueDays > 0 ? `Overdue ${ob.overdueDays}d` : (ob.remainingDays != null ? `${ob.remainingDays}d left` : 'No deadline')}
                        </td>
                        <td style={{ padding: '8px' }}>
                          <span style={{ padding: '2px 8px', borderRadius: '999px', backgroundColor: obColor.bg, color: obColor.text, fontWeight: 700 }}>
                            {ob.riskScore} ({ob.riskCategory})
                          </span>
                        </td>
                        <td style={{ padding: '8px' }}>{ob.evidenceSufficiency}</td>
                      </tr>
                    );
                  })}
                </tbody>
              </table>
            )}
          </div>

          {/* C. Selected Obligation Breakdown + E. AI Explanation */}
          <div style={{ display: 'grid', gridTemplateColumns: '1fr 1fr', gap: '16px' }}>
            <div style={{ backgroundColor: '#fff', border: '1px solid var(--border-light)', borderRadius: '8px', padding: '16px' }}>
              <h4 style={{ margin: '0 0 10px 0', fontSize: '14px' }}>Obligation Dimension Breakdown &amp; Traceability</h4>
              {!selectedObligation ? (
                <div style={{ fontSize: '12px', color: 'var(--text-secondary)' }}>Click an obligation row above to inspect its dimension scores and linked evidence.</div>
              ) : (
                <div style={{ fontSize: '12px', display: 'flex', flexDirection: 'column', gap: '8px' }}>
                  <div><strong>Explanation:</strong> {selectedObligation.explanation}</div>
                  <div>
                    <strong>Dimension Scores:</strong>
                    <div style={{ display: 'grid', gridTemplateColumns: '1fr 1fr', gap: '6px', marginTop: '6px' }}>
                      {Object.entries(selectedObligation.dimensionScores || {}).map(([k, v]) => (
                        <div key={k} style={{ padding: '6px 8px', backgroundColor: 'var(--bg-canvas-subtle)', borderRadius: '4px' }}>
                          {k}: <strong>{v}</strong>
                        </div>
                      ))}
                    </div>
                  </div>
                  {selectedObligation.unavailableDimensions?.length > 0 && (
                    <div style={{ color: '#b45309' }}>
                      <strong>Unavailable Dimensions (not hidden):</strong> {selectedObligation.unavailableDimensions.join(', ')}
                    </div>
                  )}
                  <div>
                    <strong>Linked Evidence ({evidenceLinks.filter((e) => e.obligationId === selectedObligation.obligationId).length}):</strong>
                    {evidenceLinks.filter((e) => e.obligationId === selectedObligation.obligationId).map((e) => (
                      <div key={e.id} style={{ fontSize: '11px', color: 'var(--text-secondary)', marginTop: '3px' }}>
                        {e.evidenceType} ({e.sourceSystem}) · {e.spatialRelevance} · {e.verificationStatus}
                      </div>
                    ))}
                  </div>
                </div>
              )}
            </div>

            <div style={{ backgroundColor: '#fff', border: '1px solid var(--border-light)', borderRadius: '8px', padding: '16px' }}>
              <div style={{ display: 'flex', justifyContent: 'space-between', alignItems: 'center', marginBottom: '10px' }}>
                <h4 style={{ margin: 0, fontSize: '14px' }}>Qwen3-VL-2B Advisory Risk Explanation</h4>
                {aiInterpretation && (
                  <span style={{ fontSize: '10px', fontWeight: 700, padding: '2px 8px', borderRadius: '999px', backgroundColor: '#eff6ff', color: '#1e40af' }}>
                    {aiInterpretation.aiStatus}
                  </span>
                )}
              </div>
              <div style={{ fontSize: '12px', display: 'flex', flexDirection: 'column', gap: '8px' }}>
                <div>{aiInterpretation?.riskSummary || 'No AI summary available.'}</div>
                {aiInterpretation?.evidenceGapsJson?.length > 0 && (
                  <div>
                    <strong>Evidence Gaps:</strong>
                    <ul style={{ margin: '4px 0 0 18px', padding: 0 }}>
                      {aiInterpretation.evidenceGapsJson.map((g, i) => <li key={i}>{g}</li>)}
                    </ul>
                  </div>
                )}
                {factors.length > 0 && (
                  <div>
                    <strong>Top Risk Factors ({factors.length}):</strong>
                    {factors.slice(0, 5).map((f) => (
                      <div key={f.id} style={{ fontSize: '11px', marginTop: '4px', color: 'var(--text-secondary)' }}>
                        [{f.severity}] <strong>{f.factorCode}</strong> (+{f.contributionScore}): {f.description}
                      </div>
                    ))}
                  </div>
                )}
                {recommendations.length > 0 && (
                  <div>
                    <strong>Recommended Actions:</strong>
                    {recommendations.map((r) => (
                      <div key={r.id} style={{ fontSize: '11px', marginTop: '4px' }}>
                        [{r.priority}] {r.actionType}: {r.reason}
                      </div>
                    ))}
                  </div>
                )}
              </div>
            </div>
          </div>

          {/* D. Risk Alerts */}
          <div style={{ backgroundColor: '#fff', border: '1px solid var(--border-light)', borderRadius: '8px', padding: '16px' }}>
            <h4 style={{ margin: '0 0 10px 0', fontSize: '14px' }}>Risk Alerts ({alerts.length})</h4>
            {alerts.length === 0 ? (
              <div style={{ fontSize: '12px', color: 'var(--text-secondary)' }}>No risk alerts generated for this project.</div>
            ) : (
              <div style={{ display: 'flex', flexDirection: 'column', gap: '8px' }}>
                {alerts.map((al) => (
                  <div key={al.id} style={{ display: 'flex', justifyContent: 'space-between', alignItems: 'center', padding: '10px', border: '1px solid var(--border-light)', borderRadius: '6px', fontSize: '12px' }}>
                    <div>
                      <div style={{ fontWeight: 700, display: 'flex', alignItems: 'center', gap: '6px' }}>
                        <AlertCircle size={14} /> {al.alertCategory} · {al.severity} · [{al.status}]
                      </div>
                      <div style={{ color: 'var(--text-secondary)', marginTop: '2px' }}>{al.description}</div>
                      {al.recommendedAction && <div style={{ fontSize: '11px', color: '#1e40af', marginTop: '2px' }}>Recommended: {al.recommendedAction}</div>}
                    </div>
                    <div style={{ display: 'flex', gap: '6px' }}>
                      <button onClick={() => handleAlertStatus(al.id, 'ACKNOWLEDGED')} style={{ padding: '4px 8px', fontSize: '11px', cursor: 'pointer' }}>Acknowledge</button>
                      <button onClick={() => handleAlertStatus(al.id, 'RESOLVED')} style={{ padding: '4px 8px', fontSize: '11px', cursor: 'pointer' }}>Resolve</button>
                    </div>
                  </div>
                ))}
              </div>
            )}
          </div>

          {/* F. Human Review */}
          <div style={{ backgroundColor: '#fff', border: '1px solid var(--border-light)', borderRadius: '8px', padding: '16px' }}>
            <h4 style={{ margin: '0 0 10px 0', fontSize: '14px' }}>Authority Review &amp; Approval</h4>
            <div style={{ display: 'flex', gap: '8px', alignItems: 'center', marginBottom: '8px' }}>
              <input
                value={reviewComment}
                onChange={(e) => setReviewComment(e.target.value)}
                placeholder="Authority review comments..."
                style={{ flex: 1, padding: '8px', border: '1px solid var(--border-light)', borderRadius: '4px', fontSize: '12px' }}
              />
              <button onClick={() => handleReviewAction(apiClient.submitRiskAssessment, 'submitted')} style={{ padding: '8px 12px', borderRadius: '4px', border: '1px solid var(--border-light)', backgroundColor: '#fff', fontSize: '12px', fontWeight: 600, cursor: 'pointer' }}>
                Submit
              </button>
              <button onClick={() => handleReviewAction(apiClient.approveRiskAssessment, 'approved')} style={{ display: 'flex', alignItems: 'center', gap: '4px', padding: '8px 12px', borderRadius: '4px', border: 'none', backgroundColor: '#15803d', color: '#fff', fontSize: '12px', fontWeight: 600, cursor: 'pointer' }}>
                <CheckCircle2 size={14} /> Approve
              </button>
              <button onClick={() => handleReviewAction(apiClient.rejectRiskAssessment, 'rejected')} style={{ display: 'flex', alignItems: 'center', gap: '4px', padding: '8px 12px', borderRadius: '4px', border: 'none', backgroundColor: '#b91c1c', color: '#fff', fontSize: '12px', fontWeight: 600, cursor: 'pointer' }}>
                <XCircle size={14} /> Reject
              </button>
            </div>
            {reviewHistory.length > 0 && (
              <div style={{ fontSize: '11px', color: 'var(--text-secondary)' }}>
                {reviewHistory.map((h) => (
                  <div key={h.id}>{h.action}: {h.previousStatus} → {h.newStatus} {h.comments ? `(${h.comments})` : ''}</div>
                ))}
              </div>
            )}
          </div>
        </div>
      )}
    </div>
  );
}
