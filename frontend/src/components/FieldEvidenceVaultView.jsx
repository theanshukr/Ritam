import React, { useState, useEffect, useCallback } from 'react';
import { apiClient } from '../api/client';
import { Camera, CheckCircle2, Eye, Plus, RefreshCw, Upload, XCircle } from 'lucide-react';

export default function FieldEvidenceVaultView({ selectedProject }) {
  const [inspections, setInspections] = useState([]);
  const [vaultItems, setVaultItems] = useState([]);
  const [selectedEvidence, setSelectedEvidence] = useState(null);
  const [validation, setValidation] = useState(null);
  const [visionResult, setVisionResult] = useState(null);

  const [filterType, setFilterType] = useState('');
  const [filterStatus, setFilterStatus] = useState('');

  const [newTitle, setNewTitle] = useState('Field Verification for Vegetation & Plantation');
  const [newPriority, setNewPriority] = useState('HIGH');
  const [uploadFile, setUploadFile] = useState(null);
  const [uploadLat, setUploadLat] = useState('28.72');
  const [uploadLng, setUploadLng] = useState('77.52');
  const [reviewComment, setReviewComment] = useState('');

  const [loading, setLoading] = useState(false);
  const [error, setError] = useState('');
  const [notice, setNotice] = useState('');

  const loadData = useCallback(async () => {
    if (!selectedProject?.id) return;
    setLoading(true);
    setError('');
    try {
      const [insList, evList] = await Promise.all([
        apiClient.listFieldInspections(selectedProject.id),
        apiClient.searchEvidenceVault(selectedProject.id, { evidenceType: filterType, verificationStatus: filterStatus }),
      ]);
      setInspections(insList || []);
      setVaultItems(evList || []);
      if (evList && evList.length > 0 && !selectedEvidence) {
        setSelectedEvidence(evList[0]);
      }
    } catch (err) {
      setError(err.message);
    } finally {
      setLoading(false);
    }
  }, [selectedProject?.id, filterType, filterStatus, selectedEvidence]);

  useEffect(() => {
    loadData();
  }, [loadData]);

  useEffect(() => {
    if (!selectedEvidence?.id) {
      setValidation(null);
      setVisionResult(null);
      return;
    }
    apiClient.getEvidenceVisionAnalysis(selectedEvidence.id).then(setVisionResult).catch(() => setVisionResult(null));
  }, [selectedEvidence?.id]);

  const handleCreateInspection = async (e) => {
    e.preventDefault();
    if (!selectedProject?.id) return;
    setError('');
    setNotice('');
    try {
      const created = await apiClient.createFieldInspection(selectedProject.id, {
        title: newTitle,
        priority: newPriority,
        targetLat: uploadLat ? Number(uploadLat) : null,
        targetLng: uploadLng ? Number(uploadLng) : null,
      });
      setNotice(`Inspection created (${created.status})`);
      await loadData();
    } catch (err) {
      setError(err.message);
    }
  };

  const handleUploadEvidence = async (e) => {
    e.preventDefault();
    if (!selectedProject?.id || !uploadFile) return;
    setLoading(true);
    setError('');
    setNotice('');
    try {
      const uploaded = await apiClient.uploadEvidenceFile(selectedProject.id, uploadFile, {
        evidenceType: 'FIELD_PHOTO',
        lat: uploadLat,
        lng: uploadLng,
      });
      const val = await apiClient.validateEvidenceRecord(uploaded.id);
      setValidation(val);
      setSelectedEvidence(uploaded);
      setNotice(`Evidence uploaded (SHA-256 verified · Validation: ${val.validationStatus})`);
      setUploadFile(null);
      await loadData();
    } catch (err) {
      setError(err.message);
    } finally {
      setLoading(false);
    }
  };

  const handleRunVision = async () => {
    if (!selectedEvidence?.id) return;
    setLoading(true);
    setError('');
    try {
      const res = await apiClient.runEvidenceVisionAnalysis(selectedEvidence.id);
      setVisionResult(res);
      setNotice(`Vision analysis complete (${res.detectorModelId} + ${res.segmenterModelId} · Apache-2.0)`);
    } catch (err) {
      setError(err.message);
    } finally {
      setLoading(false);
    }
  };

  const handleReviewEvidence = async (decision) => {
    if (!selectedEvidence?.id) return;
    setError('');
    try {
      const updated = await apiClient.authorityReviewEvidence(selectedEvidence.id, decision, reviewComment);
      setSelectedEvidence(updated);
      setNotice(`Evidence marked ${updated.verification_status || updated.verificationStatus}`);
      setReviewComment('');
      await loadData();
    } catch (err) {
      setError(err.message);
    }
  };

  if (!selectedProject) {
    return <div style={{ padding: '32px', color: 'var(--text-secondary)' }}>Select a project to access Phase 7 Field Verification &amp; Evidence Vault.</div>;
  }

  return (
    <div style={{ flex: 1, overflowY: 'auto', padding: '24px 32px', backgroundColor: 'var(--bg-canvas)' }}>
      <div style={{ display: 'flex', justifyContent: 'space-between', alignItems: 'center', marginBottom: '20px' }}>
        <div>
          <span className="editorial-kicker" style={{ color: 'var(--color-forest-bright)' }}>
            Phase 7 · Field Verification &amp; Evidence Vault
          </span>
          <h1 style={{ fontFamily: 'var(--font-display)', fontSize: '24px', margin: '4px 0', color: 'var(--text-primary)' }}>
            {selectedProject.name} — Field Inspections &amp; Vision Evidence Vault
          </h1>
          <p style={{ fontSize: '13px', color: 'var(--text-secondary)', margin: 0 }}>
            Ground-level inspection assignments, SHA-256 &amp; PostGIS boundary validation, Apache-2.0 RT-DETR + Meta SAM 2.1 analysis, and authority verification.
          </p>
        </div>
        <button onClick={loadData} disabled={loading} style={{ display: 'flex', alignItems: 'center', gap: '6px', padding: '8px 14px', borderRadius: '4px', border: '1px solid var(--border-light)', backgroundColor: '#fff', fontSize: '12px', fontWeight: 600, cursor: 'pointer' }}>
          <RefreshCw size={14} /> Refresh
        </button>
      </div>

      {error && <div style={{ padding: '12px 16px', marginBottom: '16px', borderRadius: '4px', backgroundColor: '#fef2f2', border: '1px solid #fecaca', color: '#991b1b', fontSize: '13px' }}>{error}</div>}
      {notice && <div style={{ padding: '12px 16px', marginBottom: '16px', borderRadius: '4px', backgroundColor: '#f0fdf4', border: '1px solid #bbf7d0', color: '#166534', fontSize: '13px' }}>{notice}</div>}

      <div style={{ display: 'grid', gridTemplateColumns: '380px 1fr', gap: '20px', alignItems: 'start' }}>
        {/* Left: Inspections + Upload */}
        <div style={{ display: 'flex', flexDirection: 'column', gap: '16px' }}>
          <form onSubmit={handleCreateInspection} style={{ backgroundColor: '#fff', border: '1px solid var(--border-light)', borderRadius: '8px', padding: '16px', fontSize: '12px' }}>
            <h3 style={{ margin: '0 0 10px 0', fontSize: '14px' }}>New Field Inspection</h3>
            <input value={newTitle} onChange={(e) => setNewTitle(e.target.value)} required style={{ width: '100%', padding: '7px', marginBottom: '8px', border: '1px solid var(--border-light)', borderRadius: '4px' }} />
            <div style={{ display: 'flex', gap: '8px', marginBottom: '8px' }}>
              <select value={newPriority} onChange={(e) => setNewPriority(e.target.value)} style={{ flex: 1, padding: '7px', border: '1px solid var(--border-light)', borderRadius: '4px' }}>
                <option value="HIGH">HIGH Priority</option>
                <option value="MEDIUM">MEDIUM Priority</option>
                <option value="LOW">LOW Priority</option>
              </select>
              <button type="submit" style={{ display: 'flex', alignItems: 'center', gap: '4px', padding: '7px 12px', backgroundColor: 'var(--color-forest)', color: '#fff', border: 'none', borderRadius: '4px', fontWeight: 600, cursor: 'pointer' }}>
                <Plus size={14} /> Create
              </button>
            </div>
            <div style={{ maxHeight: '140px', overflowY: 'auto', borderTop: '1px solid var(--border-light)', paddingTop: '8px' }}>
              {inspections.length === 0 ? <div style={{ color: 'var(--text-secondary)' }}>No inspections yet.</div> : inspections.map((ins) => (
                <div key={ins.id} style={{ padding: '6px 0', borderBottom: '1px solid var(--border-light)' }}>
                  <div style={{ fontWeight: 700 }}>{ins.title}</div>
                  <div style={{ color: 'var(--text-secondary)', fontSize: '11px' }}>{ins.priority} · {ins.status}</div>
                </div>
              ))}
            </div>
          </form>

          <form onSubmit={handleUploadEvidence} style={{ backgroundColor: '#fff', border: '1px solid var(--border-light)', borderRadius: '8px', padding: '16px', fontSize: '12px' }}>
            <h3 style={{ margin: '0 0 10px 0', fontSize: '14px' }}>Upload Ground Evidence</h3>
            <input type="file" onChange={(e) => setUploadFile(e.target.files?.[0] || null)} required style={{ marginBottom: '8px', width: '100%' }} />
            <div style={{ display: 'grid', gridTemplateColumns: '1fr 1fr', gap: '8px', marginBottom: '8px' }}>
              <input placeholder="Latitude" value={uploadLat} onChange={(e) => setUploadLat(e.target.value)} style={{ padding: '6px', border: '1px solid var(--border-light)', borderRadius: '4px' }} />
              <input placeholder="Longitude" value={uploadLng} onChange={(e) => setUploadLng(e.target.value)} style={{ padding: '6px', border: '1px solid var(--border-light)', borderRadius: '4px' }} />
            </div>
            <button type="submit" disabled={loading || !uploadFile} style={{ width: '100%', display: 'flex', alignItems: 'center', justifyContent: 'center', gap: '6px', padding: '8px', backgroundColor: 'var(--color-forest)', color: '#fff', border: 'none', borderRadius: '4px', fontWeight: 600, cursor: 'pointer' }}>
              <Upload size={14} /> Upload &amp; Validate Evidence
            </button>
          </form>
        </div>

        {/* Right: Evidence Vault + Vision + Review */}
        <div style={{ display: 'flex', flexDirection: 'column', gap: '16px' }}>
          <div style={{ backgroundColor: '#fff', border: '1px solid var(--border-light)', borderRadius: '8px', padding: '16px' }}>
            <div style={{ display: 'flex', justifyContent: 'space-between', alignItems: 'center', marginBottom: '12px' }}>
              <h3 style={{ margin: 0, fontSize: '15px' }}>Evidence Vault ({vaultItems.length})</h3>
              <div style={{ display: 'flex', gap: '8px', fontSize: '12px' }}>
                <select value={filterType} onChange={(e) => setFilterType(e.target.value)} style={{ padding: '5px 8px', border: '1px solid var(--border-light)', borderRadius: '4px' }}>
                  <option value="">All Types</option>
                  <option value="FIELD_PHOTO">FIELD_PHOTO</option>
                  <option value="FIELD_SURVEY">FIELD_SURVEY</option>
                  <option value="DOCUMENT">DOCUMENT</option>
                </select>
                <select value={filterStatus} onChange={(e) => setFilterStatus(e.target.value)} style={{ padding: '5px 8px', border: '1px solid var(--border-light)', borderRadius: '4px' }}>
                  <option value="">All Statuses</option>
                  <option value="UPLOADED">UPLOADED</option>
                  <option value="PENDING_REVIEW">PENDING_REVIEW</option>
                  <option value="VERIFIED">VERIFIED</option>
                  <option value="REJECTED">REJECTED</option>
                </select>
              </div>
            </div>
            {vaultItems.length === 0 ? (
              <div style={{ fontSize: '12px', color: 'var(--text-secondary)' }}>No evidence records match the current filters.</div>
            ) : (
              <div style={{ display: 'grid', gridTemplateColumns: 'repeat(auto-fill, minmax(220px, 1fr))', gap: '10px' }}>
                {vaultItems.map((ev) => (
                  <button
                    key={ev.id}
                    onClick={() => setSelectedEvidence(ev)}
                    style={{
                      textAlign: 'left', padding: '10px', borderRadius: '6px', cursor: 'pointer', fontSize: '12px',
                      border: selectedEvidence?.id === ev.id ? '1.5px solid var(--color-forest)' : '1px solid var(--border-light)',
                      backgroundColor: selectedEvidence?.id === ev.id ? 'var(--color-sage-bg)' : '#fff'
                    }}
                  >
                    <div style={{ fontWeight: 700, overflow: 'hidden', textOverflow: 'ellipsis', whiteSpace: 'nowrap' }}>{ev.file_name || ev.fileName || 'Evidence'}</div>
                    <div style={{ fontSize: '11px', color: 'var(--text-secondary)', marginTop: '3px' }}>{ev.evidence_type || ev.evidenceType} · {ev.verification_status || ev.verificationStatus}</div>
                  </button>
                ))}
              </div>
            )}
          </div>

          {selectedEvidence && (
            <div style={{ backgroundColor: '#fff', border: '1px solid var(--border-light)', borderRadius: '8px', padding: '16px', fontSize: '12px' }}>
              <div style={{ display: 'flex', justifyContent: 'space-between', alignItems: 'center', marginBottom: '10px' }}>
                <h4 style={{ margin: 0, fontSize: '14px' }}>Evidence Inspection, Vision Analysis &amp; Authority Review</h4>
                <button onClick={handleRunVision} disabled={loading} style={{ display: 'flex', alignItems: 'center', gap: '5px', padding: '6px 12px', backgroundColor: '#1e40af', color: '#fff', border: 'none', borderRadius: '4px', fontWeight: 600, cursor: 'pointer' }}>
                  <Camera size={14} /> Run RT-DETR + SAM 2.1 Vision
                </button>
              </div>
              <div style={{ display: 'grid', gridTemplateColumns: '1fr 1fr', gap: '10px', marginBottom: '12px' }}>
                <div><strong>File:</strong> {selectedEvidence.file_name || selectedEvidence.fileName}</div>
                <div><strong>Status:</strong> {selectedEvidence.verification_status || selectedEvidence.verificationStatus}</div>
                <div><strong>SHA-256:</strong> {(selectedEvidence.file_hash_sha256 || selectedEvidence.fileHashSha256)?.slice(0, 16)}...</div>
                <div><strong>Storage Key:</strong> {selectedEvidence.object_key || selectedEvidence.objectKey}</div>
              </div>

              {validation && (
                <div style={{ padding: '10px', backgroundColor: '#f8fafc', border: '1px solid var(--border-light)', borderRadius: '6px', marginBottom: '12px' }}>
                  <strong>Validation:</strong> {validation.validationStatus} · SHA-256 OK: {String(validation.sha256Verified)} · Within Boundary: {String(validation.withinApprovedBoundary)}
                  {validation.warningsJson?.length > 0 && (
                    <div style={{ color: '#b45309', marginTop: '4px' }}>Warnings: {validation.warningsJson.join('; ')}</div>
                  )}
                </div>
              )}

              {visionResult && (
                <div style={{ padding: '10px', backgroundColor: '#eff6ff', border: '1px solid #bfdbfe', borderRadius: '6px', marginBottom: '12px' }}>
                  <div style={{ fontWeight: 700, display: 'flex', alignItems: 'center', gap: '6px' }}>
                    <Eye size={14} /> {visionResult.detectorModelId} ({visionResult.detectorLicense}) + {visionResult.segmenterModelId} ({visionResult.segmenterLicense})
                  </div>
                  <div style={{ marginTop: '4px' }}>{visionResult.aiSummary}</div>
                  <div style={{ fontSize: '11px', color: '#1e3a8a', marginTop: '4px' }}>{visionResult.scientificDisclaimer}</div>
                </div>
              )}

              <div style={{ display: 'flex', gap: '8px', alignItems: 'center' }}>
                <input value={reviewComment} onChange={(e) => setReviewComment(e.target.value)} placeholder="Authority verification notes..." style={{ flex: 1, padding: '8px', border: '1px solid var(--border-light)', borderRadius: '4px' }} />
                <button onClick={() => handleReviewEvidence('VERIFIED')} style={{ display: 'flex', alignItems: 'center', gap: '4px', padding: '8px 12px', backgroundColor: '#15803d', color: '#fff', border: 'none', borderRadius: '4px', fontWeight: 600, cursor: 'pointer' }}>
                  <CheckCircle2 size={14} /> Verify
                </button>
                <button onClick={() => handleReviewEvidence('REJECTED')} style={{ display: 'flex', alignItems: 'center', gap: '4px', padding: '8px 12px', backgroundColor: '#b91c1c', color: '#fff', border: 'none', borderRadius: '4px', fontWeight: 600, cursor: 'pointer' }}>
                  <XCircle size={14} /> Reject
                </button>
              </div>
            </div>
          )}
        </div>
      </div>
    </div>
  );
}
