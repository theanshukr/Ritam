import React, { useEffect, useState } from 'react';
import { CheckCircle, XCircle, Send, Satellite, AlertTriangle, Layers } from 'lucide-react';
import { apiClient } from '../api/client';

export default function SpatialBaselineView({ selectedProject, onNavigateTab }) {
  const projectId = selectedProject?.id;

  const [baselines, setBaselines] = useState([]);
  const [selectedDetail, setSelectedDetail] = useState(null);
  const [observations, setObservations] = useState([]);
  const [geomInfo, setGeomInfo] = useState(null);
  const [statusMsg, setStatusMsg] = useState('');

  const [startDate, setStartDate] = useState('2025-10-01');
  const [endDate, setEndDate] = useState('2025-12-31');
  const [ecDate, setEcDate] = useState('2025-09-15');
  const [commDate, setCommDate] = useState('2026-01-10');
  const [maxCloud, setMaxCloud] = useState(20);
  const [mission, setMission] = useState('SENTINEL_2');
  const [rejectReason, setRejectReason] = useState('');

  const loadAll = async () => {
    if (!projectId) return;
    const [bList, obsList, gInfo] = await Promise.all([
      apiClient.getSpatialBaselines(projectId),
      apiClient.getSatelliteObservations(projectId),
      apiClient.getProjectGeometries(projectId),
    ]);
    setBaselines(bList || []);
    setObservations(obsList || []);
    setGeomInfo(gInfo);
    if (bList && bList.length > 0) {
      const det = await apiClient.getSpatialBaselineDetail(projectId, bList[0].id);
      setSelectedDetail(det);
    } else {
      setSelectedDetail(null);
    }
  };

  useEffect(() => {
    loadAll();
  }, [projectId]);

  const handleSearchSatellite = async () => {
    if (!projectId) return;
    setStatusMsg(`Searching ${mission} observations...`);
    try {
      const res = await apiClient.searchSatelliteObservations(projectId, mission, startDate, endDate, maxCloud);
      setStatusMsg(`Discovered ${res.length} ${mission} observation(s).`);
      await loadAll();
    } catch (err) {
      setStatusMsg(err.message);
    }
  };

  const handleCreateBaseline = async () => {
    if (!projectId) return;
    setStatusMsg('Generating spatial baseline...');
    try {
      const res = await apiClient.createSpatialBaseline(projectId, {
        baseline_period_start: startDate,
        baseline_period_end: endDate,
        ec_approval_date: ecDate,
        project_commencement_date: commDate,
        max_cloud_cover: Number(maxCloud),
        auto_discover: true,
      });
      setStatusMsg(`Baseline created (${res.baseline?.status} / ${res.baseline?.qualityFlag}).`);
      await loadAll();
    } catch (err) {
      setStatusMsg(err.message);
    }
  };

  const currentBaseline = selectedDetail?.baseline;
  const currentVersion = selectedDetail?.current_version;

  return (
    <div style={{ padding: '24px 36px', height: '100%', overflowY: 'auto', backgroundColor: 'var(--bg-canvas)' }}>
      {/* Unified Phases 1-4 Navigation Banner */}
      <div style={{ display: 'flex', gap: '8px', marginBottom: '18px', flexWrap: 'wrap', alignItems: 'center' }}>
        <span className="editorial-kicker" style={{ color: 'var(--color-forest-bright)', marginRight: '8px' }}>UNIFIED PIPELINE:</span>
        <button onClick={() => onNavigateTab('documents')} className="btn-editorial-secondary" style={{ padding: '5px 12px', fontSize: '11.5px' }}>1. Document AI</button>
        <button onClick={() => onNavigateTab('geospatial')} className="btn-editorial-secondary" style={{ padding: '5px 12px', fontSize: '11.5px' }}>
          2. Geospatial ({geomInfo?.geometry_status || 'NONE'})
        </button>
        <button onClick={() => onNavigateTab('satellite')} className="btn-editorial-secondary" style={{ padding: '5px 12px', fontSize: '11.5px' }}>
          4. Satellite ({observations.length} scenes)
        </button>
        <span style={{ padding: '5px 12px', fontSize: '11.5px', backgroundColor: 'var(--color-forest)', color: '#fff', borderRadius: '4px', fontWeight: 600 }}>
          3. Spatial Baseline ({currentBaseline?.status || 'NONE'})
        </span>
      </div>

      <h1 style={{ fontSize: '24px', marginBottom: '6px' }}>Spatial Baseline Engine — {selectedProject?.name || 'Select Project'}</h1>
      <p style={{ fontSize: '12.5px', color: 'var(--text-secondary)', marginBottom: '16px' }}>
        Pre-project environmental condition baseline using Sentinel-2 (10m spectral greenness) and Sentinel-1 SAR observations.
      </p>

      {statusMsg && <div style={{ padding: '10px 14px', backgroundColor: '#eef5f0', border: '1px solid var(--color-forest)', borderRadius: '6px', marginBottom: '16px', fontSize: '13px' }}>{statusMsg}</div>}

      {/* Configuration & Generation Form */}
      <div style={{ backgroundColor: '#fff', padding: '18px', borderRadius: '8px', border: '1px solid var(--border-light)', marginBottom: '18px' }}>
        <div style={{ display: 'grid', gridTemplateColumns: 'repeat(6, 1fr)', gap: '10px', alignItems: 'end' }}>
          <div>
            <label style={{ fontSize: '11px', fontWeight: 700, display: 'block' }}>Mission</label>
            <select value={mission} onChange={(e) => setMission(e.target.value)} style={{ width: '100%', padding: '7px', border: '1px solid var(--border-light)', borderRadius: '4px' }}>
              <option value="SENTINEL_2">Sentinel-2 L2A</option>
              <option value="SENTINEL_1">Sentinel-1 SAR</option>
            </select>
          </div>
          <div>
            <label style={{ fontSize: '11px', fontWeight: 700, display: 'block' }}>Baseline Start</label>
            <input type="date" value={startDate} onChange={(e) => setStartDate(e.target.value)} style={{ width: '100%', padding: '6px', border: '1px solid var(--border-light)', borderRadius: '4px' }} />
          </div>
          <div>
            <label style={{ fontSize: '11px', fontWeight: 700, display: 'block' }}>Baseline End</label>
            <input type="date" value={endDate} onChange={(e) => setEndDate(e.target.value)} style={{ width: '100%', padding: '6px', border: '1px solid var(--border-light)', borderRadius: '4px' }} />
          </div>
          <div>
            <label style={{ fontSize: '11px', fontWeight: 700, display: 'block' }}>EC Approval Date</label>
            <input type="date" value={ecDate} onChange={(e) => setEcDate(e.target.value)} style={{ width: '100%', padding: '6px', border: '1px solid var(--border-light)', borderRadius: '4px' }} />
          </div>
          <div>
            <label style={{ fontSize: '11px', fontWeight: 700, display: 'block' }}>Commencement Date</label>
            <input type="date" value={commDate} onChange={(e) => setCommDate(e.target.value)} style={{ width: '100%', padding: '6px', border: '1px solid var(--border-light)', borderRadius: '4px' }} />
          </div>
          <div>
            <label style={{ fontSize: '11px', fontWeight: 700, display: 'block' }}>Max Cloud %</label>
            <input type="number" value={maxCloud} onChange={(e) => setMaxCloud(e.target.value)} style={{ width: '100%', padding: '6px', border: '1px solid var(--border-light)', borderRadius: '4px' }} />
          </div>
        </div>
        <div style={{ display: 'flex', gap: '10px', marginTop: '14px' }}>
          <button onClick={handleSearchSatellite} className="btn-editorial-secondary" style={{ padding: '8px 14px', fontSize: '12.5px', display: 'inline-flex', alignItems: 'center', gap: '6px' }}>
            <Satellite size={14} /> Search Satellite Catalog
          </button>
          <button onClick={handleCreateBaseline} className="btn-editorial-primary" style={{ padding: '8px 16px', fontSize: '12.5px', display: 'inline-flex', alignItems: 'center', gap: '6px' }}>
            <Layers size={14} /> Generate Pre-Project Baseline
          </button>
        </div>
      </div>

      {/* Baseline Results & Approval */}
      {currentBaseline && (
        <div style={{ backgroundColor: '#fff', padding: '18px', borderRadius: '8px', border: '1px solid var(--border-light)', marginBottom: '18px' }}>
          <div style={{ display: 'flex', justifyContent: 'space-between', marginBottom: '12px' }}>
            <div>
              <strong>Status: {currentBaseline.status}</strong> · Quality Flag: <strong>{currentBaseline.qualityFlag}</strong>
            </div>
            <div style={{ fontSize: '12px', color: 'var(--text-secondary)' }}>
              Observations Used: {currentVersion?.observationCount ?? 0} · Resolution: {currentVersion?.spatialResolutionM ?? 10}m
            </div>
          </div>

          {currentBaseline.qualityFlag === 'INSUFFICIENT_IMAGERY' && (
            <div style={{ padding: '10px', backgroundColor: '#fff8e6', border: '1px solid #e6c255', borderRadius: '6px', marginBottom: '12px', fontSize: '12.5px' }}>
              <AlertTriangle size={14} style={{ verticalAlign: 'middle' }} /> {currentVersion?.qualityNotes}
            </div>
          )}

          <div style={{ display: 'grid', gridTemplateColumns: 'repeat(4, 1fr)', gap: '12px', marginBottom: '14px' }}>
            <div style={{ padding: '12px', backgroundColor: '#f8faf9', borderRadius: '6px' }}>
              <div style={{ fontSize: '11px', color: 'var(--text-muted)' }}>Mean NDVI</div>
              <div style={{ fontSize: '20px', fontWeight: 700 }}>{currentVersion?.ndviMean ?? 'N/A'}</div>
            </div>
            <div style={{ padding: '12px', backgroundColor: '#f8faf9', borderRadius: '6px' }}>
              <div style={{ fontSize: '11px', color: 'var(--text-muted)' }}>Vegetation Coverage</div>
              <div style={{ fontSize: '20px', fontWeight: 700 }}>{currentVersion?.vegetationCoveragePct != null ? `${currentVersion.vegetationCoveragePct}%` : 'N/A'}</div>
            </div>
            <div style={{ padding: '12px', backgroundColor: '#f8faf9', borderRadius: '6px' }}>
              <div style={{ fontSize: '11px', color: 'var(--text-muted)' }}>Water Coverage</div>
              <div style={{ fontSize: '20px', fontWeight: 700 }}>{currentVersion?.waterCoveragePct != null ? `${currentVersion.waterCoveragePct}%` : 'N/A'}</div>
            </div>
            <div style={{ padding: '12px', backgroundColor: '#f8faf9', borderRadius: '6px' }}>
              <div style={{ fontSize: '11px', color: 'var(--text-muted)' }}>Avg Cloud Cover</div>
              <div style={{ fontSize: '20px', fontWeight: 700 }}>{currentVersion?.avgCloudCoverPct != null ? `${currentVersion.avgCloudCoverPct.toFixed(1)}%` : 'N/A'}</div>
            </div>
          </div>

          <div style={{ fontSize: '11.5px', color: 'var(--text-muted)', marginBottom: '14px' }}>
            Scientific Basis: Sentinel-2 10m NDVI measures spectral greenness, not individual tree counts or survival proof.
          </div>

          <div style={{ display: 'flex', gap: '8px', alignItems: 'center' }}>
            <button onClick={async () => { await apiClient.submitSpatialBaseline(projectId, currentBaseline.id); await loadAll(); }} className="btn-editorial-secondary" style={{ padding: '7px 14px', fontSize: '12px' }}>
              <Send size={13} /> Submit for Review
            </button>
            <button onClick={async () => { await apiClient.approveSpatialBaseline(projectId, currentBaseline.id); await loadAll(); }} className="btn-editorial-primary" style={{ padding: '7px 14px', fontSize: '12px' }}>
              <CheckCircle size={13} /> Approve Baseline
            </button>
            <input value={rejectReason} onChange={(e) => setRejectReason(e.target.value)} placeholder="Rejection reason..." style={{ padding: '6px 8px', border: '1px solid var(--border-light)', borderRadius: '4px', fontSize: '12px' }} />
            <button onClick={async () => { await apiClient.rejectSpatialBaseline(projectId, currentBaseline.id, rejectReason); await loadAll(); }} style={{ padding: '7px 12px', color: 'crimson', fontSize: '12px' }}>
              <XCircle size={13} /> Reject
            </button>
          </div>
        </div>
      )}

      {/* Discovered Satellite Observations */}
      <div style={{ backgroundColor: '#fff', padding: '18px', borderRadius: '8px', border: '1px solid var(--border-light)' }}>
        <h3 style={{ fontSize: '15px', marginBottom: '10px' }}>Satellite Observations ({observations.length})</h3>
        <table style={{ width: '100%', borderCollapse: 'collapse', fontSize: '12.5px' }}>
          <thead>
            <tr style={{ borderBottom: '1px solid var(--border-light)', textAlign: 'left' }}>
              <th style={{ padding: '8px' }}>Scene ID</th>
              <th>Mission</th>
              <th>Acquisition</th>
              <th>Cloud %</th>
              <th>Status</th>
              <th>Action</th>
            </tr>
          </thead>
          <tbody>
            {observations.map((o) => (
              <tr key={o.id} style={{ borderBottom: '1px solid #f0f0f0' }}>
                <td style={{ padding: '8px' }}>{o.sceneId}</td>
                <td>{o.mission}</td>
                <td>{o.acquisitionDate}</td>
                <td>{o.cloudCoverPct ?? '-'}</td>
                <td><strong>{o.availabilityStatus}</strong></td>
                <td>
                  <button onClick={async () => { await apiClient.acquireSatelliteObservation(projectId, o.id); await loadAll(); }} style={{ padding: '4px 10px', fontSize: '11.5px' }}>
                    Acquire &amp; Process
                  </button>
                </td>
              </tr>
            ))}
          </tbody>
        </table>
      </div>
    </div>
  );
}
