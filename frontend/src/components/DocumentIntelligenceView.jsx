import React, { useState, useEffect } from 'react';
import { Upload, FileText, CheckCircle, XCircle, MapPin, ShieldCheck, RefreshCw } from 'lucide-react';
import { apiClient } from '../api/client';

export default function DocumentIntelligenceView({ selectedProject }) {
  const [documents, setDocuments] = useState([]);
  const [selectedDocId, setSelectedDocId] = useState(null);
  const [activeSection, setActiveSection] = useState('document');
  const [category, setCategory] = useState('ENVIRONMENTAL_CLEARANCE');
  const [uploading, setUploading] = useState(false);
  const [statusMsg, setStatusMsg] = useState('');

  const [docStatus, setDocStatus] = useState(null);
  const [pages, setPages] = useState([]);
  const [activePage, setActivePage] = useState(1);
  const [bundle, setBundle] = useState(null);
  const [projForm, setProjForm] = useState({});
  const [coordinates, setCoordinates] = useState([]);
  const [obligations, setObligations] = useState([]);
  const [boundaryJsonText, setBoundaryJsonText] = useState('');

  const loadDocuments = async () => {
    const list = await apiClient.getDocuments();
    if (Array.isArray(list)) {
      setDocuments(list);
      if (!selectedDocId && list.length > 0) {
        setSelectedDocId(list[0].id);
      }
    }
  };

  useEffect(() => {
    loadDocuments();
  }, []);

  const loadDocDetails = async (docId) => {
    if (!docId) return;
    try {
      const [st, ext, pg, coords, obs] = await Promise.all([
        apiClient.getDocumentStatus(docId),
        apiClient.getDocumentExtraction(docId),
        apiClient.getDocumentPages(docId),
        apiClient.getDocumentCoordinates(docId),
        apiClient.getDocumentObligations(docId),
      ]);
      setDocStatus(st);
      setBundle(ext);
      setProjForm(ext?.projectInformation || {});
      setPages(pg || []);
      setCoordinates(coords || []);
      setObligations(obs || []);
    } catch (err) {
      setStatusMsg(err.message);
    }
  };

  useEffect(() => {
    if (selectedDocId) loadDocDetails(selectedDocId);
  }, [selectedDocId]);

  const handleUpload = async (e) => {
    const file = e.target.files?.[0];
    if (!file) return;
    setUploading(true);
    setStatusMsg('');
    try {
      const res = await apiClient.uploadDocument(selectedProject?.id || null, category, file);
      setStatusMsg(`Uploaded ${res.original_filename} (${res.processing_status})`);
      await loadDocuments();
      setSelectedDocId(res.document_id);
    } catch (err) {
      setStatusMsg(`Upload error: ${err.message}`);
    } finally {
      setUploading(false);
    }
  };

  const handleProcessNow = async () => {
    if (!selectedDocId) return;
    setStatusMsg('Running PDFBox + PaddleOCR + Qwen pipeline...');
    try {
      await apiClient.processDocument(selectedDocId);
      await loadDocDetails(selectedDocId);
      setStatusMsg('Processing completed.');
    } catch (err) {
      setStatusMsg(err.message);
    }
  };

  const handleSaveProjectInfo = async () => {
    if (!selectedDocId) return;
    try {
      await apiClient.updateDocumentExtraction(selectedDocId, {
        project_name: projForm.projectName || projForm.project_name,
        developer: projForm.developer,
        tender_holder: projForm.tenderHolder || projForm.tender_holder,
        contractor: projForm.contractor,
        project_type: projForm.projectType || projForm.project_type,
        state: projForm.state,
        district: projForm.district,
        village: projForm.village,
        project_area: projForm.projectArea ? Number(projForm.projectArea) : null,
      });
      setStatusMsg('Project information updated.');
      await loadDocDetails(selectedDocId);
    } catch (err) {
      setStatusMsg(err.message);
    }
  };

  const handleApproveGeo = async () => {
    if (!selectedDocId) return;
    try {
      const geojson = boundaryJsonText.trim() ? JSON.parse(boundaryJsonText) : null;
      await apiClient.approveDocument(selectedDocId, {
        decision: 'GEOMETRY_CONFIRMED',
        notes: 'Geometry confirmed via Human Review',
        geojson_boundary: geojson,
      });
      setStatusMsg('Document & geometry approved.');
      await loadDocDetails(selectedDocId);
    } catch (err) {
      setStatusMsg(`Approval error: ${err.message}`);
    }
  };

  const currentPageData = pages.find((p) => p.pageNumber === activePage || p.page_number === activePage);
  const contradictions = bundle?.extraction?.contradictionsJson || [];
  const missingInfo = bundle?.extraction?.missingInformationJson || [];

  return (
    <div style={{ padding: '28px 40px', height: '100%', overflowY: 'auto', backgroundColor: 'var(--bg-canvas)' }}>
      <div style={{ display: 'flex', justifyContent: 'space-between', alignItems: 'center', marginBottom: '20px' }}>
        <div>
          <span className="editorial-kicker" style={{ color: 'var(--color-forest-bright)' }}>
            PHASE 1 · TRACEABLE AI DOCUMENT INTELLIGENCE
          </span>
          <h1 style={{ fontSize: '26px', marginTop: '4px' }}>Environmental Document Review &amp; Approval</h1>
        </div>
        <div style={{ display: 'flex', gap: '10px', alignItems: 'center' }}>
          <select value={category} onChange={(e) => setCategory(e.target.value)} style={{ padding: '8px 12px', borderRadius: '6px', border: '1px solid var(--border-light)' }}>
            <option value="ENVIRONMENTAL_CLEARANCE">Environmental Clearance (EC)</option>
            <option value="EIA">EIA Report</option>
            <option value="EMP">EMP</option>
            <option value="DPR">DPR</option>
            <option value="FOREST_CLEARANCE">Forest Clearance</option>
            <option value="GEOJSON">GeoJSON</option>
            <option value="KML_KMZ">KML / KMZ</option>
          </select>
          <label className="btn-editorial-primary" style={{ cursor: 'pointer', display: 'inline-flex', alignItems: 'center', gap: '6px', padding: '9px 16px' }}>
            <Upload size={14} />
            <span>{uploading ? 'Uploading...' : 'Upload Document'}</span>
            <input type="file" accept=".pdf,.kml,.kmz,.geojson,.json,.png,.jpg,.jpeg" onChange={handleUpload} style={{ display: 'none' }} />
          </label>
        </div>
      </div>

      {statusMsg && (
        <div style={{ padding: '10px 14px', backgroundColor: '#eef5f0', border: '1px solid var(--color-forest)', borderRadius: '6px', marginBottom: '16px', fontSize: '13px' }}>
          {statusMsg}
        </div>
      )}

      {/* Document Selector + 5 Section Tabs */}
      <div style={{ display: 'flex', gap: '12px', alignItems: 'center', marginBottom: '18px', flexWrap: 'wrap' }}>
        <select
          value={selectedDocId || ''}
          onChange={(e) => setSelectedDocId(e.target.value)}
          style={{ padding: '8px 12px', minWidth: '280px', borderRadius: '6px', border: '1px solid var(--border-light)' }}
        >
          {documents.length === 0 && <option value="">No documents uploaded yet</option>}
          {documents.map((d) => (
            <option key={d.id} value={d.id}>
              {d.originalFilename || d.original_filename} ({d.processingStatus || d.processing_status})
            </option>
          ))}
        </select>

        {selectedDocId && (
          <button onClick={handleProcessNow} className="btn-editorial-secondary" style={{ display: 'inline-flex', alignItems: 'center', gap: '6px', padding: '8px 14px' }}>
            <RefreshCw size={13} /> Run / Reprocess AI Pipeline
          </button>
        )}

        <div style={{ display: 'flex', gap: '6px', marginLeft: 'auto' }}>
          {[
            ['document', '1. Original Document'],
            ['project', '2. Project Info'],
            ['geography', '3. Geography'],
            ['obligations', '4. Obligations'],
            ['approval', '5. Final Approval'],
          ].map(([key, label]) => (
            <button
              key={key}
              onClick={() => setActiveSection(key)}
              style={{
                padding: '8px 14px',
                borderRadius: '6px',
                border: '1px solid var(--border-light)',
                backgroundColor: activeSection === key ? 'var(--color-forest)' : '#fff',
                color: activeSection === key ? '#fff' : 'var(--text-primary)',
                fontSize: '12px',
                fontWeight: 600,
                cursor: 'pointer',
              }}
            >
              {label}
            </button>
          ))}
        </div>
      </div>

      {/* SECTION 1: ORIGINAL DOCUMENT */}
      {activeSection === 'document' && (
        <div style={{ backgroundColor: '#fff', padding: '20px', borderRadius: '8px', border: '1px solid var(--border-light)' }}>
          <div style={{ display: 'flex', justifyContent: 'space-between', marginBottom: '12px' }}>
            <strong>Processing Status: {docStatus?.processing_status || 'N/A'} (Pages: {docStatus?.page_count || 0})</strong>
            {selectedDocId && (
              <a href={apiClient.getDocumentDownloadUrl(selectedDocId)} target="_blank" rel="noreferrer" style={{ color: 'var(--color-forest)', fontWeight: 600, fontSize: '13px' }}>
                <FileText size={14} style={{ verticalAlign: 'middle' }} /> Open Original File
              </a>
            )}
          </div>
          <div style={{ display: 'flex', gap: '8px', marginBottom: '12px', flexWrap: 'wrap' }}>
            {pages.map((p) => {
              const pNum = p.pageNumber || p.page_number;
              return (
                <button key={pNum} onClick={() => setActivePage(pNum)} style={{ padding: '4px 10px', borderRadius: '4px', border: '1px solid var(--border-light)', backgroundColor: activePage === pNum ? 'var(--color-sage-pale)' : '#fff' }}>
                  Page {pNum} ({p.extractionMethod || p.extraction_method})
                </button>
              );
            })}
          </div>
          <pre style={{ backgroundColor: '#f8faf9', padding: '14px', borderRadius: '6px', maxHeight: '340px', overflowY: 'auto', whiteSpace: 'pre-wrap', fontSize: '12.5px' }}>
            {currentPageData ? (currentPageData.normalizedText || currentPageData.rawText || '(Empty page)') : 'Select or process a document to inspect extracted page text.'}
          </pre>
        </div>
      )}

      {/* SECTION 2: PROJECT INFORMATION */}
      {activeSection === 'project' && (
        <div style={{ backgroundColor: '#fff', padding: '20px', borderRadius: '8px', border: '1px solid var(--border-light)', display: 'grid', gridTemplateColumns: '1fr 1fr', gap: '14px' }}>
          {[
            ['projectName', 'Project Name'],
            ['developer', 'Developer'],
            ['tenderHolder', 'Tender Holder'],
            ['contractor', 'Contractor'],
            ['projectType', 'Project Type'],
            ['state', 'State'],
            ['district', 'District'],
            ['village', 'Village'],
            ['projectArea', 'Project Area'],
          ].map(([key, label]) => (
            <div key={key}>
              <label style={{ fontSize: '11px', fontWeight: 700, color: 'var(--text-muted)', display: 'block', marginBottom: '4px' }}>{label}</label>
              <input
                type="text"
                value={projForm[key] ?? ''}
                onChange={(e) => setProjForm({ ...projForm, [key]: e.target.value })}
                style={{ width: '100%', padding: '8px 10px', borderRadius: '4px', border: '1px solid var(--border-light)' }}
              />
            </div>
          ))}
          <div style={{ gridColumn: '1 / -1' }}>
            <button onClick={handleSaveProjectInfo} className="btn-editorial-primary" style={{ padding: '9px 18px' }}>
              Save Project Information Edits
            </button>
          </div>
        </div>
      )}

      {/* SECTION 3: GEOGRAPHICAL REVIEW */}
      {activeSection === 'geography' && (
        <div style={{ backgroundColor: '#fff', padding: '20px', borderRadius: '8px', border: '1px solid var(--border-light)' }}>
          <h3 style={{ fontSize: '15px', marginBottom: '10px' }}><MapPin size={15} /> Candidate Coordinates ({coordinates.length})</h3>
          {bundle?.geometryReview?.validation_warnings?.length > 0 && (
            <div style={{ padding: '10px', backgroundColor: '#fff8e6', border: '1px solid #e6c255', borderRadius: '6px', marginBottom: '12px', fontSize: '12.5px' }}>
              <strong>Geometry Warnings:</strong> {bundle.geometryReview.validation_warnings.join(' | ')}
            </div>
          )}
          <table style={{ width: '100%', borderCollapse: 'collapse', fontSize: '12.5px', marginBottom: '16px' }}>
            <thead>
              <tr style={{ borderBottom: '1px solid var(--border-light)', textAlign: 'left' }}>
                <th style={{ padding: '8px' }}>Raw</th>
                <th>Lat / Lng</th>
                <th>Classification</th>
                <th>CRS</th>
                <th>Page</th>
                <th>Status</th>
                <th>Action</th>
              </tr>
            </thead>
            <tbody>
              {coordinates.map((c) => (
                <tr key={c.id} style={{ borderBottom: '1px solid #f0f0f0' }}>
                  <td style={{ padding: '8px' }}>{c.raw_coordinate_text}</td>
                  <td>{c.latitude}, {c.longitude}</td>
                  <td>{c.classification}</td>
                  <td>{c.source_crs || 'AMBIGUOUS'}</td>
                  <td>{c.source_page}</td>
                  <td>{c.review_status}</td>
                  <td>
                    <button onClick={async () => { await apiClient.approveCoordinate(c.id); await loadDocDetails(selectedDocId); }} style={{ padding: '4px 8px', fontSize: '11px' }}>
                      Approve
                    </button>
                  </td>
                </tr>
              ))}
            </tbody>
          </table>
          <label style={{ fontSize: '12px', fontWeight: 600, display: 'block', marginBottom: '6px' }}>Optional Approved GeoJSON Boundary (Polygon / MultiPolygon)</label>
          <textarea
            rows={4}
            value={boundaryJsonText}
            onChange={(e) => setBoundaryJsonText(e.target.value)}
            placeholder='{"type":"Polygon","coordinates":[[[77.50,28.70],[77.52,28.70],[77.52,28.72],[77.50,28.72],[77.50,28.70]]]}'
            style={{ width: '100%', padding: '8px', borderRadius: '6px', border: '1px solid var(--border-light)', fontFamily: 'monospace', fontSize: '12px' }}
          />
        </div>
      )}

      {/* SECTION 4: OBLIGATION REVIEW */}
      {activeSection === 'obligations' && (
        <div style={{ backgroundColor: '#fff', padding: '20px', borderRadius: '8px', border: '1px solid var(--border-light)', overflowX: 'auto' }}>
          <table style={{ width: '100%', borderCollapse: 'collapse', fontSize: '12.5px' }}>
            <thead>
              <tr style={{ borderBottom: '1px solid var(--border-light)', textAlign: 'left' }}>
                <th style={{ padding: '8px' }}>Category</th>
                <th>Description</th>
                <th>Target</th>
                <th>Page</th>
                <th>Source Text</th>
                <th>Conf.</th>
                <th>Status</th>
                <th>Review</th>
              </tr>
            </thead>
            <tbody>
              {obligations.map((o) => (
                <tr key={o.id} style={{ borderBottom: '1px solid #f0f0f0' }}>
                  <td style={{ padding: '8px', fontWeight: 600 }}>{o.category}</td>
                  <td style={{ maxWidth: '280px' }}>{o.description}</td>
                  <td>{o.targetQuantity ?? o.target_quantity ?? '-'} {o.unit || ''}</td>
                  <td>
                    <button onClick={() => { setActivePage(o.sourcePage || o.source_page || 1); setActiveSection('document'); }} style={{ textDecoration: 'underline', background: 'none', border: 'none', cursor: 'pointer', color: 'var(--color-forest)' }}>
                      p.{o.sourcePage || o.source_page || 1}
                    </button>
                  </td>
                  <td style={{ maxWidth: '220px', fontSize: '11.5px', color: 'var(--text-secondary)' }}>{o.sourceText || o.source_text}</td>
                  <td>{o.confidence}</td>
                  <td>{o.reviewStatus || o.review_status}</td>
                  <td style={{ display: 'flex', gap: '4px', padding: '8px 0' }}>
                    <button onClick={async () => { await apiClient.approveObligation(o.id); await loadDocDetails(selectedDocId); }} title="Approve" style={{ color: 'green', cursor: 'pointer' }}><CheckCircle size={15} /></button>
                    <button onClick={async () => { await apiClient.rejectObligation(o.id); await loadDocDetails(selectedDocId); }} title="Reject" style={{ color: 'crimson', cursor: 'pointer' }}><XCircle size={15} /></button>
                  </td>
                </tr>
              ))}
            </tbody>
          </table>
        </div>
      )}

      {/* SECTION 5: FINAL APPROVAL */}
      {activeSection === 'approval' && (
        <div style={{ backgroundColor: '#fff', padding: '20px', borderRadius: '8px', border: '1px solid var(--border-light)' }}>
          <h3 style={{ fontSize: '16px', marginBottom: '12px' }}><ShieldCheck size={16} /> Authority Final Approval Gate</h3>
          <p style={{ fontSize: '13px', marginBottom: '10px' }}>
            <strong>Missing Information:</strong> {missingInfo.length ? missingInfo.join(', ') : 'None flagged'}
          </p>
          <p style={{ fontSize: '13px', marginBottom: '16px' }}>
            <strong>Contradictions Detected:</strong> {contradictions.length}
          </p>
          <button onClick={handleApproveGeo} className="btn-editorial-primary" style={{ padding: '10px 20px' }}>
            Confirm &amp; Approve Authoritative Project Record
          </button>
        </div>
      )}
    </div>
  );
}
