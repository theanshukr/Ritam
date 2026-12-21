import React, { useState, useEffect, useCallback } from 'react';
import { apiClient } from '../api/client';
import { Activity, AlertTriangle, Calendar, CheckCircle2, Clock, GitBranch, Layers, Plus, RefreshCw, Search, XCircle, ZoomIn, ZoomOut } from 'lucide-react';

const STATUS_META = {
  COMPLETED: { bg: '#f0fdf4', border: '#16a34a', text: '#166534', label: 'Completed', Icon: CheckCircle2 },
  IN_PROGRESS: { bg: '#eff6ff', border: '#2563eb', text: '#1e40af', label: 'In Progress', Icon: Activity },
  PENDING: { bg: '#fffbeb', border: '#d97706', text: '#b45309', label: 'Pending', Icon: Clock },
  REQUIRES_ATTENTION: { bg: '#fef2f2', border: '#dc2626', text: '#991b1b', label: 'Attention', Icon: AlertTriangle },
  NOT_AVAILABLE: { bg: '#f3f4f6', border: '#9ca3af', text: '#4b5563', label: 'Not Available', Icon: XCircle },
};

const PHASE_TO_NAV = {
  PHASE_1: 'documents',
  PHASE_2: 'geospatial',
  PHASE_3: 'baseline',
  PHASE_4: 'satellite',
  PHASE_5: 'change-detection',
  PHASE_6: 'risk-intelligence',
  PHASE_7: 'field-vault',
  PHASE_8: 'compliance-decisions',
  PHASE_9: 'reports-comm',
};

export default function DigitalTwinView({ selectedProject, onNavigateTab }) {
  const [overview, setOverview] = useState(null);
  const [lifecycle, setLifecycle] = useState(null);
  const [envHistory, setEnvHistory] = useState({ ndviTimeSeries: [] });
  const [selectedNode, setSelectedNode] = useState(null);

  const [trackFilter, setTrackFilter] = useState('COMBINED');
  const [statusFilter, setStatusFilter] = useState('');
  const [searchQuery, setSearchQuery] = useState('');
  const [dateFrom, setDateFrom] = useState('');
  const [dateTo, setDateTo] = useState('');
  const [zoomScale, setZoomScale] = useState(1);

  const [tenderTitle, setTenderTitle] = useState('');
  const [tenderDate, setTenderDate] = useState('');
  const [tenderRef, setTenderRef] = useState('');

  const [loading, setLoading] = useState(false);
  const [error, setError] = useState('');
  const [notice, setNotice] = useState('');

  const loadData = useCallback(async () => {
    if (!selectedProject?.id) return;
    setLoading(true);
    setError('');
    try {
      const [ov, lc, hist] = await Promise.all([
        apiClient.getDigitalTwinOverview(selectedProject.id),
        apiClient.getDigitalTwinLifecycle(selectedProject.id),
        apiClient.getDigitalTwinEnvironmentalHistory(selectedProject.id),
      ]);
      setOverview(ov);
      setLifecycle(lc);
      setEnvHistory(hist || { ndviTimeSeries: [] });
    } catch (err) {
      setError(err.message);
    } finally {
      setLoading(false);
    }
  }, [selectedProject?.id]);

  useEffect(() => {
    loadData();
  }, [loadData]);

  const handleRegisterTenderMilestone = async (e) => {
    e.preventDefault();
    if (!selectedProject?.id || !tenderTitle) return;
    setError('');
    try {
      await apiClient.registerLifecycleEvent(selectedProject.id, {
        tenderId: tenderRef || null,
        lifecycleTrack: 'TENDER',
        lifecycleType: 'PROCUREMENT',
        eventType: 'TENDER_MILESTONE',
        eventTitle: tenderTitle,
        eventDescription: `Registered tender milestone (${tenderRef || 'Manual entry'})`,
        occurredAt: tenderDate ? new Date(tenderDate).toISOString() : null,
        status: 'COMPLETED',
      });
      setTenderTitle('');
      setTenderDate('');
      setNotice('Tender milestone registered in Digital Twin.');
      await loadData();
    } catch (err) {
      setError(err.message);
    }
  };

  const handleCaptureSnapshot = async () => {
    if (!selectedProject?.id) return;
    try {
      const s = await apiClient.captureDigitalTwinSnapshot(selectedProject.id, 'Manual Twin Snapshot');
      setNotice(`Captured Digital Twin snapshot (${s.snapshotLabel})`);
    } catch (err) {
      setError(err.message);
    }
  };

  if (!selectedProject) {
    return <div style={{ padding: '32px', color: 'var(--text-secondary)' }}>Select a project to open Phase 10 Environmental Digital Twin.</div>;
  }

  const filterNodes = (nodes = []) =>
    nodes.filter((n) => {
      if (statusFilter && n.status !== statusFilter) return false;
      if (searchQuery && !(`${n.title} ${n.description} ${n.sourcePhase}`).toLowerCase().includes(searchQuery.toLowerCase())) return false;
      if (dateFrom || dateTo) {
        if (!n.occurredAt) return false;
        const occurred = new Date(n.occurredAt).getTime();
        if (Number.isNaN(occurred)) return false;
        if (dateFrom && occurred < new Date(`${dateFrom}T00:00:00`).getTime()) return false;
        if (dateTo && occurred > new Date(`${dateTo}T23:59:59.999`).getTime()) return false;
      }
      return true;
    });

  const tenderNodes = trackFilter === 'ENVIRONMENTAL' ? [] : filterNodes(lifecycle?.tenderTrack || []);
  const envNodes = trackFilter === 'TENDER' ? [] : filterNodes(lifecycle?.environmentalTrack || []);

  const renderNodeCard = (node) => {
    const meta = STATUS_META[node.status] || STATUS_META.PENDING;
    const Icon = meta.Icon;
    const isSelected = selectedNode?.nodeId === node.nodeId;
    return (
      <button
        key={node.nodeId}
        onClick={() => setSelectedNode(node)}
        style={{
          minWidth: `${Math.round(210 * zoomScale)}px`,
          maxWidth: `${Math.round(230 * zoomScale)}px`,
          textAlign: 'left',
          padding: '10px 12px',
          borderRadius: '8px',
          border: isSelected ? '2px solid var(--color-forest)' : `1.5px solid ${meta.border}`,
          backgroundColor: meta.bg,
          cursor: 'pointer',
          flexShrink: 0,
          boxShadow: isSelected ? '0 4px 12px rgba(0,0,0,0.08)' : 'none',
        }}
      >
        <div style={{ display: 'flex', justifyContent: 'space-between', alignItems: 'center', fontSize: '10px', fontWeight: 700, color: meta.text }}>
          <span>{node.sourcePhase}</span>
          <span style={{ display: 'flex', alignItems: 'center', gap: '3px' }}><Icon size={12} /> {meta.label}</span>
        </div>
        <div style={{ fontWeight: 700, fontSize: '12px', color: 'var(--text-primary)', marginTop: '4px' }}>{node.title}</div>
        <div style={{ fontSize: '11px', color: 'var(--text-secondary)', marginTop: '3px', display: 'flex', alignItems: 'center', gap: '4px' }}>
          <Calendar size={11} />
          {node.occurredAt ? new Date(node.occurredAt).toLocaleDateString() : 'Date Unavailable'}
        </div>
      </button>
    );
  };

  return (
    <div style={{ flex: 1, overflowY: 'auto', padding: '24px 32px', backgroundColor: 'var(--bg-canvas)' }}>
      {/* Header */}
      <div style={{ display: 'flex', justifyContent: 'space-between', alignItems: 'center', marginBottom: '18px' }}>
        <div>
          <span className="editorial-kicker" style={{ color: 'var(--color-forest-bright)' }}>
            Phase 10 · Environmental Digital Twin
          </span>
          <h1 style={{ fontFamily: 'var(--font-display)', fontSize: '24px', margin: '4px 0', color: 'var(--text-primary)' }}>
            {selectedProject.name} — Unified Tender &amp; Environmental Lifecycle Twin
          </h1>
          <p style={{ fontSize: '13px', color: 'var(--text-secondary)', margin: 0 }}>
            Synchronized real-data lifecycle graph connecting procurement milestones with Phases 1–9 environmental clearance, satellite monitoring, field verification, compliance, and reporting.
          </p>
        </div>
        <div style={{ display: 'flex', gap: '8px' }}>
          <button onClick={handleCaptureSnapshot} style={{ padding: '8px 12px', borderRadius: '4px', border: 'none', backgroundColor: 'var(--color-forest)', color: '#fff', fontSize: '12px', fontWeight: 600, cursor: 'pointer' }}>
            Capture Snapshot
          </button>
          <button onClick={loadData} disabled={loading} style={{ display: 'flex', alignItems: 'center', gap: '6px', padding: '8px 12px', borderRadius: '4px', border: '1px solid var(--border-light)', backgroundColor: '#fff', fontSize: '12px', fontWeight: 600, cursor: 'pointer' }}>
            <RefreshCw size={14} /> Refresh
          </button>
        </div>
      </div>

      {error && <div style={{ padding: '10px 14px', marginBottom: '14px', borderRadius: '4px', backgroundColor: '#fef2f2', border: '1px solid #fecaca', color: '#991b1b', fontSize: '13px' }}>{error}</div>}
      {notice && <div style={{ padding: '10px 14px', marginBottom: '14px', borderRadius: '4px', backgroundColor: '#f0fdf4', border: '1px solid #bbf7d0', color: '#166534', fontSize: '13px' }}>{notice}</div>}

      {/* Current Position & 6-Domain Overview */}
      <div style={{ display: 'grid', gridTemplateColumns: 'repeat(6, 1fr)', gap: '12px', marginBottom: '18px' }}>
        <div style={{ backgroundColor: '#fff', border: '1px solid var(--border-light)', borderRadius: '8px', padding: '12px' }}>
          <div style={{ fontSize: '10px', fontWeight: 700, color: 'var(--text-secondary)' }}>CURRENT POSITION</div>
          <div style={{ fontSize: '13px', fontWeight: 700, marginTop: '4px' }}>{overview?.project?.currentLifecycleStage || '—'}</div>
        </div>
        <div style={{ backgroundColor: '#fff', border: '1px solid var(--border-light)', borderRadius: '8px', padding: '12px' }}>
          <div style={{ fontSize: '10px', fontWeight: 700, color: 'var(--text-secondary)' }}>BASELINE / LATEST NDVI</div>
          <div style={{ fontSize: '14px', fontWeight: 700, marginTop: '4px' }}>{overview?.environmentalHealth?.baselineNdviMean} / {overview?.environmentalHealth?.latestNdviMean}</div>
        </div>
        <div style={{ backgroundColor: '#fff', border: '1px solid var(--border-light)', borderRadius: '8px', padding: '12px' }}>
          <div style={{ fontSize: '10px', fontWeight: 700, color: 'var(--text-secondary)' }}>COMPLIANCE (PHASE 8)</div>
          <div style={{ fontSize: '14px', fontWeight: 700, marginTop: '4px' }}>{overview?.compliance?.overallStatus || 'NOT_ASSESSED'}</div>
        </div>
        <div style={{ backgroundColor: '#fff', border: '1px solid var(--border-light)', borderRadius: '8px', padding: '12px' }}>
          <div style={{ fontSize: '10px', fontWeight: 700, color: 'var(--text-secondary)' }}>RISK SCORE (PHASE 6)</div>
          <div style={{ fontSize: '14px', fontWeight: 700, marginTop: '4px' }}>{overview?.risks?.latestRiskScore} ({overview?.risks?.latestRiskCategory})</div>
        </div>
        <div style={{ backgroundColor: '#fff', border: '1px solid var(--border-light)', borderRadius: '8px', padding: '12px' }}>
          <div style={{ fontSize: '10px', fontWeight: 700, color: 'var(--text-secondary)' }}>VERIFIED EVIDENCE</div>
          <div style={{ fontSize: '14px', fontWeight: 700, marginTop: '4px' }}>{overview?.inspections?.verifiedEvidence ?? 0} / {overview?.inspections?.evidenceUploaded ?? 0}</div>
        </div>
        <div style={{ backgroundColor: '#fff', border: '1px solid var(--border-light)', borderRadius: '8px', padding: '12px' }}>
          <div style={{ fontSize: '10px', fontWeight: 700, color: 'var(--text-secondary)' }}>REPORTS / COMMS</div>
          <div style={{ fontSize: '14px', fontWeight: 700, marginTop: '4px' }}>{overview?.reportingAndCommunication?.reportsGenerated ?? 0} / {overview?.reportingAndCommunication?.communicationsDispatched ?? 0}</div>
        </div>
      </div>

      {/* MANDATORY INTERACTIVE 2-TRACK LIFECYCLE GRAPH */}
      <div style={{ backgroundColor: '#fff', border: '1px solid var(--border-light)', borderRadius: '8px', padding: '18px', marginBottom: '18px' }}>
        <div style={{ display: 'flex', justifyContent: 'space-between', alignItems: 'center', flexWrap: 'wrap', gap: '10px', marginBottom: '14px' }}>
          <div style={{ display: 'flex', alignItems: 'center', gap: '8px' }}>
            <GitBranch size={16} color="var(--color-forest)" />
            <h3 style={{ margin: 0, fontSize: '15px' }}>Synchronized Tender &amp; Environmental Lifecycle Graph</h3>
          </div>
          <div style={{ display: 'flex', gap: '8px', alignItems: 'center', fontSize: '12px' }}>
            <div style={{ display: 'flex', alignItems: 'center', border: '1px solid var(--border-light)', borderRadius: '4px', padding: '2px 6px' }}>
              <Search size={12} />
              <input value={searchQuery} onChange={(e) => setSearchQuery(e.target.value)} placeholder="Search milestones..." style={{ border: 'none', outline: 'none', padding: '4px', fontSize: '12px' }} />
            </div>
            <select value={trackFilter} onChange={(e) => setTrackFilter(e.target.value)} style={{ padding: '5px 8px', border: '1px solid var(--border-light)', borderRadius: '4px' }}>
              <option value="COMBINED">Combined View</option>
              <option value="TENDER">Tender Track Only</option>
              <option value="ENVIRONMENTAL">Environmental Track Only</option>
            </select>
            <select value={statusFilter} onChange={(e) => setStatusFilter(e.target.value)} style={{ padding: '5px 8px', border: '1px solid var(--border-light)', borderRadius: '4px' }}>
              <option value="">All Statuses</option>
              <option value="COMPLETED">Completed</option>
              <option value="IN_PROGRESS">In Progress</option>
              <option value="PENDING">Pending</option>
              <option value="REQUIRES_ATTENTION">Requires Attention</option>
              <option value="NOT_AVAILABLE">Not Available</option>
            </select>
            <input type="date" aria-label="Filter from date" value={dateFrom} onChange={(e) => setDateFrom(e.target.value)} style={{ padding: '4px 6px', border: '1px solid var(--border-light)', borderRadius: '4px', fontSize: '12px' }} />
            <input type="date" aria-label="Filter to date" value={dateTo} onChange={(e) => setDateTo(e.target.value)} style={{ padding: '4px 6px', border: '1px solid var(--border-light)', borderRadius: '4px', fontSize: '12px' }} />
            {(dateFrom || dateTo) && (
              <button onClick={() => { setDateFrom(''); setDateTo(''); }} style={{ padding: '4px 8px', border: '1px solid var(--border-light)', borderRadius: '4px', backgroundColor: '#fff', fontSize: '11px', cursor: 'pointer' }}>
                Clear Dates
              </button>
            )}
            <button onClick={() => setZoomScale((z) => Math.max(0.8, z - 0.1))} style={{ padding: '4px', cursor: 'pointer' }}><ZoomOut size={14} /></button>
            <button onClick={() => setZoomScale((z) => Math.min(1.3, z + 0.1))} style={{ padding: '4px', cursor: 'pointer' }}><ZoomIn size={14} /></button>
          </div>
        </div>

        {/* Track 1: Tender / Procurement */}
        {trackFilter !== 'ENVIRONMENTAL' && (
          <div style={{ marginBottom: '14px' }}>
            <div style={{ fontSize: '11px', fontWeight: 700, color: 'var(--text-secondary)', marginBottom: '6px' }}>TRACK 1 — TENDER / PROJECT EXECUTION LIFECYCLE</div>
            <div style={{ display: 'flex', gap: '12px', overflowX: 'auto', paddingBottom: '8px', alignItems: 'center' }}>
              {tenderNodes.map((n, idx) => (
                <React.Fragment key={n.nodeId}>
                  {renderNodeCard(n)}
                  {idx < tenderNodes.length - 1 && <span style={{ color: '#9ca3af', fontWeight: 700 }}>→</span>}
                </React.Fragment>
              ))}
            </div>
          </div>
        )}

        {/* Track 2: Environmental & Compliance */}
        {trackFilter !== 'TENDER' && (
          <div>
            <div style={{ fontSize: '11px', fontWeight: 700, color: 'var(--color-forest)', marginBottom: '6px' }}>TRACK 2 — ENVIRONMENTAL &amp; COMPLIANCE LIFECYCLE (PHASES 1–9)</div>
            <div style={{ display: 'flex', gap: '12px', overflowX: 'auto', paddingBottom: '8px', alignItems: 'center' }}>
              {envNodes.length === 0 ? (
                <div style={{ fontSize: '12px', color: 'var(--text-secondary)' }}>No environmental lifecycle events match the current filter.</div>
              ) : envNodes.map((n, idx) => (
                <React.Fragment key={n.nodeId}>
                  {renderNodeCard(n)}
                  {idx < envNodes.length - 1 && <span style={{ color: 'var(--color-forest)', fontWeight: 700 }}>→</span>}
                </React.Fragment>
              ))}
            </div>
          </div>
        )}

        <div style={{ marginTop: '10px', fontSize: '11px', color: 'var(--text-secondary)' }}>
          <strong>Next Pending Milestone:</strong> {lifecycle?.nextPendingMilestone || '—'}
        </div>
      </div>

      {/* Bottom 2-column: Node Detail Drawer + Tender Registration & NDVI Analytics */}
      <div style={{ display: 'grid', gridTemplateColumns: '1fr 1fr', gap: '18px' }}>
        <div style={{ backgroundColor: '#fff', border: '1px solid var(--border-light)', borderRadius: '8px', padding: '16px', fontSize: '12px' }}>
          <h4 style={{ margin: '0 0 10px 0', fontSize: '14px' }}>Selected Lifecycle Node Details</h4>
          {!selectedNode ? (
            <div style={{ color: 'var(--text-secondary)' }}>Click any node in the Tender or Environmental lifecycle graph above to inspect its source record and jump to its phase module.</div>
          ) : (
            <div style={{ display: 'flex', flexDirection: 'column', gap: '6px' }}>
              <div><strong>Title:</strong> {selectedNode.title}</div>
              <div><strong>Track / Type:</strong> {selectedNode.track} · {selectedNode.lifecycleType}</div>
              <div><strong>Source Phase:</strong> {selectedNode.sourcePhase} ({selectedNode.sourceEntityType} · {selectedNode.sourceEntityId})</div>
              <div><strong>Status:</strong> {selectedNode.status}</div>
              <div><strong>Occurred At:</strong> {selectedNode.occurredAt || 'Unavailable'}</div>
              <div><strong>Description:</strong> {selectedNode.description}</div>
              {PHASE_TO_NAV[selectedNode.sourcePhase] && onNavigateTab && (
                <button
                  onClick={() => onNavigateTab(PHASE_TO_NAV[selectedNode.sourcePhase])}
                  style={{ marginTop: '6px', alignSelf: 'flex-start', padding: '6px 12px', backgroundColor: 'var(--color-forest)', color: '#fff', border: 'none', borderRadius: '4px', fontWeight: 600, cursor: 'pointer' }}
                >
                  Open {selectedNode.sourcePhase} Module
                </button>
              )}
            </div>
          )}
        </div>

        <div style={{ display: 'flex', flexDirection: 'column', gap: '16px' }}>
          <form onSubmit={handleRegisterTenderMilestone} style={{ backgroundColor: '#fff', border: '1px solid var(--border-light)', borderRadius: '8px', padding: '16px', fontSize: '12px' }}>
            <h4 style={{ margin: '0 0 8px 0', fontSize: '14px' }}>Register Verified Tender / Procurement Milestone</h4>
            <div style={{ display: 'grid', gridTemplateColumns: '1fr 1fr 1fr auto', gap: '6px' }}>
              <input value={tenderTitle} onChange={(e) => setTenderTitle(e.target.value)} placeholder="e.g. Tender Awarded" required style={{ padding: '6px', border: '1px solid var(--border-light)', borderRadius: '4px' }} />
              <input value={tenderRef} onChange={(e) => setTenderRef(e.target.value)} placeholder="Tender ID" style={{ padding: '6px', border: '1px solid var(--border-light)', borderRadius: '4px' }} />
              <input type="date" value={tenderDate} onChange={(e) => setTenderDate(e.target.value)} style={{ padding: '6px', border: '1px solid var(--border-light)', borderRadius: '4px' }} />
              <button type="submit" style={{ padding: '6px 10px', backgroundColor: 'var(--color-forest)', color: '#fff', border: 'none', borderRadius: '4px', cursor: 'pointer' }}><Plus size={14} /></button>
            </div>
          </form>

          <div style={{ backgroundColor: '#fff', border: '1px solid var(--border-light)', borderRadius: '8px', padding: '16px', fontSize: '12px' }}>
            <h4 style={{ margin: '0 0 8px 0', fontSize: '14px', display: 'flex', alignItems: 'center', gap: '6px' }}>
              <Layers size={14} /> Environmental NDVI Time-Series ({envHistory.ndviTimeSeries?.length || 0} points)
            </h4>
            {!envHistory.ndviTimeSeries?.length ? (
              <div style={{ color: 'var(--text-secondary)' }}>No timestamped baseline or Phase 5 NDVI observations recorded yet.</div>
            ) : (
              <div style={{ display: 'flex', flexDirection: 'column', gap: '6px' }}>
                {envHistory.ndviTimeSeries.map((pt, i) => (
                  <div key={i} style={{ display: 'flex', alignItems: 'center', gap: '8px' }}>
                    <span style={{ width: '110px', fontSize: '11px' }}>{pt.date}</span>
                    <div style={{ flex: 1, height: '14px', backgroundColor: '#f3f4f6', borderRadius: '4px', overflow: 'hidden' }}>
                      <div style={{ width: `${Math.max(4, Math.min(100, Math.round((pt.ndviMean || 0) * 100)))}%`, height: '100%', backgroundColor: 'var(--color-forest)' }} />
                    </div>
                    <span style={{ width: '70px', fontWeight: 700, textAlign: 'right' }}>{pt.ndviMean}</span>
                  </div>
                ))}
              </div>
            )}
          </div>
        </div>
      </div>
    </div>
  );
}
