import React, { useState, useEffect, useCallback } from 'react';
import { apiClient } from '../api/client';
import { CheckCircle2, Play, RefreshCw, ShieldAlert, Trees, Upload, XCircle } from 'lucide-react';

export default function TreeVerificationView({ selectedProject }) {
  const [datasets, setDatasets] = useState([]);
  const [runs, setRuns] = useState([]);
  const [matches, setMatches] = useState([]);
  const [anomalies, setAnomalies] = useState([]);
  const [comparison, setComparison] = useState(null);

  const [datasetType, setDatasetType] = useState('HISTORICAL_BASELINE');
  const [captureDate, setCaptureDate] = useState('2025-10-15');
  const [sourceProvider, setSourceProvider] = useState('UAV_ORTHOMOSAIC');
  const [uploadFile, setUploadFile] = useState(null);

  const [histRunId, setHistRunId] = useState('');
  const [currRunId, setCurrRunId] = useState('');
  const [reviewComment, setReviewComment] = useState('');

  const [loading, setLoading] = useState(false);
  const [error, setError] = useState('');
  const [notice, setNotice] = useState('');

  const loadData = useCallback(async () => {
    if (!selectedProject?.id) return;
    setLoading(true);
    setError('');
    try {
      const [ds, rn, mt, an] = await Promise.all([
        apiClient.listDetectree2Datasets(selectedProject.id),
        apiClient.listDetectree2Runs(selectedProject.id),
        apiClient.listDetectree2Matches(selectedProject.id),
        apiClient.listDetectree2Anomalies(selectedProject.id),
      ]);
      setDatasets(ds || []);
      setRuns(rn || []);
      setMatches(mt || []);
      setAnomalies(an || []);
      if (rn && rn.length >= 2) {
        setCurrRunId((prev) => prev || rn[0].id);
        setHistRunId((prev) => prev || rn[1].id);
      }
    } catch (err) {
      setError(err.message);
    } finally {
      setLoading(false);
    }
  }, [selectedProject?.id]);

  useEffect(() => {
    loadData();
  }, [loadData]);

  const handleUpload = async (e) => {
    e.preventDefault();
    if (!selectedProject?.id || !uploadFile) return;
    setLoading(true);
    setError('');
    setNotice('');
    try {
      const saved = await apiClient.uploadDetectree2Dataset(selectedProject.id, uploadFile, {
        datasetType,
        captureDate,
        sourceProvider,
      });
      setNotice(`Uploaded ${saved.datasetType} (${saved.imageryQualityStatus} · routing: ${saved.routingTarget})`);
      setUploadFile(null);
      await loadData();
    } catch (err) {
      setError(err.message);
    } finally {
      setLoading(false);
    }
  };

  const handleRunDetection = async (datasetId) => {
    if (!selectedProject?.id) return;
    setLoading(true);
    setError('');
    try {
      const run = await apiClient.runDetectree2Detection(selectedProject.id, datasetId);
      setNotice(`Detectree2 run finished (${run.runStatus} · ${run.detectionCount} detected_tree_crown(s))`);
      await loadData();
    } catch (err) {
      setError(err.message);
    } finally {
      setLoading(false);
    }
  };

  const handleCompare = async () => {
    if (!selectedProject?.id || !histRunId || !currRunId) return;
    setLoading(true);
    setError('');
    try {
      const cmp = await apiClient.compareDetectree2Runs(selectedProject.id, {
        historicalRunId: histRunId,
        currentRunId: currRunId,
      });
      setComparison(cmp);
      setNotice('Temporal crown comparison completed (detection-derived estimates require review).');
      await loadData();
    } catch (err) {
      setError(err.message);
    } finally {
      setLoading(false);
    }
  };

  const handleReview = async (anomalyId, newStatus) => {
    if (!selectedProject?.id) return;
    setError('');
    try {
      await apiClient.reviewDetectree2Anomaly(selectedProject.id, anomalyId, {
        newStatus,
        comments: reviewComment,
        requestFieldInspection: newStatus === 'FIELD_VERIFICATION_REQUIRED',
      });
      setNotice(`Anomaly updated to ${newStatus}`);
      setReviewComment('');
      await loadData();
    } catch (err) {
      setError(err.message);
    }
  };

  if (!selectedProject) {
    return <div style={{ padding: '32px', color: 'var(--text-secondary)' }}>Select a project to access Detectree2 Tree Verification.</div>;
  }

  const histDs = datasets.find((d) => d.datasetType === 'HISTORICAL_BASELINE');
  const postDs = datasets.find((d) => d.datasetType === 'POST_COMPLETION');
  const sum = comparison?.summary;

  return (
    <div style={{ flex: 1, overflowY: 'auto', padding: '24px 32px', backgroundColor: 'var(--bg-canvas)' }}>
      <div style={{ display: 'flex', justifyContent: 'space-between', alignItems: 'center', marginBottom: '18px' }}>
        <div>
          <span className="editorial-kicker" style={{ color: 'var(--color-forest-bright)' }}>
            Detectree2 · Before &amp; After Tree Crown Verification
          </span>
          <h1 style={{ fontFamily: 'var(--font-display)', fontSize: '24px', margin: '4px 0', color: 'var(--text-primary)' }}>
            {selectedProject.name} — Individual Crown Detection &amp; Temporal Comparison
          </h1>
          <p style={{ fontSize: '13px', color: 'var(--text-secondary)', margin: 0 }}>
            High-resolution aerial/UAV crown detection, 1-to-1 spatial matching, spatial anomaly clustering, and mandatory human verification.
          </p>
        </div>
        <button onClick={loadData} disabled={loading} style={{ display: 'flex', alignItems: 'center', gap: '6px', padding: '8px 14px', borderRadius: '4px', border: '1px solid var(--border-light)', backgroundColor: '#fff', fontSize: '12px', fontWeight: 600, cursor: 'pointer' }}>
          <RefreshCw size={14} /> Refresh
        </button>
      </div>

      {error && <div style={{ padding: '12px 16px', marginBottom: '14px', borderRadius: '4px', backgroundColor: '#fef2f2', border: '1px solid #fecaca', color: '#991b1b', fontSize: '13px' }}>{error}</div>}
      {notice && <div style={{ padding: '12px 16px', marginBottom: '14px', borderRadius: '4px', backgroundColor: '#f0fdf4', border: '1px solid #bbf7d0', color: '#166534', fontSize: '13px' }}>{notice}</div>}

      {/* A. Overview KPIs */}
      <div style={{ display: 'grid', gridTemplateColumns: 'repeat(6, 1fr)', gap: '12px', marginBottom: '18px' }}>
        {[
          { label: 'Baseline Imagery', value: histDs ? histDs.imageryQualityStatus : 'MISSING' },
          { label: 'Post-Completion', value: postDs ? postDs.imageryQualityStatus : 'MISSING' },
          { label: 'Historical Crowns (AI)', value: sum?.historical_detected_crown_count ?? '—' },
          { label: 'Current Crowns (AI)', value: sum?.post_completion_detected_crown_count ?? '—' },
          { label: 'Persistent Matches', value: matches.length },
          { label: 'Pending Anomalies', value: anomalies.filter((a) => a.verificationStatus === 'PENDING_REVIEW').length },
        ].map((c) => (
          <div key={c.label} style={{ backgroundColor: '#fff', border: '1px solid var(--border-light)', borderRadius: '8px', padding: '12px' }}>
            <div style={{ fontSize: '10px', fontWeight: 700, color: 'var(--text-secondary)', textTransform: 'uppercase' }}>{c.label}</div>
            <div style={{ fontSize: '15px', fontWeight: 700, marginTop: '4px' }}>{c.value}</div>
          </div>
        ))}
      </div>

      {/* B. Dataset Upload & Detection Runs */}
      <div style={{ display: 'grid', gridTemplateColumns: '380px 1fr', gap: '18px', marginBottom: '18px' }}>
        <form onSubmit={handleUpload} style={{ backgroundColor: '#fff', border: '1px solid var(--border-light)', borderRadius: '8px', padding: '16px', fontSize: '12px' }}>
          <h3 style={{ margin: '0 0 10px 0', fontSize: '14px', display: 'flex', alignItems: 'center', gap: '6px' }}>
            <Trees size={15} /> Upload High-Res Imagery (GeoTIFF)
          </h3>
          <select value={datasetType} onChange={(e) => setDatasetType(e.target.value)} style={{ width: '100%', padding: '7px', marginBottom: '8px', border: '1px solid var(--border-light)', borderRadius: '4px' }}>
            <option value="HISTORICAL_BASELINE">HISTORICAL_BASELINE (Before)</option>
            <option value="POST_COMPLETION">POST_COMPLETION (After)</option>
          </select>
          <div style={{ display: 'grid', gridTemplateColumns: '1fr 1fr', gap: '8px', marginBottom: '8px' }}>
            <input type="date" value={captureDate} onChange={(e) => setCaptureDate(e.target.value)} required style={{ padding: '6px', border: '1px solid var(--border-light)', borderRadius: '4px' }} />
            <input value={sourceProvider} onChange={(e) => setSourceProvider(e.target.value)} placeholder="Source Provider" style={{ padding: '6px', border: '1px solid var(--border-light)', borderRadius: '4px' }} />
          </div>
          <input type="file" accept=".tif,.tiff" onChange={(e) => setUploadFile(e.target.files?.[0] || null)} required style={{ width: '100%', marginBottom: '10px' }} />
          <button type="submit" disabled={loading || !uploadFile} style={{ width: '100%', display: 'flex', alignItems: 'center', justifyContent: 'center', gap: '6px', padding: '8px', backgroundColor: 'var(--color-forest)', color: '#fff', border: 'none', borderRadius: '4px', fontWeight: 600, cursor: 'pointer' }}>
            <Upload size={14} /> Upload &amp; Check Eligibility
          </button>
        </form>

        <div style={{ backgroundColor: '#fff', border: '1px solid var(--border-light)', borderRadius: '8px', padding: '16px', fontSize: '12px' }}>
          <div style={{ display: 'flex', justifyContent: 'space-between', alignItems: 'center', marginBottom: '10px' }}>
            <h3 style={{ margin: 0, fontSize: '14px' }}>Imagery Datasets ({datasets.length}) &amp; Temporal Run Comparison</h3>
            {runs.length >= 2 && (
              <div style={{ display: 'flex', gap: '6px', alignItems: 'center' }}>
                <select value={histRunId} onChange={(e) => setHistRunId(e.target.value)} style={{ padding: '4px', border: '1px solid var(--border-light)', borderRadius: '4px' }}>
                  {runs.map((r) => <option key={r.id} value={r.id}>Hist: {r.detectionCount} crowns ({r.runStatus})</option>)}
                </select>
                <select value={currRunId} onChange={(e) => setCurrRunId(e.target.value)} style={{ padding: '4px', border: '1px solid var(--border-light)', borderRadius: '4px' }}>
                  {runs.map((r) => <option key={r.id} value={r.id}>Post: {r.detectionCount} crowns ({r.runStatus})</option>)}
                </select>
                <button onClick={handleCompare} style={{ padding: '5px 10px', backgroundColor: '#1e40af', color: '#fff', border: 'none', borderRadius: '4px', fontWeight: 600, cursor: 'pointer' }}>
                  Compare Runs
                </button>
              </div>
            )}
          </div>
          {datasets.length === 0 ? (
            <div style={{ color: 'var(--text-secondary)' }}>No Detectree2 datasets uploaded yet.</div>
          ) : (
            <div style={{ display: 'flex', flexDirection: 'column', gap: '8px' }}>
              {datasets.map((ds) => (
                <div key={ds.id} style={{ display: 'flex', justifyContent: 'space-between', alignItems: 'center', padding: '8px 10px', border: '1px solid var(--border-light)', borderRadius: '6px' }}>
                  <div>
                    <strong>{ds.datasetType}</strong> · {ds.originalFilename} ({ds.captureDate})
                    <div style={{ fontSize: '11px', color: 'var(--text-secondary)' }}>
                      GSD: {ds.imageGsdM ?? '—'} m/px · CRS: {ds.crs || '—'} · Status: <strong>{ds.imageryQualityStatus}</strong> · Route: {ds.routingTarget}
                    </div>
                  </div>
                  {ds.imageryQualityStatus === 'ELIGIBLE' && (
                    <button onClick={() => handleRunDetection(ds.id)} style={{ display: 'flex', alignItems: 'center', gap: '4px', padding: '6px 10px', backgroundColor: 'var(--color-forest)', color: '#fff', border: 'none', borderRadius: '4px', fontSize: '11px', fontWeight: 600, cursor: 'pointer' }}>
                      <Play size={12} /> Run Detectree2
                    </button>
                  )}
                </div>
              ))}
            </div>
          )}
        </div>
      </div>

      {/* C & D. Spatial Anomalies & Human Review Queue */}
      <div style={{ backgroundColor: '#fff', border: '1px solid var(--border-light)', borderRadius: '8px', padding: '16px', fontSize: '12px' }}>
        <div style={{ display: 'flex', justifyContent: 'space-between', alignItems: 'center', marginBottom: '10px' }}>
          <h3 style={{ margin: 0, fontSize: '14px', display: 'flex', alignItems: 'center', gap: '6px' }}>
            <ShieldAlert size={15} /> Spatial Anomalies &amp; Human Verification Queue ({anomalies.length})
          </h3>
          <input value={reviewComment} onChange={(e) => setReviewComment(e.target.value)} placeholder="Reviewer comments..." style={{ width: '280px', padding: '6px 8px', border: '1px solid var(--border-light)', borderRadius: '4px' }} />
        </div>
        {anomalies.length === 0 ? (
          <div style={{ color: 'var(--text-secondary)' }}>No temporal anomalies recorded yet.</div>
        ) : (
          <div style={{ display: 'flex', flexDirection: 'column', gap: '8px' }}>
            {anomalies.map((an) => (
              <div key={an.id} style={{ display: 'flex', justifyContent: 'space-between', alignItems: 'center', padding: '10px', border: '1px solid var(--border-light)', borderRadius: '6px' }}>
                <div>
                  <strong>{an.anomalyType}</strong> · Severity: {an.severity} · Affected: {an.affectedCount} · Status: <strong>{an.verificationStatus}</strong>
                </div>
                <div style={{ display: 'flex', gap: '6px' }}>
                  <button onClick={() => handleReview(an.id, 'CONFIRMED_LOSS')} style={{ display: 'flex', alignItems: 'center', gap: '3px', padding: '5px 8px', backgroundColor: '#b91c1c', color: '#fff', border: 'none', borderRadius: '4px', cursor: 'pointer' }}>
                    <CheckCircle2 size={12} /> Confirm Loss
                  </button>
                  <button onClick={() => handleReview(an.id, 'FIELD_VERIFICATION_REQUIRED')} style={{ padding: '5px 8px', backgroundColor: '#b45309', color: '#fff', border: 'none', borderRadius: '4px', cursor: 'pointer' }}>
                    Request Field Check
                  </button>
                  <button onClick={() => handleReview(an.id, 'FALSE_POSITIVE')} style={{ display: 'flex', alignItems: 'center', gap: '3px', padding: '5px 8px', backgroundColor: '#4b5563', color: '#fff', border: 'none', borderRadius: '4px', cursor: 'pointer' }}>
                    <XCircle size={12} /> False Positive
                  </button>
                </div>
              </div>
            ))}
          </div>
        )}
      </div>
    </div>
  );
}
