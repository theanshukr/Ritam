import React, { useEffect, useRef, useState } from 'react';
import * as maptilersdk from '@maptiler/sdk';
import '@maptiler/sdk/dist/maptiler-sdk.css';
import { Upload, CheckCircle, XCircle, Send, Layers, Plus, AlertTriangle, History } from 'lucide-react';
import { apiClient } from '../api/client';

maptilersdk.config.apiKey = import.meta.env.VITE_MAPTILER_API_KEY;

export default function GeospatialIntelligenceView({ selectedProject }) {
  const mapContainerRef = useRef(null);
  const mapRef = useRef(null);

  const [coordinates, setCoordinates] = useState([]);
  const [geomData, setGeomData] = useState(null);
  const [history, setHistory] = useState({ versions: [], reviews: [], sources: [] });
  const [statusMsg, setStatusMsg] = useState('');

  const [layers, setLayers] = useState({ approved: true, candidate: true, coordinates: true });
  const [drawMode, setDrawMode] = useState(false);
  const [drawnVertices, setDrawnVertices] = useState([]);
  const [rawCoordInput, setRawCoordInput] = useState('');
  const [coordClass, setCoordClass] = useState('PROJECT_BOUNDARY_VERTEX');
  const [rejectionReason, setRejectionReason] = useState('');

  const projectId = selectedProject?.id;

  const loadAll = async () => {
    if (!projectId) return;
    const [coords, g, h] = await Promise.all([
      apiClient.getProjectGeospatialCoordinates(projectId),
      apiClient.getProjectGeometries(projectId),
      apiClient.getProjectBoundaryHistory(projectId),
    ]);
    setCoordinates(coords || []);
    setGeomData(g);
    setHistory(h || { versions: [], reviews: [], sources: [] });
  };

  useEffect(() => {
    loadAll();
  }, [projectId]);

  useEffect(() => {
    if (!mapContainerRef.current || mapRef.current) return;
    const map = new maptilersdk.Map({
      container: mapContainerRef.current,
      style: maptilersdk.MapStyle.HYBRID,
      center: selectedProject?.center ? [selectedProject.center[1], selectedProject.center[0]] : [77.5, 28.7],
      zoom: 11,
    });
    mapRef.current = map;

    map.on('load', () => {
      map.addSource('approved-boundary', { type: 'geojson', data: { type: 'FeatureCollection', features: [] } });
      map.addLayer({ id: 'approved-fill', type: 'fill', source: 'approved-boundary', paint: { 'fill-color': '#1b5e20', 'fill-opacity': 0.25 } });
      map.addLayer({ id: 'approved-line', type: 'line', source: 'approved-boundary', paint: { 'line-color': '#2e7d32', 'line-width': 3 } });

      map.addSource('candidate-boundary', { type: 'geojson', data: { type: 'FeatureCollection', features: [] } });
      map.addLayer({ id: 'candidate-fill', type: 'fill', source: 'candidate-boundary', paint: { 'fill-color': '#f59e0b', 'fill-opacity': 0.2 } });
      map.addLayer({ id: 'candidate-line', type: 'line', source: 'candidate-boundary', paint: { 'line-color': '#d97706', 'line-width': 2.5, 'line-dasharray': [3, 2] } });

      map.addSource('candidate-coords', { type: 'geojson', data: { type: 'FeatureCollection', features: [] } });
      map.addLayer({
        id: 'coords-circle',
        type: 'circle',
        source: 'candidate-coords',
        paint: { 'circle-radius': 6, 'circle-color': '#0284c7', 'circle-stroke-width': 2, 'circle-stroke-color': '#fff' },
      });
    });

    return () => {
      map.remove();
      mapRef.current = null;
    };
  }, []);

  useEffect(() => {
    const map = mapRef.current;
    if (!map || !map.isStyleLoaded()) return;

    const approvedSrc = map.getSource('approved-boundary');
    if (approvedSrc) {
      const feat = layers.approved && geomData?.approved_project_boundary
        ? [{ type: 'Feature', geometry: geomData.approved_project_boundary, properties: { status: 'APPROVED' } }]
        : [];
      approvedSrc.setData({ type: 'FeatureCollection', features: feat });
    }

    const candSrc = map.getSource('candidate-boundary');
    if (candSrc) {
      let candGeom = geomData?.candidate_version?.geometry || null;
      if (drawnVertices.length >= 3) {
        candGeom = { type: 'Polygon', coordinates: [[...drawnVertices, drawnVertices[0]]] };
      }
      const feat = layers.candidate && candGeom
        ? [{ type: 'Feature', geometry: candGeom, properties: { status: 'CANDIDATE' } }]
        : [];
      candSrc.setData({ type: 'FeatureCollection', features: feat });
    }

    const coordSrc = map.getSource('candidate-coords');
    if (coordSrc) {
      const pts = layers.coordinates
        ? coordinates.filter((c) => c.normalized_point).map((c) => ({
            type: 'Feature',
            geometry: c.normalized_point,
            properties: { classification: c.classification },
          }))
        : [];
      coordSrc.setData({ type: 'FeatureCollection', features: pts });
    }
  }, [geomData, coordinates, layers, drawnVertices]);

  useEffect(() => {
    const map = mapRef.current;
    if (!map) return;
    const onClick = (e) => {
      if (!drawMode) return;
      setDrawnVertices((prev) => [...prev, [Number(e.lngLat.lng.toFixed(6)), Number(e.lngLat.lat.toFixed(6))]]);
    };
    map.on('click', onClick);
    return () => map.off('click', onClick);
  }, [drawMode]);

  const handleImport = async (e) => {
    const file = e.target.files?.[0];
    if (!file || !projectId) return;
    try {
      const res = await apiClient.importGeospatialFile(projectId, file);
      setStatusMsg(`Imported ${res.import_format} (v${res.version?.version_number})`);
      await loadAll();
    } catch (err) {
      setStatusMsg(err.message);
    }
  };

  const handleAddCoord = async () => {
    if (!rawCoordInput.trim() || !projectId) return;
    try {
      await apiClient.addManualProjectCoordinate(projectId, { raw_coordinate_text: rawCoordInput, classification: coordClass });
      setRawCoordInput('');
      setStatusMsg('Coordinate parsed & added.');
      await loadAll();
    } catch (err) {
      setStatusMsg(err.message);
    }
  };

  const handleSaveDrawn = async () => {
    if (drawnVertices.length < 3 || !projectId) return;
    try {
      const poly = { type: 'Polygon', coordinates: [[...drawnVertices, drawnVertices[0]]] };
      await apiClient.updateProjectBoundaryDraft(projectId, { geometry: poly, source_crs: 'EPSG:4326', source_type: 'MANUAL_DRAW' });
      setDrawMode(false);
      setDrawnVertices([]);
      setStatusMsg('Draft boundary saved.');
      await loadAll();
    } catch (err) {
      setStatusMsg(err.message);
    }
  };

  const cand = geomData?.candidate_version;

  return (
    <div style={{ display: 'grid', gridTemplateColumns: '430px 1fr', height: '100%', overflow: 'hidden', backgroundColor: 'var(--bg-canvas)' }}>
      {/* Left Review Panel */}
      <div style={{ padding: '20px', overflowY: 'auto', borderRight: '1px solid var(--border-light)', backgroundColor: '#fff', display: 'flex', flexDirection: 'column', gap: '14px' }}>
        <div>
          <span className="editorial-kicker" style={{ color: 'var(--color-forest-bright)' }}>PHASE 2 · GEOSPATIAL INTELLIGENCE</span>
          <h2 style={{ fontSize: '20px', marginTop: '4px' }}>{selectedProject?.name || 'Select a Project'}</h2>
          <div style={{ fontSize: '12px', color: 'var(--text-secondary)', marginTop: '4px' }}>
            Approved Area: <strong>{geomData?.approved_area_hectares ? `${Number(geomData.approved_area_hectares).toFixed(2)} ha` : 'Not Approved'}</strong> · Status: <strong>{geomData?.geometry_status || 'NONE'}</strong>
          </div>
        </div>

        {statusMsg && <div style={{ padding: '8px 10px', backgroundColor: '#eef5f0', border: '1px solid var(--color-forest)', borderRadius: '6px', fontSize: '12px' }}>{statusMsg}</div>}

        {/* Candidate Warnings & Area */}
        {cand && (
          <div style={{ padding: '10px', borderRadius: '6px', border: '1px solid #f59e0b', backgroundColor: '#fffbeb', fontSize: '12px' }}>
            <div><strong>Candidate v{cand.version_number}</strong> ({cand.source_type}) · {cand.area_hectares} ha · <strong>{cand.validation_status}</strong></div>
            {cand.validation_warnings?.length > 0 && (
              <div style={{ marginTop: '6px', color: '#92400e' }}>
                <AlertTriangle size={12} style={{ verticalAlign: 'middle' }} /> {cand.validation_warnings.join(' | ')}
              </div>
            )}
          </div>
        )}

        {/* Layer Visibility */}
        <div style={{ display: 'flex', gap: '10px', fontSize: '12px', alignItems: 'center' }}>
          <Layers size={14} />
          <label><input type="checkbox" checked={layers.approved} onChange={(e) => setLayers({ ...layers, approved: e.target.checked })} /> Approved</label>
          <label><input type="checkbox" checked={layers.candidate} onChange={(e) => setLayers({ ...layers, candidate: e.target.checked })} /> Candidate</label>
          <label><input type="checkbox" checked={layers.coordinates} onChange={(e) => setLayers({ ...layers, coordinates: e.target.checked })} /> Points</label>
        </div>

        {/* Import KML/KMZ/GeoJSON & Generate */}
        <div style={{ display: 'flex', gap: '8px', flexWrap: 'wrap' }}>
          <label className="btn-editorial-secondary" style={{ cursor: 'pointer', padding: '7px 12px', fontSize: '12px', display: 'inline-flex', alignItems: 'center', gap: '5px' }}>
            <Upload size={13} /> Import KML/KMZ/GeoJSON
            <input type="file" accept=".kml,.kmz,.geojson,.json" onChange={handleImport} style={{ display: 'none' }} />
          </label>
          <button onClick={async () => { await apiClient.processProjectGeospatial(projectId); await loadAll(); }} className="btn-editorial-secondary" style={{ padding: '7px 12px', fontSize: '12px' }}>
            Process Coordinates
          </button>
          <button onClick={() => { setDrawMode(!drawMode); setDrawnVertices([]); }} className="btn-editorial-secondary" style={{ padding: '7px 12px', fontSize: '12px' }}>
            {drawMode ? 'Cancel Draw' : 'Draw Polygon'}
          </button>
          {drawMode && drawnVertices.length >= 3 && (
            <button onClick={handleSaveDrawn} className="btn-editorial-primary" style={{ padding: '7px 12px', fontSize: '12px' }}>
              Save Drawn ({drawnVertices.length} pts)
            </button>
          )}
        </div>

        {/* Manual Coordinate Entry */}
        <div style={{ borderTop: '1px solid var(--border-light)', paddingTop: '10px' }}>
          <div style={{ fontSize: '11px', fontWeight: 700, marginBottom: '6px' }}>ADD COORDINATE (DECIMAL / DMS / UTM e.g. 43N 744512 3177821)</div>
          <div style={{ display: 'flex', gap: '6px', marginBottom: '6px' }}>
            <input value={rawCoordInput} onChange={(e) => setRawCoordInput(e.target.value)} placeholder="28.7041, 77.5028" style={{ flex: 1, padding: '6px 8px', fontSize: '12px', border: '1px solid var(--border-light)', borderRadius: '4px' }} />
            <button onClick={handleAddCoord} style={{ padding: '6px 10px', fontSize: '12px' }}><Plus size={13} /></button>
          </div>
          <select value={coordClass} onChange={(e) => setCoordClass(e.target.value)} style={{ width: '100%', padding: '5px', fontSize: '12px', border: '1px solid var(--border-light)', borderRadius: '4px' }}>
            <option value="PROJECT_BOUNDARY_VERTEX">PROJECT_BOUNDARY_VERTEX</option>
            <option value="PROJECT_CENTRE">PROJECT_CENTRE</option>
            <option value="SURVEY_POINT">SURVEY_POINT</option>
            <option value="PLANTATION_LOCATION">PLANTATION_LOCATION</option>
            <option value="TREE_FELLING_ZONE">TREE_FELLING_ZONE</option>
            <option value="FOREST_BOUNDARY">FOREST_BOUNDARY</option>
          </select>
        </div>

        {/* Approval Workflow Actions */}
        <div style={{ borderTop: '1px solid var(--border-light)', paddingTop: '10px', display: 'flex', flexDirection: 'column', gap: '8px' }}>
          <div style={{ display: 'flex', gap: '8px' }}>
            <button onClick={async () => { await apiClient.submitProjectBoundary(projectId, 'Submitted for approval'); await loadAll(); }} className="btn-editorial-secondary" style={{ flex: 1, padding: '8px', fontSize: '12px' }}>
              <Send size={13} /> Submit
            </button>
            <button onClick={async () => { await apiClient.approveProjectBoundary(projectId, 'Approved'); await loadAll(); }} className="btn-editorial-primary" style={{ flex: 1, padding: '8px', fontSize: '12px' }}>
              <CheckCircle size={13} /> Approve
            </button>
          </div>
          <div style={{ display: 'flex', gap: '6px' }}>
            <input value={rejectionReason} onChange={(e) => setRejectionReason(e.target.value)} placeholder="Rejection reason..." style={{ flex: 1, padding: '6px 8px', fontSize: '12px', border: '1px solid var(--border-light)', borderRadius: '4px' }} />
            <button onClick={async () => { await apiClient.rejectProjectBoundary(projectId, rejectionReason); await loadAll(); }} style={{ padding: '6px 10px', fontSize: '12px', color: 'crimson' }}>
              <XCircle size={14} /> Reject
            </button>
          </div>
        </div>

        {/* Revision History */}
        <div style={{ borderTop: '1px solid var(--border-light)', paddingTop: '10px', fontSize: '11.5px' }}>
          <strong><History size={13} /> Revision History ({history.versions?.length || 0})</strong>
          {(history.versions || []).slice(0, 5).map((v) => (
            <div key={v.id} style={{ padding: '4px 0', borderBottom: '1px solid #f2f2f2' }}>
              v{v.version_number} · {v.source_type} · {v.area_hectares} ha · {v.validation_status}
            </div>
          ))}
        </div>
      </div>

      {/* Right MapLibre Canvas */}
      <div style={{ position: 'relative', height: '100%' }}>
        <div ref={mapContainerRef} style={{ width: '100%', height: '100%' }} />
        {drawMode && (
          <div style={{ position: 'absolute', top: '12px', left: '12px', backgroundColor: '#111827', color: '#fff', padding: '8px 12px', borderRadius: '6px', fontSize: '12px' }}>
            Click on map to add boundary vertices ({drawnVertices.length} added)
          </div>
        )}
      </div>
    </div>
  );
}
