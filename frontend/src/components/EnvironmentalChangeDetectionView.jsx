import React, { useState, useEffect, useCallback } from 'react';
import { apiClient } from '../api/client';
import { Activity, AlertTriangle, CheckCircle2, Clock, Layers, Play, RefreshCw, ShieldAlert, XCircle } from 'lucide-react';

export default function EnvironmentalChangeDetectionView({ selectedProject }) {
  const [overview, setOverview] = useState(null);
  const [baselines, setBaselines] = useState([]);
  const [assessments, setAssessments] = useState([]);
  const [selectedAssessment, setSelectedAssessment] = useState(null);

  const [metrics, setMetrics] = useState(null);
  const [zones, setZones] = useState([]);
  const [comparisons, setComparisons] = useState([]);
  const [rasterAssets, setRasterAssets] = useState([]);
  const [aiInterpretation, setAiInterpretation] = useState(null);
  const [reviewHistory, setReviewHistory] = useState([]);

  const [loading, setLoading] = useState(false);
  const [error, setError] = useState('');
  const [actionNotice, setActionNotice] = useState('');

  // Create form state
  const [title, setTitle] = useState('Post-Clearance Vegetation Change Assessment');
  const [baselineId, setBaselineId] = useState('');
  const [comparisonMode, setComparisonMode] = useState('BASELINE_VS_CURRENT');
  const [periodStart, setPeriodStart] = useState('2025-01-01');
  const [periodEnd, setPeriodEnd] = useState('2025-03-31');
  const [declineThreshold, setDeclineThreshold] = useState(-0.15);
  const [gainThreshold, setGainThreshold] = useState(0.15);
  const [currentNdviInput, setCurrentNdviInput] = useState('');
  const [reviewComment, setReviewComment] = useState('');

  const loadProjectData = useCallback(async () => {
    if (!selectedProject?.id) return;
    setLoading(true);
    setError('');
    try {
      const [ov, bList, aList] = await Promise.all([
        apiClient.getChangeOverview(),
        apiClient.getSpatialBaselines(selectedProject.id),
        apiClient.listChangeAssessments(selectedProject.id),
      ]);
      setOverview(ov);
      const approvedBaselines = (bList || []).filter((b) => b.status === 'APPROVED');
      setBaselines(approvedBaselines);
      if (approvedBaselines.length > 0 && !baselineId) {
        setBaselineId(approvedBaselines[0].id);
      }
      setAssessments(aList || []);
      if (aList && aList.length > 0) {
        setSelectedAssessment(aList[0]);
      } else {
        setSelectedAssessment(null);
      }
    } catch (err) {
      setError(err.message || 'Failed to load change detection data');
    } finally {
      setLoading(false);
    }
  }, [selectedProject?.id, baselineId]);

  const loadAssessmentDetails = useCallback(async (assessment) => {
    if (!selectedProject?.id || !assessment?.id) {
      setMetrics(null);
      setZones([]);
      setComparisons([]);
      setRasterAssets([]);
      setAiInterpretation(null);
      setReviewHistory([]);
      return;
    }
    try {
      const [m, z, c, r, ai, h] = await Promise.all([
        apiClient.getChangeMetrics(selectedProject.id, assessment.id),
        apiClient.getChangeZones(selectedProject.id, assessment.id),
        apiClient.getChangeComparisons(selectedProject.id, assessment.id),
        apiClient.getChangeRasterAssets(selectedProject.id, assessment.id),
        apiClient.getChangeAiInterpretation(selectedProject.id, assessment.id),
        apiClient.getChangeReviewHistory(selectedProject.id, assessment.id),
      ]);
      setMetrics(m);
      setZones(z || []);
      setComparisons(c || []);
      setRasterAssets(r || []);
      setAiInterpretation(ai);
      setReviewHistory(h || []);
    } catch (err) {
      setError(err.message || 'Failed to load assessment details');
    }
  }, [selectedProject?.id]);

  useEffect(() => {
    loadProjectData();
  }, [loadProjectData]);

  useEffect(() => {
    loadAssessmentDetails(selectedAssessment);
  }, [selectedAssessment, loadAssessmentDetails]);

  const handleCreateAndProcess = async (e) => {
    e.preventDefault();
    if (!selectedProject?.id) return;
    if (!baselineId) {
      setError('An APPROVED Spatial Baseline is required before creating a change assessment.');
      return;
    }
    setError('');
    setActionNotice('');
    setLoading(true);
    try {
      const created = await apiClient.createChangeAssessment(selectedProject.id, {
        title,
        baselineId,
        comparisonMode,
        periodStart,
        periodEnd,
        declineThreshold: Number(declineThreshold),
        gainThreshold: Number(gainThreshold),
      });
      const processPayload = currentNdviInput !== ''
        ? { currentNdviOverride: Number(currentNdviInput) }
        : {};
      const processed = await apiClient.processChangeAssessment(selectedProject.id, created.id, processPayload);
      setActionNotice(`Assessment processed (${processed.status} · Evidence Quality: ${processed.evidenceQuality})`);
      await loadProjectData();
      setSelectedAssessment(processed);
    } catch (err) {
      setError(err.message);
    } finally {
      setLoading(false);
    }
  };

  const handleReviewAction = async (actionFn, label) => {
    if (!selectedProject?.id || !selectedAssessment?.id) return;
    setError('');
    setActionNotice('');
    try {
      const updated = await actionFn(selectedProject.id, selectedAssessment.id, reviewComment);
      setSelectedAssessment(updated);
      setActionNotice(`Assessment ${label} successfully.`);
      setReviewComment('');
      await loadProjectData();
      await loadAssessmentDetails(updated);
    } catch (err) {
      setError(err.message);
    }
  };

  if (!selectedProject) {
    return (
      <div style={{ padding: '32px', color: 'var(--text-secondary)' }}>
        Select a project from the top navigation to run Phase 5 Environmental Change Detection.
      </div>
    );
  }

  return (
    <div style={{ flex: 1, overflowY: 'auto', padding: '24px 32px', backgroundColor: 'var(--bg-canvas)' }}>
      {/* Header */}
      <div style={{ display: 'flex', justifyContent: 'space-between', alignItems: 'center', marginBottom: '20px' }}>
        <div>
          <span className="editorial-kicker" style={{ color: 'var(--color-forest-bright)' }}>
            Phase 5 · Environmental Change Detection
          </span>
          <h1 style={{ fontFamily: 'var(--font-display)', fontSize: '24px', margin: '4px 0', color: 'var(--text-primary)' }}>
            {selectedProject.name} — Change Detection &amp; Temporal Analysis
          </h1>
          <p style={{ fontSize: '13px', color: 'var(--text-secondary)', margin: 0 }}>
            Scientific comparison of approved Phase 3 baseline against current observations. NDVI decline is treated as potential vegetation greenness change requiring field verification.
          </p>
        </div>
        <button
          onClick={loadProjectData}
          disabled={loading}
          style={{
            display: 'flex', alignItems: 'center', gap: '6px',
            padding: '8px 14px', borderRadius: 'var(--radius-sm)',
            border: '1px solid var(--border-light)', backgroundColor: '#fff', cursor: 'pointer', fontSize: '12px', fontWeight: 600
          }}
        >
          <RefreshCw size={14} /> Refresh
        </button>
      </div>

      {error && (
        <div style={{ padding: '12px 16px', marginBottom: '16px', borderRadius: 'var(--radius-sm)', backgroundColor: '#fef2f2', border: '1px solid #fecaca', color: '#991b1b', fontSize: '13px' }}>
          {error}
        </div>
      )}
      {actionNotice && (
        <div style={{ padding: '12px 16px', marginBottom: '16px', borderRadius: 'var(--radius-sm)', backgroundColor: '#f0fdf4', border: '1px solid #bbf7d0', color: '#166534', fontSize: '13px' }}>
          {actionNotice}
        </div>
      )}

      {/* Overview KPI Strip */}
      <div style={{ display: 'grid', gridTemplateColumns: 'repeat(5, 1fr)', gap: '12px', marginBottom: '20px' }}>
        {[
          { label: 'Monitored Projects', value: overview?.totalMonitoredProjects ?? 0, icon: Layers },
          { label: 'Completed Assessments', value: overview?.completedAssessments ?? 0, icon: CheckCircle2 },
          { label: 'Decline Detected', value: overview?.vegetationDeclineDetectedCount ?? 0, icon: AlertTriangle },
          { label: 'Est. Decline Area (ha)', value: overview?.totalEstimatedDeclineAreaHa ?? 0, icon: ShieldAlert },
          { label: 'Pending Reviews', value: overview?.pendingReviews ?? 0, icon: Clock },
        ].map((card) => (
          <div key={card.label} style={{ backgroundColor: '#fff', border: '1px solid var(--border-light)', borderRadius: 'var(--radius-md)', padding: '14px 16px' }}>
            <div style={{ display: 'flex', justifyContent: 'space-between', alignItems: 'center', color: 'var(--text-secondary)', fontSize: '11px', fontWeight: 600, textTransform: 'uppercase' }}>
              <span>{card.label}</span>
              <card.icon size={14} />
            </div>
            <div style={{ fontSize: '22px', fontWeight: 700, marginTop: '6px', color: 'var(--text-primary)' }}>{card.value}</div>
          </div>
        ))}
      </div>

      {/* Main 2-column layout */}
      <div style={{ display: 'grid', gridTemplateColumns: '360px 1fr', gap: '20px', alignItems: 'start' }}>
        {/* Left: Create & Assessment List */}
        <div style={{ display: 'flex', flexDirection: 'column', gap: '16px' }}>
          <form onSubmit={handleCreateAndProcess} style={{ backgroundColor: '#fff', border: '1px solid var(--border-light)', borderRadius: 'var(--radius-md)', padding: '16px' }}>
            <h3 style={{ fontSize: '14px', fontWeight: 700, marginTop: 0, marginBottom: '12px' }}>New Change Assessment</h3>
            {baselines.length === 0 ? (
              <div style={{ fontSize: '12px', color: '#b45309', backgroundColor: '#fffbeb', padding: '10px', borderRadius: '6px', border: '1px solid #fde68a' }}>
                No APPROVED Spatial Baseline found for this project. Approve a Phase 3 baseline first.
              </div>
            ) : (
              <div style={{ display: 'flex', flexDirection: 'column', gap: '10px', fontSize: '12px' }}>
                <label>
                  <span style={{ fontWeight: 600 }}>Assessment Title</span>
                  <input value={title} onChange={(e) => setTitle(e.target.value)} required style={{ width: '100%', padding: '7px', marginTop: '4px', border: '1px solid var(--border-light)', borderRadius: '4px' }} />
                </label>
                <label>
                  <span style={{ fontWeight: 600 }}>Approved Baseline</span>
                  <select value={baselineId} onChange={(e) => setBaselineId(e.target.value)} style={{ width: '100%', padding: '7px', marginTop: '4px', border: '1px solid var(--border-light)', borderRadius: '4px' }}>
                    {baselines.map((b) => (
                      <option key={b.id} value={b.id}>{b.baselinePeriodStart} to {b.baselinePeriodEnd} ({b.status})</option>
                    ))}
                  </select>
                </label>
                <label>
                  <span style={{ fontWeight: 600 }}>Comparison Mode</span>
                  <select value={comparisonMode} onChange={(e) => setComparisonMode(e.target.value)} style={{ width: '100%', padding: '7px', marginTop: '4px', border: '1px solid var(--border-light)', borderRadius: '4px' }}>
                    <option value="BASELINE_VS_CURRENT">Baseline vs Current</option>
                    <option value="PREVIOUS_VS_CURRENT">Previous vs Current</option>
                    <option value="QUARTERLY_TREND">Quarterly Trend</option>
                  </select>
                </label>
                <div style={{ display: 'grid', gridTemplateColumns: '1fr 1fr', gap: '8px' }}>
                  <label>
                    <span style={{ fontWeight: 600 }}>Period Start</span>
                    <input type="date" value={periodStart} onChange={(e) => setPeriodStart(e.target.value)} required style={{ width: '100%', padding: '6px', marginTop: '4px', border: '1px solid var(--border-light)', borderRadius: '4px' }} />
                  </label>
                  <label>
                    <span style={{ fontWeight: 600 }}>Period End</span>
                    <input type="date" value={periodEnd} onChange={(e) => setPeriodEnd(e.target.value)} required style={{ width: '100%', padding: '6px', marginTop: '4px', border: '1px solid var(--border-light)', borderRadius: '4px' }} />
                  </label>
                </div>
                <div style={{ display: 'grid', gridTemplateColumns: '1fr 1fr', gap: '8px' }}>
                  <label>
                    <span style={{ fontWeight: 600 }}>Decline Threshold</span>
                    <input type="number" step="0.01" value={declineThreshold} onChange={(e) => setDeclineThreshold(e.target.value)} style={{ width: '100%', padding: '6px', marginTop: '4px', border: '1px solid var(--border-light)', borderRadius: '4px' }} />
                  </label>
                  <label>
                    <span style={{ fontWeight: 600 }}>Gain Threshold</span>
                    <input type="number" step="0.01" value={gainThreshold} onChange={(e) => setGainThreshold(e.target.value)} style={{ width: '100%', padding: '6px', marginTop: '4px', border: '1px solid var(--border-light)', borderRadius: '4px' }} />
                  </label>
                </div>
                <label>
                  <span style={{ fontWeight: 600 }}>Observed Current NDVI (optional if raster linked)</span>
                  <input type="number" step="0.01" min="-1" max="1" placeholder="e.g. 0.42" value={currentNdviInput} onChange={(e) => setCurrentNdviInput(e.target.value)} style={{ width: '100%', padding: '6px', marginTop: '4px', border: '1px solid var(--border-light)', borderRadius: '4px' }} />
                </label>
                <button
                  type="submit"
                  disabled={loading}
                  style={{ display: 'flex', alignItems: 'center', justifyContent: 'center', gap: '6px', padding: '9px', backgroundColor: 'var(--color-forest)', color: '#fff', border: 'none', borderRadius: '4px', fontWeight: 600, cursor: 'pointer', marginTop: '4px' }}
                >
                  <Play size={14} /> Run Change Detection
                </button>
              </div>
            )}
          </form>

          {/* Assessments List */}
          <div style={{ backgroundColor: '#fff', border: '1px solid var(--border-light)', borderRadius: 'var(--radius-md)', padding: '16px' }}>
            <h3 style={{ fontSize: '14px', fontWeight: 700, marginTop: 0, marginBottom: '10px' }}>Assessments ({assessments.length})</h3>
            {assessments.length === 0 ? (
              <div style={{ fontSize: '12px', color: 'var(--text-secondary)' }}>No environmental change assessments yet.</div>
            ) : (
              <div style={{ display: 'flex', flexDirection: 'column', gap: '8px' }}>
                {assessments.map((a) => (
                  <button
                    key={a.id}
                    onClick={() => setSelectedAssessment(a)}
                    style={{
                      textAlign: 'left', padding: '10px', borderRadius: '6px', cursor: 'pointer',
                      border: selectedAssessment?.id === a.id ? '1.5px solid var(--color-forest)' : '1px solid var(--border-light)',
                      backgroundColor: selectedAssessment?.id === a.id ? 'var(--color-sage-bg)' : '#fff'
                    }}
                  >
                    <div style={{ fontWeight: 700, fontSize: '12px', color: 'var(--text-primary)' }}>{a.title}</div>
                    <div style={{ fontSize: '11px', color: 'var(--text-secondary)', marginTop: '3px' }}>
                      {a.periodStart} → {a.periodEnd}
                    </div>
                    <div style={{ display: 'flex', gap: '6px', marginTop: '6px', fontSize: '10px', fontWeight: 700 }}>
                      <span style={{ padding: '2px 6px', borderRadius: '4px', backgroundColor: '#f3f4f6' }}>{a.status}</span>
                      <span style={{ padding: '2px 6px', borderRadius: '4px', backgroundColor: '#ecfdf5', color: '#065f46' }}>{a.evidenceQuality}</span>
                      <span style={{ padding: '2px 6px', borderRadius: '4px', backgroundColor: '#eff6ff', color: '#1e40af' }}>{a.reviewStatus}</span>
                    </div>
                  </button>
                ))}
              </div>
            )}
          </div>
        </div>

        {/* Right: Selected Assessment Details */}
        <div style={{ display: 'flex', flexDirection: 'column', gap: '16px' }}>
          {!selectedAssessment ? (
            <div style={{ backgroundColor: '#fff', border: '1px solid var(--border-light)', borderRadius: 'var(--radius-md)', padding: '32px', textAlign: 'center', color: 'var(--text-secondary)' }}>
              <Activity size={28} style={{ marginBottom: '8px', opacity: 0.6 }} />
              <div style={{ fontWeight: 600 }}>Select or create an environmental change assessment to inspect metrics, change zones, and AI interpretation.</div>
            </div>
          ) : (
            <>
              {/* Metrics Grid */}
              <div style={{ backgroundColor: '#fff', border: '1px solid var(--border-light)', borderRadius: 'var(--radius-md)', padding: '18px' }}>
                <div style={{ display: 'flex', justifyContent: 'space-between', alignItems: 'center', marginBottom: '12px' }}>
                  <h3 style={{ fontSize: '15px', fontWeight: 700, margin: 0 }}>Deterministic Environmental Metrics</h3>
                  <span style={{ fontSize: '11px', fontWeight: 700, padding: '3px 8px', borderRadius: '999px', backgroundColor: '#f3f4f6' }}>
                    Evidence Quality: {selectedAssessment.evidenceQuality}
                  </span>
                </div>
                {!metrics || selectedAssessment.status === 'INSUFFICIENT_DATA' ? (
                  <div style={{ padding: '14px', backgroundColor: '#fffbeb', border: '1px solid #fde68a', borderRadius: '6px', fontSize: '12px', color: '#92400e' }}>
                    Insufficient valid satellite observation data to compute reliable change metrics. Provide valid cloud-free observations or GeoTIFF assets.
                  </div>
                ) : (
                  <div style={{ display: 'grid', gridTemplateColumns: 'repeat(4, 1fr)', gap: '12px', fontSize: '12px' }}>
                    <div style={{ padding: '10px', backgroundColor: 'var(--bg-canvas-subtle)', borderRadius: '6px' }}>
                      <div style={{ color: 'var(--text-secondary)' }}>Baseline NDVI Mean</div>
                      <div style={{ fontSize: '18px', fontWeight: 700 }}>{metrics.baselineNdviMean ?? '—'}</div>
                    </div>
                    <div style={{ padding: '10px', backgroundColor: 'var(--bg-canvas-subtle)', borderRadius: '6px' }}>
                      <div style={{ color: 'var(--text-secondary)' }}>Current NDVI Mean</div>
                      <div style={{ fontSize: '18px', fontWeight: 700 }}>{metrics.currentNdviMean ?? '—'}</div>
                    </div>
                    <div style={{ padding: '10px', backgroundColor: 'var(--bg-canvas-subtle)', borderRadius: '6px' }}>
                      <div style={{ color: 'var(--text-secondary)' }}>NDVI Delta Mean</div>
                      <div style={{ fontSize: '18px', fontWeight: 700, color: (metrics.ndviDeltaMean ?? 0) < 0 ? '#b91c1c' : '#15803d' }}>
                        {metrics.ndviDeltaMean ?? '—'}
                      </div>
                    </div>
                    <div style={{ padding: '10px', backgroundColor: 'var(--bg-canvas-subtle)', borderRadius: '6px' }}>
                      <div style={{ color: 'var(--text-secondary)' }}>Valid Pixel Coverage</div>
                      <div style={{ fontSize: '18px', fontWeight: 700 }}>{metrics.validCoveragePct}%</div>
                    </div>
                    <div style={{ padding: '10px', backgroundColor: '#fef2f2', borderRadius: '6px' }}>
                      <div style={{ color: '#991b1b' }}>Observed Decline</div>
                      <div style={{ fontSize: '16px', fontWeight: 700, color: '#991b1b' }}>{metrics.declinePct}% ({metrics.estimatedDeclineAreaHa} ha)</div>
                    </div>
                    <div style={{ padding: '10px', backgroundColor: '#f0fdf4', borderRadius: '6px' }}>
                      <div style={{ color: '#166534' }}>Vegetation Improvement</div>
                      <div style={{ fontSize: '16px', fontWeight: 700, color: '#166534' }}>{metrics.gainPct}% ({metrics.estimatedGainAreaHa} ha)</div>
                    </div>
                    <div style={{ padding: '10px', backgroundColor: 'var(--bg-canvas-subtle)', borderRadius: '6px' }}>
                      <div style={{ color: 'var(--text-secondary)' }}>Stable Vegetation</div>
                      <div style={{ fontSize: '16px', fontWeight: 700 }}>{metrics.stablePct}% ({metrics.estimatedStableAreaHa} ha)</div>
                    </div>
                    <div style={{ padding: '10px', backgroundColor: 'var(--bg-canvas-subtle)', borderRadius: '6px' }}>
                      <div style={{ color: 'var(--text-secondary)' }}>Formula</div>
                      <div style={{ fontSize: '11px', fontWeight: 600 }}>{metrics.formula}</div>
                    </div>
                  </div>
                )}
              </div>

              {/* Change Zones & Temporal Comparisons */}
              <div style={{ display: 'grid', gridTemplateColumns: '1fr 1fr', gap: '16px' }}>
                <div style={{ backgroundColor: '#fff', border: '1px solid var(--border-light)', borderRadius: 'var(--radius-md)', padding: '16px' }}>
                  <h4 style={{ margin: '0 0 10px 0', fontSize: '14px' }}>Spatial Change Zones ({zones.length})</h4>
                  {zones.length === 0 ? (
                    <div style={{ fontSize: '12px', color: 'var(--text-secondary)' }}>No spatial change zones generated.</div>
                  ) : (
                    <div style={{ display: 'flex', flexDirection: 'column', gap: '6px', maxHeight: '220px', overflowY: 'auto' }}>
                      {zones.map((z) => (
                        <div key={z.id} style={{ padding: '8px', border: '1px solid var(--border-light)', borderRadius: '6px', fontSize: '12px' }}>
                          <div style={{ fontWeight: 700 }}>{z.scientificClassification} · {z.severity}</div>
                          <div style={{ color: 'var(--text-secondary)' }}>Mean ΔNDVI: {z.meanNdviDelta} · Est. Area: {z.estimatedAreaHa} ha</div>
                        </div>
                      ))}
                    </div>
                  )}
                </div>

                <div style={{ backgroundColor: '#fff', border: '1px solid var(--border-light)', borderRadius: 'var(--radius-md)', padding: '16px' }}>
                  <h4 style={{ margin: '0 0 10px 0', fontSize: '14px' }}>Raster Assets &amp; Temporal Windows</h4>
                  <div style={{ fontSize: '12px', color: 'var(--text-secondary)' }}>
                    {rasterAssets.length > 0 && (
                      <div style={{ marginBottom: '8px' }}>
                        <strong>Stored Raster Assets:</strong>
                        {rasterAssets.map((r) => (
                          <div key={r.id} style={{ fontSize: '11px', marginTop: '4px' }}>
                            {r.assetType} · {r.crs} · SHA-256: {r.fileHashSha256?.slice(0, 12)}...
                          </div>
                        ))}
                      </div>
                    )}
                    {comparisons.length > 0 ? (
                      comparisons.map((c) => (
                        <div key={c.id} style={{ padding: '6px', borderTop: '1px solid var(--border-light)' }}>
                          {c.periodLabel}: NDVI {c.ndviMean} (Δ {c.ndviDeltaVsBaseline})
                        </div>
                      ))
                    ) : (
                      <div>Baseline Version: {selectedAssessment.baselineVersionId?.slice(0, 8)}... | Geometry Version: {selectedAssessment.approvedGeometryVersionId?.slice(0, 8)}...</div>
                    )}
                  </div>
                </div>
              </div>

              {/* Qwen AI Interpretation */}
              <div style={{ backgroundColor: '#fff', border: '1px solid var(--border-light)', borderRadius: 'var(--radius-md)', padding: '16px' }}>
                <div style={{ display: 'flex', justifyContent: 'space-between', alignItems: 'center', marginBottom: '8px' }}>
                  <h4 style={{ margin: 0, fontSize: '14px' }}>Qwen3-VL-2B Advisory Interpretation</h4>
                  {aiInterpretation && (
                    <span style={{ fontSize: '10px', fontWeight: 700, padding: '2px 8px', borderRadius: '999px', backgroundColor: '#eff6ff', color: '#1e40af' }}>
                      {aiInterpretation.aiStatus} · {aiInterpretation.modelId}
                    </span>
                  )}
                </div>
                {!aiInterpretation ? (
                  <div style={{ fontSize: '12px', color: 'var(--text-secondary)' }}>No AI interpretation recorded yet.</div>
                ) : (
                  <div style={{ fontSize: '12px', display: 'flex', flexDirection: 'column', gap: '8px' }}>
                    <div><strong>Summary:</strong> {aiInterpretation.summary}</div>
                    <div><strong>Implications:</strong> {aiInterpretation.implications}</div>
                    {aiInterpretation.evidenceGapsJson?.length > 0 && (
                      <div>
                        <strong>Evidence Gaps:</strong>
                        <ul style={{ margin: '4px 0 0 18px', padding: 0 }}>
                          {aiInterpretation.evidenceGapsJson.map((g, idx) => <li key={idx}>{g}</li>)}
                        </ul>
                      </div>
                    )}
                  </div>
                )}
              </div>

              {/* Human Review Controls */}
              <div style={{ backgroundColor: '#fff', border: '1px solid var(--border-light)', borderRadius: 'var(--radius-md)', padding: '16px' }}>
                <h4 style={{ margin: '0 0 10px 0', fontSize: '14px' }}>Human Review &amp; Approval Workflow</h4>
                <div style={{ display: 'flex', gap: '8px', alignItems: 'center', marginBottom: '10px' }}>
                  <input
                    value={reviewComment}
                    onChange={(e) => setReviewComment(e.target.value)}
                    placeholder="Review notes or rejection reason..."
                    style={{ flex: 1, padding: '8px', border: '1px solid var(--border-light)', borderRadius: '4px', fontSize: '12px' }}
                  />
                  <button onClick={() => handleReviewAction(apiClient.submitChangeAssessment, 'submitted')} style={{ padding: '8px 12px', borderRadius: '4px', border: '1px solid var(--border-light)', backgroundColor: '#fff', fontSize: '12px', fontWeight: 600, cursor: 'pointer' }}>
                    Submit for Review
                  </button>
                  <button onClick={() => handleReviewAction(apiClient.approveChangeAssessment, 'approved')} style={{ display: 'flex', alignItems: 'center', gap: '4px', padding: '8px 12px', borderRadius: '4px', border: 'none', backgroundColor: '#15803d', color: '#fff', fontSize: '12px', fontWeight: 600, cursor: 'pointer' }}>
                    <CheckCircle2 size={14} /> Approve
                  </button>
                  <button onClick={() => handleReviewAction(apiClient.rejectChangeAssessment, 'rejected')} style={{ display: 'flex', alignItems: 'center', gap: '4px', padding: '8px 12px', borderRadius: '4px', border: 'none', backgroundColor: '#b91c1c', color: '#fff', fontSize: '12px', fontWeight: 600, cursor: 'pointer' }}>
                    <XCircle size={14} /> Reject
                  </button>
                </div>
                {reviewHistory.length > 0 && (
                  <div style={{ fontSize: '11px', color: 'var(--text-secondary)', borderTop: '1px solid var(--border-light)', paddingTop: '8px' }}>
                    {reviewHistory.map((h) => (
                      <div key={h.id}>{h.action}: {h.previousStatus} → {h.newStatus} {h.comments ? `(${h.comments})` : ''}</div>
                    ))}
                  </div>
                )}
              </div>
            </>
          )}
        </div>
      </div>
    </div>
  );
}
