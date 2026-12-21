// RITAM Geospatial Environmental API Client

const API_BASE_URL = import.meta.env.VITE_API_URL || 'http://localhost:8000/api/v1';


// Get auth token from localStorage (set during login)
function getAuthToken() {
  return localStorage.getItem('ritam_token') || '';
}

function authHeaders(contentType = null) {
  const token = getAuthToken();
  const headers = token ? { 'Authorization': `Bearer ${token}` } : {};
  if (contentType) headers['Content-Type'] = contentType;
  return headers;
}

export const apiClient = {
  async login(email, password) {
    const body = new URLSearchParams({ username: email, password });
    const response = await fetch(`${API_BASE_URL}/auth/login`, {
      method: 'POST',
      headers: { 'Content-Type': 'application/x-www-form-urlencoded' },
      body,
    });
    if (!response.ok) {
      const errorText = await response.text().catch(() => response.statusText);
      throw new Error(`Login failed (${response.status}): ${errorText}`);
    }
    const data = await response.json();
    localStorage.setItem('ritam_token', data.access_token);
    return data;
  },

  logout() {
    localStorage.removeItem('ritam_token');
  },

  // Projects
  async getProjects() {
    const response = await fetch(`${API_BASE_URL}/projects/`, {
      headers: authHeaders(),
    });
    if (!response.ok) {
      const errorText = await response.text().catch(() => response.statusText);
      throw new Error(`Project loading failed (${response.status}): ${errorText}`);
    }
    return await response.json();
  },

  async createProject(projectData) {
    try {
      const response = await fetch(`${API_BASE_URL}/projects/`, {
        method: 'POST',
        headers: authHeaders('application/json'),
        body: JSON.stringify(projectData)
      });
      if (!response.ok) throw new Error(`HTTP error! status: ${response.status}`);
      return await response.json();
    } catch (err) {
      console.error('Failed to create project via API:', err);
      throw err;
    }
  },

  // Change Events & Monitoring
  async getChangeEvents(projectId = null) {
    try {
      const url = projectId ? `${API_BASE_URL}/monitoring/?project_id=${projectId}` : `${API_BASE_URL}/monitoring/`;
      const response = await fetch(url, { headers: authHeaders() });
      if (!response.ok) throw new Error(`HTTP error! status: ${response.status}`);
      return await response.json();
    } catch (err) {
      console.warn('Backend API connection warning (getChangeEvents):', err.message);
      return null;
    }
  },

  async reviewChangeEvent(changeId, decision) {
    try {
      const response = await fetch(`${API_BASE_URL}/monitoring/${changeId}/review`, {
        method: 'POST',
        headers: authHeaders('application/json'),
        body: JSON.stringify(decision)
      });
      if (!response.ok) throw new Error(`HTTP error! status: ${response.status}`);
      return await response.json();
    } catch (err) {
      console.error('Failed to review change event:', err);
      throw err;
    }
  },

  // Field Verification & Tree Identity
  async recordTree(formData) {
    try {
      const response = await fetch(`${API_BASE_URL}/field/trees/record`, {
        method: 'POST',
        headers: authHeaders(),
        body: formData
      });
      if (!response.ok) throw new Error(`HTTP error! status: ${response.status}`);
      return await response.json();
    } catch (err) {
      console.error('Failed to record tree via field API:', err);
      throw err;
    }
  },

  async verifyTree(tag) {
    try {
      const response = await fetch(`${API_BASE_URL}/field/trees/${tag}/verify`, {
        method: 'POST',
        headers: authHeaders()
      });
      if (!response.ok) throw new Error(`HTTP error! status: ${response.status}`);
      return await response.json();
    } catch (err) {
      console.error('Failed to verify tree:', err);
      throw err;
    }
  },

  // Compliance Matrix
  async getCompliance(projectId) {
    try {
      const response = await fetch(`${API_BASE_URL}/compliance/${projectId}`, { headers: authHeaders() });
      if (!response.ok) throw new Error(`HTTP error! status: ${response.status}`);
      return await response.json();
    } catch (err) {
      console.warn('Backend API connection warning (getCompliance):', err.message);
      return null;
    }
  },

  // Satellite Monitoring
  async searchSatelliteScenes(projectId, startDate, endDate, maxCloudCover = 20) {
    try {
      const params = new URLSearchParams({
        start_date: startDate,
        end_date: endDate,
        max_cloud_cover: maxCloudCover,
      });
      const response = await fetch(`${API_BASE_URL}/satellite/${projectId}/scenes?${params}`, { headers: authHeaders() });
      if (!response.ok) throw new Error(`HTTP error! status: ${response.status}`);
      return await response.json();
    } catch (err) {
      console.warn('Backend API connection warning (searchSatelliteScenes):', err.message);
      return null;
    }
  },

  async getSatelliteNDVI(projectId, startDate, endDate, maxCloudCover = 20) {
    try {
      const params = new URLSearchParams({
        start_date: startDate,
        end_date: endDate,
        max_cloud_cover: maxCloudCover,
      });
      const response = await fetch(`${API_BASE_URL}/satellite/${projectId}/ndvi?${params}`, { headers: authHeaders() });
      if (!response.ok) throw new Error(`HTTP error! status: ${response.status}`);
      return await response.json();
    } catch (err) {
      console.warn('Backend API connection warning (getSatelliteNDVI):', err.message);
      return null;
    }
  },

  async compareSatellitePeriods(projectId, baselineFrom, baselineTo, currentFrom, currentTo, maxCloudCover = 20) {
    try {
      const params = new URLSearchParams({
        baseline_date_from: baselineFrom,
        baseline_date_to: baselineTo,
        current_date_from: currentFrom,
        current_date_to: currentTo,
        max_cloud_cover: maxCloudCover,
      });
      const response = await fetch(`${API_BASE_URL}/satellite/${projectId}/compare?${params}`, { headers: authHeaders() });
      if (!response.ok) throw new Error(`HTTP error! status: ${response.status}`);
      return await response.json();
    } catch (err) {
      console.warn('Backend API connection warning (compareSatellitePeriods):', err.message);
      return null;
    }
  },

  async getSatelliteHistory(projectId) {
    try {
      const response = await fetch(`${API_BASE_URL}/satellite/${projectId}/history`, { headers: authHeaders() });
      if (!response.ok) throw new Error(`HTTP error! status: ${response.status}`);
      return await response.json();
    } catch (err) {
      console.warn('Backend API connection warning (getSatelliteHistory):', err.message);
      return null;
    }
  },

  /**
   * Fetch Sentinel-2 NDVI visualization image with authentication.
   * 
   * Returns a BLOB URL that Leaflet can use as an ImageOverlay src.
   * The backend returns a real Sentinel-2 NDVI color-mapped PNG:
   * - Red/brown: Bare soil / water (NDVI < 0.2)
   * - Yellow: Sparse vegetation (NDVI 0.2-0.4)
   * - Green: Dense vegetation (NDVI > 0.4)
   * 
   * Also returns the bounding box of the project for correct geographic placement.
   */
  async fetchNdviOverlay(projectId, startDate, endDate, maxCloudCover = 20, width = 512, height = 512) {
    const params = new URLSearchParams({
      start_date: startDate,
      end_date: endDate,
      max_cloud_cover: maxCloudCover,
      width,
      height,
    });
    const url = `${API_BASE_URL}/satellite/${projectId}/ndvi-overlay?${params}`;
    
    const response = await fetch(url, {
    headers: authHeaders()
    });
    
    if (!response.ok) {
      const errorText = await response.text().catch(() => response.statusText);
      throw new Error(`Sentinel-2 NDVI overlay failed (${response.status}): ${errorText}`);
    }
    
    // Convert response to blob and create a local URL
    const blob = await response.blob();
    const blobUrl = URL.createObjectURL(blob);
    
    return blobUrl;
  },

  /**
   * Fetch Sentinel-2 True Color RGB image with authentication.
   * 
   * Returns a BLOB URL that Leaflet can use as an ImageOverlay src.
   * The backend returns a real Sentinel-2 true-color PNG:
   * - B04 (Red), B03 (Green), B02 (Blue)
   * - Cloud-filtered via max_cloud_cover parameter
   * 
   * Uses the project boundary for geographic clipping.
   */
  async fetchTrueColorOverlay(projectId, startDate, endDate, maxCloudCover = 20, width = 512, height = 512, options = {}) {
    const params = new URLSearchParams({
      start_date: startDate,
      end_date: endDate,
      max_cloud_cover: maxCloudCover,
      width,
      height,
    });
    if (options.bounds) {
      params.set('west', options.bounds[0][1]);
      params.set('south', options.bounds[0][0]);
      params.set('east', options.bounds[1][1]);
      params.set('north', options.bounds[1][0]);
    }
    
    const url = `${API_BASE_URL}/satellite/${projectId}/true-color?${params}`;
    
    const response = await fetch(url, {
      headers: authHeaders(),
      signal: options.signal,
    });
    
    if (!response.ok) {
      const errorText = await response.text().catch(() => response.statusText);
      throw new Error(`Sentinel-2 true-color failed (${response.status}): ${errorText}`);
    }
    
    // Verify we got an image response, not JSON error
    const contentType = response.headers.get('content-type') || '';
    if (!contentType.includes('image')) {
      const errorText = await response.text().catch(() => 'Unknown error');
      throw new Error(`Expected image response but got: ${contentType}. ${errorText}`);
    }
    
    // Convert response to blob and create a local URL
    const blob = await response.blob();
    const blobUrl = URL.createObjectURL(blob);
    
    return { blobUrl, blob };
  },

  getProjectBounds(project) {
    if (!project?.boundary) return null;
    
    let coords = [];
    if (project.boundary.type === 'MultiPolygon' || project.boundary.type === 'Polygon') {
      // Extract from GeoJSON
      const extractCoords = (arr) => {
        if (arr.length > 0 && typeof arr[0] === 'number') {
          // [lng, lat]
          coords.push([arr[1], arr[0]]); // Leaflet wants [lat, lng]
        } else if (Array.isArray(arr)) {
          arr.forEach(extractCoords);
        }
      };
      extractCoords(project.boundary.coordinates);
    } else if (Array.isArray(project.boundary)) {
      coords = project.boundary;
    }

    if (coords.length < 3) return null;
    
    let minLat = Infinity, maxLat = -Infinity;
    let minLng = Infinity, maxLng = -Infinity;
    
    for (const coord of coords) {
      const lat = coord[0];
      const lng = coord[1];
      if (lat < minLat) minLat = lat;
      if (lat > maxLat) maxLat = lat;
      if (lng < minLng) minLng = lng;
      if (lng > maxLng) maxLng = lng;
    }
    
    const latPad = (maxLat - minLat) * 0.1;
    const lngPad = (maxLng - minLng) * 0.1;
    
    return [
      [minLat - latPad, minLng - lngPad],
      [maxLat + latPad, maxLng + lngPad]
    ];
  },

  // Document Intelligence Pipeline
  async uploadDocument(projectId, category, file) {
    const formData = new FormData();
    if (projectId) formData.append('project_id', projectId);
    if (category) formData.append('category', category);
    formData.append('file', file);
    const res = await fetch(`${API_BASE_URL}/documents/upload`, {
      method: 'POST',
      headers: authHeaders(),
      body: formData,
    });
    if (!res.ok) throw new Error(`Upload failed (${res.status})`);
    return await res.json();
  },

  async getDocuments() {
    const res = await fetch(`${API_BASE_URL}/documents/`, { headers: authHeaders() });
    if (!res.ok) return [];
    return await res.json();
  },

  async getDocumentStatus(docId) {
    const res = await fetch(`${API_BASE_URL}/documents/${docId}/status`, { headers: authHeaders() });
    if (!res.ok) throw new Error(`Status failed (${res.status})`);
    return await res.json();
  },

  async processDocument(docId) {
    const res = await fetch(`${API_BASE_URL}/documents/${docId}/process`, {
      method: 'POST',
      headers: authHeaders(),
    });
    if (!res.ok) throw new Error(`Processing failed (${res.status})`);
    return await res.json();
  },

  async getDocumentExtraction(docId) {
    const res = await fetch(`${API_BASE_URL}/documents/${docId}/extraction`, { headers: authHeaders() });
    if (!res.ok) throw new Error(`Extraction load failed (${res.status})`);
    return await res.json();
  },

  async updateDocumentExtraction(docId, payload) {
    const res = await fetch(`${API_BASE_URL}/documents/${docId}/extraction`, {
      method: 'PUT',
      headers: authHeaders('application/json'),
      body: JSON.stringify(payload),
    });
    if (!res.ok) throw new Error(`Update failed (${res.status})`);
    return await res.json();
  },

  async getDocumentPages(docId) {
    const res = await fetch(`${API_BASE_URL}/documents/${docId}/pages`, { headers: authHeaders() });
    if (!res.ok) return [];
    return await res.json();
  },

  async getDocumentCoordinates(docId) {
    const res = await fetch(`${API_BASE_URL}/documents/${docId}/coordinates`, { headers: authHeaders() });
    if (!res.ok) return [];
    return await res.json();
  },

  async approveCoordinate(coordId, payload = {}) {
    const res = await fetch(`${API_BASE_URL}/coordinates/${coordId}/approve`, {
      method: 'POST',
      headers: authHeaders('application/json'),
      body: JSON.stringify(payload),
    });
    if (!res.ok) throw new Error(`Coordinate approval failed (${res.status})`);
    return await res.json();
  },

  async getDocumentObligations(docId) {
    const res = await fetch(`${API_BASE_URL}/documents/${docId}/obligations`, { headers: authHeaders() });
    if (!res.ok) return [];
    return await res.json();
  },

  async approveObligation(obId, notes = '') {
    const res = await fetch(`${API_BASE_URL}/obligations/${obId}/approve`, {
      method: 'POST',
      headers: authHeaders('application/json'),
      body: JSON.stringify({ notes }),
    });
    if (!res.ok) throw new Error(`Obligation approval failed (${res.status})`);
    return await res.json();
  },

  async rejectObligation(obId, notes = '') {
    const res = await fetch(`${API_BASE_URL}/obligations/${obId}/reject`, {
      method: 'POST',
      headers: authHeaders('application/json'),
      body: JSON.stringify({ notes }),
    });
    if (!res.ok) throw new Error(`Obligation rejection failed (${res.status})`);
    return await res.json();
  },

  async approveDocument(docId, payload = {}) {
    const res = await fetch(`${API_BASE_URL}/documents/${docId}/approve`, {
      method: 'POST',
      headers: authHeaders('application/json'),
      body: JSON.stringify(payload),
    });
    if (!res.ok) throw new Error(`Document approval failed (${res.status})`);
    return await res.json();
  },

  getDocumentDownloadUrl(docId) {
    return `${API_BASE_URL}/documents/${docId}/download`;
  },

  // Phase 2: Project Geospatial Intelligence
  async processProjectGeospatial(projectId) {
    const res = await fetch(`${API_BASE_URL}/projects/${projectId}/geospatial/process`, { method: 'POST', headers: authHeaders() });
    if (!res.ok) throw new Error(`Geospatial process failed (${res.status})`);
    return await res.json();
  },

  async getProjectGeospatialCoordinates(projectId) {
    const res = await fetch(`${API_BASE_URL}/projects/${projectId}/geospatial/coordinates`, { headers: authHeaders() });
    if (!res.ok) return [];
    return await res.json();
  },

  async addManualProjectCoordinate(projectId, payload) {
    const res = await fetch(`${API_BASE_URL}/projects/${projectId}/geospatial/coordinates`, {
      method: 'POST',
      headers: authHeaders('application/json'),
      body: JSON.stringify(payload),
    });
    if (!res.ok) throw new Error(`Add coordinate failed (${res.status})`);
    return await res.json();
  },

  async getProjectGeometries(projectId) {
    const res = await fetch(`${API_BASE_URL}/projects/${projectId}/geospatial/geometries`, { headers: authHeaders() });
    if (!res.ok) return null;
    return await res.json();
  },

  async importGeospatialFile(projectId, file) {
    const formData = new FormData();
    formData.append('file', file);
    const res = await fetch(`${API_BASE_URL}/projects/${projectId}/geospatial/import`, {
      method: 'POST',
      headers: authHeaders(),
      body: formData,
    });
    if (!res.ok) throw new Error(`Geospatial import failed (${res.status})`);
    return await res.json();
  },

  async generateProjectBoundary(projectId, payload = {}) {
    const res = await fetch(`${API_BASE_URL}/projects/${projectId}/geospatial/boundary/generate`, {
      method: 'POST',
      headers: authHeaders('application/json'),
      body: JSON.stringify(payload),
    });
    if (!res.ok) throw new Error(`Boundary generation failed (${res.status})`);
    return await res.json();
  },

  async validateProjectBoundary(projectId, payload) {
    const res = await fetch(`${API_BASE_URL}/projects/${projectId}/geospatial/boundary/validate`, {
      method: 'POST',
      headers: authHeaders('application/json'),
      body: JSON.stringify(payload),
    });
    if (!res.ok) throw new Error(`Boundary validation failed (${res.status})`);
    return await res.json();
  },

  async updateProjectBoundaryDraft(projectId, payload) {
    const res = await fetch(`${API_BASE_URL}/projects/${projectId}/geospatial/boundary`, {
      method: 'PUT',
      headers: authHeaders('application/json'),
      body: JSON.stringify(payload),
    });
    if (!res.ok) throw new Error(`Boundary update failed (${res.status})`);
    return await res.json();
  },

  async submitProjectBoundary(projectId, notes = '') {
    const res = await fetch(`${API_BASE_URL}/projects/${projectId}/geospatial/boundary/submit`, {
      method: 'POST',
      headers: authHeaders('application/json'),
      body: JSON.stringify({ notes }),
    });
    if (!res.ok) throw new Error(`Submit failed (${res.status})`);
    return await res.json();
  },

  async approveProjectBoundary(projectId, notes = '') {
    const res = await fetch(`${API_BASE_URL}/projects/${projectId}/geospatial/boundary/approve`, {
      method: 'POST',
      headers: authHeaders('application/json'),
      body: JSON.stringify({ notes }),
    });
    if (!res.ok) throw new Error(`Approve failed (${res.status})`);
    return await res.json();
  },

  async rejectProjectBoundary(projectId, rejectionReason = '') {
    const res = await fetch(`${API_BASE_URL}/projects/${projectId}/geospatial/boundary/reject`, {
      method: 'POST',
      headers: authHeaders('application/json'),
      body: JSON.stringify({ rejection_reason: rejectionReason }),
    });
    if (!res.ok) throw new Error(`Reject failed (${res.status})`);
    return await res.json();
  },

  async getProjectBoundaryHistory(projectId) {
    const res = await fetch(`${API_BASE_URL}/projects/${projectId}/geospatial/boundary/history`, { headers: authHeaders() });
    if (!res.ok) return { versions: [], reviews: [], sources: [] };
    return await res.json();
  },

  // Phase 4: Satellite Intelligence
  async searchSatelliteObservations(projectId, mission, startDate, endDate, maxCloudCover = 20) {
    const params = new URLSearchParams({ mission, start_date: startDate, end_date: endDate, max_cloud_cover: maxCloudCover });
    const res = await fetch(`${API_BASE_URL}/projects/${projectId}/satellite/search?${params}`, { method: 'POST', headers: authHeaders() });
    if (!res.ok) throw new Error(`Satellite search failed (${res.status})`);
    return await res.json();
  },

  async getSatelliteObservations(projectId) {
    const res = await fetch(`${API_BASE_URL}/projects/${projectId}/satellite/observations`, { headers: authHeaders() });
    if (!res.ok) return [];
    return await res.json();
  },

  async acquireSatelliteObservation(projectId, obsId) {
    const res = await fetch(`${API_BASE_URL}/projects/${projectId}/satellite/observations/${obsId}/acquire`, { method: 'POST', headers: authHeaders() });
    if (!res.ok) throw new Error(`Acquisition failed (${res.status})`);
    return await res.json();
  },

  async getSatelliteJobs(projectId) {
    const res = await fetch(`${API_BASE_URL}/projects/${projectId}/satellite/jobs`, { headers: authHeaders() });
    if (!res.ok) return [];
    return await res.json();
  },

  async getSatelliteAssets(projectId) {
    const res = await fetch(`${API_BASE_URL}/projects/${projectId}/satellite/assets`, { headers: authHeaders() });
    if (!res.ok) return [];
    return await res.json();
  },

  // Phase 3: Spatial Baseline Engine
  async createSpatialBaseline(projectId, payload) {
    const res = await fetch(`${API_BASE_URL}/projects/${projectId}/spatial-baselines/`, {
      method: 'POST',
      headers: authHeaders('application/json'),
      body: JSON.stringify(payload),
    });
    if (!res.ok) {
      const err = await res.json().catch(() => ({}));
      throw new Error(err.message || `Baseline creation failed (${res.status})`);
    }
    return await res.json();
  },

  async getSpatialBaselines(projectId) {
    const res = await fetch(`${API_BASE_URL}/projects/${projectId}/spatial-baselines/`, { headers: authHeaders() });
    if (!res.ok) return [];
    return await res.json();
  },

  async getSpatialBaselineDetail(projectId, baselineId) {
    const res = await fetch(`${API_BASE_URL}/projects/${projectId}/spatial-baselines/${baselineId}`, { headers: authHeaders() });
    if (!res.ok) return null;
    return await res.json();
  },

  async submitSpatialBaseline(projectId, baselineId, notes = '') {
    const res = await fetch(`${API_BASE_URL}/projects/${projectId}/spatial-baselines/${baselineId}/submit`, {
      method: 'POST',
      headers: authHeaders('application/json'),
      body: JSON.stringify({ notes }),
    });
    if (!res.ok) throw new Error(`Submit failed (${res.status})`);
    return await res.json();
  },

  async approveSpatialBaseline(projectId, baselineId, notes = '') {
    const res = await fetch(`${API_BASE_URL}/projects/${projectId}/spatial-baselines/${baselineId}/approve`, {
      method: 'POST',
      headers: authHeaders('application/json'),
      body: JSON.stringify({ notes }),
    });
    if (!res.ok) throw new Error(`Approve failed (${res.status})`);
    return await res.json();
  },

  async rejectSpatialBaseline(projectId, baselineId, rejectionReason = '') {
    const res = await fetch(`${API_BASE_URL}/projects/${projectId}/spatial-baselines/${baselineId}/reject`, {
      method: 'POST',
      headers: authHeaders('application/json'),
      body: JSON.stringify({ rejection_reason: rejectionReason }),
    });
    if (!res.ok) throw new Error(`Reject failed (${res.status})`);
    return await res.json();
  },

  // Phase 5: Environmental Change Detection
  async getChangeOverview() {
    const res = await fetch(`${API_BASE_URL}/environmental-changes/overview`, { headers: authHeaders() });
    if (!res.ok) return null;
    return await res.json();
  },

  async listChangeAssessments(projectId) {
    const res = await fetch(`${API_BASE_URL}/projects/${projectId}/environmental-changes`, { headers: authHeaders() });
    if (!res.ok) return [];
    return await res.json();
  },

  async createChangeAssessment(projectId, payload) {
    const res = await fetch(`${API_BASE_URL}/projects/${projectId}/environmental-changes`, {
      method: 'POST',
      headers: authHeaders('application/json'),
      body: JSON.stringify(payload),
    });
    if (!res.ok) {
      const err = await res.json().catch(() => ({}));
      throw new Error(err.message || `Assessment creation failed (${res.status})`);
    }
    return await res.json();
  },

  async processChangeAssessment(projectId, assessmentId, payload = {}) {
    const res = await fetch(`${API_BASE_URL}/projects/${projectId}/environmental-changes/${assessmentId}/process`, {
      method: 'POST',
      headers: authHeaders('application/json'),
      body: JSON.stringify(payload),
    });
    if (!res.ok) {
      const err = await res.json().catch(() => ({}));
      throw new Error(err.message || `Processing failed (${res.status})`);
    }
    return await res.json();
  },

  async getChangeMetrics(projectId, assessmentId) {
    const res = await fetch(`${API_BASE_URL}/projects/${projectId}/environmental-changes/${assessmentId}/metrics`, { headers: authHeaders() });
    if (!res.ok) return null;
    return await res.json();
  },

  async getChangeZones(projectId, assessmentId) {
    const res = await fetch(`${API_BASE_URL}/projects/${projectId}/environmental-changes/${assessmentId}/zones`, { headers: authHeaders() });
    if (!res.ok) return [];
    return await res.json();
  },

  async getChangeComparisons(projectId, assessmentId) {
    const res = await fetch(`${API_BASE_URL}/projects/${projectId}/environmental-changes/${assessmentId}/comparisons`, { headers: authHeaders() });
    if (!res.ok) return [];
    return await res.json();
  },

  async getChangeRasterAssets(projectId, assessmentId) {
    const res = await fetch(`${API_BASE_URL}/projects/${projectId}/environmental-changes/${assessmentId}/raster-assets`, { headers: authHeaders() });
    if (!res.ok) return [];
    return await res.json();
  },

  async getChangeAiInterpretation(projectId, assessmentId) {
    const res = await fetch(`${API_BASE_URL}/projects/${projectId}/environmental-changes/${assessmentId}/ai-interpretation`, { headers: authHeaders() });
    if (!res.ok) return null;
    return await res.json();
  },

  async submitChangeAssessment(projectId, assessmentId, comments = '') {
    const res = await fetch(`${API_BASE_URL}/projects/${projectId}/environmental-changes/${assessmentId}/submit`, {
      method: 'POST',
      headers: authHeaders('application/json'),
      body: JSON.stringify({ comments }),
    });
    if (!res.ok) throw new Error(`Submit failed (${res.status})`);
    return await res.json();
  },

  async approveChangeAssessment(projectId, assessmentId, comments = '') {
    const res = await fetch(`${API_BASE_URL}/projects/${projectId}/environmental-changes/${assessmentId}/approve`, {
      method: 'POST',
      headers: authHeaders('application/json'),
      body: JSON.stringify({ comments }),
    });
    if (!res.ok) throw new Error(`Approve failed (${res.status})`);
    return await res.json();
  },

  async rejectChangeAssessment(projectId, assessmentId, comments = '') {
    const res = await fetch(`${API_BASE_URL}/projects/${projectId}/environmental-changes/${assessmentId}/reject`, {
      method: 'POST',
      headers: authHeaders('application/json'),
      body: JSON.stringify({ comments }),
    });
    if (!res.ok) throw new Error(`Reject failed (${res.status})`);
    return await res.json();
  },

  async getChangeReviewHistory(projectId, assessmentId) {
    const res = await fetch(`${API_BASE_URL}/projects/${projectId}/environmental-changes/${assessmentId}/history`, { headers: authHeaders() });
    if (!res.ok) return [];
    return await res.json();
  },

  // Phase 6: AI Risk Intelligence
  async createRiskAssessment(projectId, payload = {}) {
    const res = await fetch(`${API_BASE_URL}/projects/${projectId}/risk-intelligence`, {
      method: 'POST',
      headers: authHeaders('application/json'),
      body: JSON.stringify(payload),
    });
    if (!res.ok) {
      const err = await res.json().catch(() => ({}));
      throw new Error(err.message || `Risk assessment failed (${res.status})`);
    }
    return await res.json();
  },

  async listRiskAssessments(projectId) {
    const res = await fetch(`${API_BASE_URL}/projects/${projectId}/risk-intelligence`, { headers: authHeaders() });
    if (!res.ok) return [];
    return await res.json();
  },

  async getRiskObligations(projectId, assessmentId) {
    const res = await fetch(`${API_BASE_URL}/projects/${projectId}/risk-intelligence/${assessmentId}/obligations`, { headers: authHeaders() });
    if (!res.ok) return [];
    return await res.json();
  },

  async getRiskFactors(projectId, assessmentId) {
    const res = await fetch(`${API_BASE_URL}/projects/${projectId}/risk-intelligence/${assessmentId}/factors`, { headers: authHeaders() });
    if (!res.ok) return [];
    return await res.json();
  },

  async getRiskRecommendations(projectId, assessmentId) {
    const res = await fetch(`${API_BASE_URL}/projects/${projectId}/risk-intelligence/${assessmentId}/recommendations`, { headers: authHeaders() });
    if (!res.ok) return [];
    return await res.json();
  },

  async getRiskEvidenceLinks(projectId, assessmentId) {
    const res = await fetch(`${API_BASE_URL}/projects/${projectId}/risk-intelligence/${assessmentId}/evidence`, { headers: authHeaders() });
    if (!res.ok) return [];
    return await res.json();
  },

  async getRiskAiInterpretation(projectId, assessmentId) {
    const res = await fetch(`${API_BASE_URL}/projects/${projectId}/risk-intelligence/${assessmentId}/ai-interpretation`, { headers: authHeaders() });
    if (!res.ok) return null;
    return await res.json();
  },

  async getRiskAlerts(projectId) {
    const res = await fetch(`${API_BASE_URL}/projects/${projectId}/risk-intelligence/alerts`, { headers: authHeaders() });
    if (!res.ok) return [];
    return await res.json();
  },

  async updateRiskAlertStatus(projectId, alertId, payload) {
    const res = await fetch(`${API_BASE_URL}/projects/${projectId}/risk-intelligence/alerts/${alertId}`, {
      method: 'PATCH',
      headers: authHeaders('application/json'),
      body: JSON.stringify(payload),
    });
    if (!res.ok) throw new Error(`Alert update failed (${res.status})`);
    return await res.json();
  },

  async submitRiskAssessment(projectId, assessmentId, comments = '') {
    const res = await fetch(`${API_BASE_URL}/projects/${projectId}/risk-intelligence/${assessmentId}/submit`, {
      method: 'POST',
      headers: authHeaders('application/json'),
      body: JSON.stringify({ comments }),
    });
    if (!res.ok) throw new Error(`Submit failed (${res.status})`);
    return await res.json();
  },

  async approveRiskAssessment(projectId, assessmentId, comments = '') {
    const res = await fetch(`${API_BASE_URL}/projects/${projectId}/risk-intelligence/${assessmentId}/approve`, {
      method: 'POST',
      headers: authHeaders('application/json'),
      body: JSON.stringify({ comments }),
    });
    if (!res.ok) throw new Error(`Approve failed (${res.status})`);
    return await res.json();
  },

  async rejectRiskAssessment(projectId, assessmentId, comments = '') {
    const res = await fetch(`${API_BASE_URL}/projects/${projectId}/risk-intelligence/${assessmentId}/reject`, {
      method: 'POST',
      headers: authHeaders('application/json'),
      body: JSON.stringify({ comments }),
    });
    if (!res.ok) throw new Error(`Reject failed (${res.status})`);
    return await res.json();
  },

  async getRiskHistory(projectId, assessmentId) {
    const res = await fetch(`${API_BASE_URL}/projects/${projectId}/risk-intelligence/${assessmentId}/history`, { headers: authHeaders() });
    if (!res.ok) return [];
    return await res.json();
  },

  // Phase 7: Field Verification, Evidence Vault & Computer Vision
  async createFieldInspection(projectId, payload) {
    const res = await fetch(`${API_BASE_URL}/projects/${projectId}/field-inspections`, {
      method: 'POST',
      headers: authHeaders('application/json'),
      body: JSON.stringify(payload),
    });
    if (!res.ok) throw new Error(`Inspection creation failed (${res.status})`);
    return await res.json();
  },

  async listFieldInspections(projectId) {
    const res = await fetch(`${API_BASE_URL}/projects/${projectId}/field-inspections`, { headers: authHeaders() });
    if (!res.ok) return [];
    return await res.json();
  },

  async updateInspectionStatus(projectId, inspectionId, status, comments = '') {
    const res = await fetch(`${API_BASE_URL}/projects/${projectId}/field-inspections/${inspectionId}/status`, {
      method: 'PATCH',
      headers: authHeaders('application/json'),
      body: JSON.stringify({ status, comments }),
    });
    if (!res.ok) throw new Error(`Status update failed (${res.status})`);
    return await res.json();
  },

  async searchEvidenceVault(projectId, { evidenceType = '', verificationStatus = '' } = {}) {
    const params = new URLSearchParams();
    if (evidenceType) params.set('evidenceType', evidenceType);
    if (verificationStatus) params.set('verificationStatus', verificationStatus);
    const res = await fetch(`${API_BASE_URL}/projects/${projectId}/evidence-vault?${params}`, { headers: authHeaders() });
    if (!res.ok) return [];
    return await res.json();
  },

  async uploadEvidenceFile(projectId, file, { evidenceType = 'FIELD_PHOTO', lat = null, lng = null, obligationId = null } = {}) {
    const form = new FormData();
    form.append('project_id', projectId);
    form.append('evidence_type', evidenceType);
    if (lat !== null && lat !== '') form.append('lat', lat);
    if (lng !== null && lng !== '') form.append('lng', lng);
    if (obligationId) form.append('obligation_id', obligationId);
    form.append('file', file);
    const res = await fetch(`${API_BASE_URL}/evidence/upload`, {
      method: 'POST',
      headers: authHeaders(),
      body: form,
    });
    if (!res.ok) throw new Error(`Evidence upload failed (${res.status})`);
    return await res.json();
  },

  async validateEvidenceRecord(evidenceId, inspectionId = null) {
    const q = inspectionId ? `?inspectionId=${inspectionId}` : '';
    const res = await fetch(`${API_BASE_URL}/evidence/${evidenceId}/validate${q}`, {
      method: 'POST',
      headers: authHeaders(),
    });
    if (!res.ok) throw new Error(`Validation failed (${res.status})`);
    return await res.json();
  },

  async runEvidenceVisionAnalysis(evidenceId) {
    const res = await fetch(`${API_BASE_URL}/evidence/${evidenceId}/vision-analyze`, {
      method: 'POST',
      headers: authHeaders(),
    });
    if (!res.ok) throw new Error(`Vision analysis failed (${res.status})`);
    return await res.json();
  },

  async getEvidenceVisionAnalysis(evidenceId) {
    const res = await fetch(`${API_BASE_URL}/evidence/${evidenceId}/vision-analysis`, { headers: authHeaders() });
    if (!res.ok) return null;
    return await res.json();
  },

  async authorityReviewEvidence(evidenceId, decision, comments = '') {
    const res = await fetch(`${API_BASE_URL}/evidence/${evidenceId}/authority-review`, {
      method: 'POST',
      headers: authHeaders('application/json'),
      body: JSON.stringify({ decision, comments }),
    });
    if (!res.ok) throw new Error(`Review failed (${res.status})`);
    return await res.json();
  },

  // Phase 8: Compliance Decision Engine
  async generateComplianceDecision(projectId, payload = {}) {
    const res = await fetch(`${API_BASE_URL}/projects/${projectId}/compliance-decisions`, {
      method: 'POST',
      headers: authHeaders('application/json'),
      body: JSON.stringify(payload),
    });
    if (!res.ok) throw new Error(`Compliance generation failed (${res.status})`);
    return await res.json();
  },

  async listComplianceDecisions(projectId) {
    const res = await fetch(`${API_BASE_URL}/projects/${projectId}/compliance-decisions`, { headers: authHeaders() });
    if (!res.ok) return [];
    return await res.json();
  },

  async getComplianceObligations(projectId, assessmentId) {
    const res = await fetch(`${API_BASE_URL}/projects/${projectId}/compliance-decisions/${assessmentId}/obligations`, { headers: authHeaders() });
    if (!res.ok) return [];
    return await res.json();
  },

  async getComplianceEvidenceLinks(projectId, assessmentId) {
    const res = await fetch(`${API_BASE_URL}/projects/${projectId}/compliance-decisions/${assessmentId}/evidence`, { headers: authHeaders() });
    if (!res.ok) return [];
    return await res.json();
  },

  async applyAuthorityComplianceDecision(projectId, assessmentId, payload) {
    const res = await fetch(`${API_BASE_URL}/projects/${projectId}/compliance-decisions/${assessmentId}/decide`, {
      method: 'POST',
      headers: authHeaders('application/json'),
      body: JSON.stringify(payload),
    });
    if (!res.ok) throw new Error(`Authority decision failed (${res.status})`);
    return await res.json();
  },

  async getCorrectiveActions(projectId, assessmentId) {
    const res = await fetch(`${API_BASE_URL}/projects/${projectId}/compliance-decisions/${assessmentId}/corrective-actions`, { headers: authHeaders() });
    if (!res.ok) return [];
    return await res.json();
  },

  async createCorrectiveAction(projectId, assessmentId, payload) {
    const res = await fetch(`${API_BASE_URL}/projects/${projectId}/compliance-decisions/${assessmentId}/corrective-actions`, {
      method: 'POST',
      headers: authHeaders('application/json'),
      body: JSON.stringify(payload),
    });
    if (!res.ok) throw new Error(`Corrective action failed (${res.status})`);
    return await res.json();
  },

  // Phase 9: Reporting & Departmental Communication
  async listEnvironmentalReports(projectId) {
    const q = projectId ? `?projectId=${projectId}` : '';
    const res = await fetch(`${API_BASE_URL}/reports${q}`, { headers: authHeaders() });
    if (!res.ok) return [];
    return await res.json();
  },

  async generateEnvironmentalReport(payload) {
    const res = await fetch(`${API_BASE_URL}/reports/generate`, {
      method: 'POST',
      headers: authHeaders('application/json'),
      body: JSON.stringify(payload),
    });
    if (!res.ok) throw new Error(`Report generation failed (${res.status})`);
    return await res.json();
  },

  async submitReportForReview(reportId, comments = '') {
    const res = await fetch(`${API_BASE_URL}/reports/${reportId}/submit-review`, {
      method: 'POST',
      headers: authHeaders('application/json'),
      body: JSON.stringify({ comments }),
    });
    if (!res.ok) throw new Error(`Submit failed (${res.status})`);
    return await res.json();
  },

  async approveEnvironmentalReport(reportId, comments = '') {
    const res = await fetch(`${API_BASE_URL}/reports/${reportId}/approve`, {
      method: 'POST',
      headers: authHeaders('application/json'),
      body: JSON.stringify({ comments }),
    });
    if (!res.ok) throw new Error(`Approve failed (${res.status})`);
    return await res.json();
  },

  async listDepartments() {
    const res = await fetch(`${API_BASE_URL}/departments`, { headers: authHeaders() });
    if (!res.ok) return [];
    return await res.json();
  },

  async createDepartment(payload) {
    const res = await fetch(`${API_BASE_URL}/departments`, {
      method: 'POST',
      headers: authHeaders('application/json'),
      body: JSON.stringify(payload),
    });
    if (!res.ok) throw new Error(`Department creation failed (${res.status})`);
    return await res.json();
  },

  async listCommunications(projectId) {
    const q = projectId ? `?projectId=${projectId}` : '';
    const res = await fetch(`${API_BASE_URL}/communications${q}`, { headers: authHeaders() });
    if (!res.ok) return [];
    return await res.json();
  },

  async createCommunicationDraft(payload) {
    const res = await fetch(`${API_BASE_URL}/communications`, {
      method: 'POST',
      headers: authHeaders('application/json'),
      body: JSON.stringify(payload),
    });
    if (!res.ok) throw new Error(`Communication draft failed (${res.status})`);
    return await res.json();
  },

  async approveCommunication(id) {
    const res = await fetch(`${API_BASE_URL}/communications/${id}/approve`, { method: 'POST', headers: authHeaders() });
    if (!res.ok) throw new Error(`Approve failed (${res.status})`);
    return await res.json();
  },

  async dispatchCommunication(id) {
    const res = await fetch(`${API_BASE_URL}/communications/${id}/dispatch`, { method: 'POST', headers: authHeaders() });
    if (!res.ok) throw new Error(`Dispatch failed (${res.status})`);
    return await res.json();
  },

  async acknowledgeCommunication(id, responseText = '') {
    const res = await fetch(`${API_BASE_URL}/communications/${id}/acknowledge`, {
      method: 'POST',
      headers: authHeaders('application/json'),
      body: JSON.stringify({ responseText }),
    });
    if (!res.ok) throw new Error(`Acknowledge failed (${res.status})`);
    return await res.json();
  },

  async listNotifications(projectId) {
    const q = projectId ? `?projectId=${projectId}` : '';
    const res = await fetch(`${API_BASE_URL}/notifications${q}`, { headers: authHeaders() });
    if (!res.ok) return [];
    return await res.json();
  },

  // Phase 10: Environmental Digital Twin
  async getDigitalTwinOverview(projectId) {
    const res = await fetch(`${API_BASE_URL}/digital-twin/projects/${projectId}`, { headers: authHeaders() });
    if (!res.ok) return null;
    return await res.json();
  },

  async getDigitalTwinLifecycle(projectId) {
    const res = await fetch(`${API_BASE_URL}/digital-twin/projects/${projectId}/lifecycle`, { headers: authHeaders() });
    if (!res.ok) return null;
    return await res.json();
  },

  async registerLifecycleEvent(projectId, payload) {
    const res = await fetch(`${API_BASE_URL}/digital-twin/projects/${projectId}/lifecycle-events`, {
      method: 'POST',
      headers: authHeaders('application/json'),
      body: JSON.stringify(payload),
    });
    if (!res.ok) throw new Error(`Lifecycle event failed (${res.status})`);
    return await res.json();
  },

  async getDigitalTwinEnvironmentalHistory(projectId) {
    const res = await fetch(`${API_BASE_URL}/digital-twin/projects/${projectId}/environmental-history`, { headers: authHeaders() });
    if (!res.ok) return { ndviTimeSeries: [] };
    return await res.json();
  },

  async captureDigitalTwinSnapshot(projectId, label = '') {
    const q = label ? `?label=${encodeURIComponent(label)}` : '';
    const res = await fetch(`${API_BASE_URL}/digital-twin/projects/${projectId}/snapshots${q}`, {
      method: 'POST',
      headers: authHeaders(),
    });
    if (!res.ok) throw new Error(`Snapshot failed (${res.status})`);
    return await res.json();
  },

  // Detectree2 Tree Verification
  async uploadDetectree2Dataset(projectId, file, { datasetType, captureDate, sourceProvider }) {
    const formData = new FormData();
    formData.append('file', file);
    const params = new URLSearchParams({ dataset_type: datasetType });
    if (captureDate) params.set('capture_date', captureDate);
    if (sourceProvider) params.set('source_provider', sourceProvider);
    const res = await fetch(`${API_BASE_URL}/projects/${projectId}/detectree2/datasets?${params}`, {
      method: 'POST',
      headers: authHeaders(),
      body: formData,
    });
    if (!res.ok) throw new Error(`Dataset upload failed (${res.status})`);
    return await res.json();
  },

  async listDetectree2Datasets(projectId) {
    const res = await fetch(`${API_BASE_URL}/projects/${projectId}/detectree2/datasets`, { headers: authHeaders() });
    if (!res.ok) return [];
    return await res.json();
  },

  async runDetectree2Detection(projectId, datasetId, confidenceThreshold = 0.35) {
    const res = await fetch(`${API_BASE_URL}/projects/${projectId}/detectree2/datasets/${datasetId}/detect?confidence_threshold=${confidenceThreshold}`, {
      method: 'POST',
      headers: authHeaders(),
    });
    if (!res.ok) throw new Error(`Detection run failed (${res.status})`);
    return await res.json();
  },

  async listDetectree2Runs(projectId) {
    const res = await fetch(`${API_BASE_URL}/projects/${projectId}/detectree2/runs`, { headers: authHeaders() });
    if (!res.ok) return [];
    return await res.json();
  },

  async compareDetectree2Runs(projectId, payload) {
    const res = await fetch(`${API_BASE_URL}/projects/${projectId}/detectree2/compare`, {
      method: 'POST',
      headers: authHeaders('application/json'),
      body: JSON.stringify(payload),
    });
    if (!res.ok) throw new Error(`Comparison failed (${res.status})`);
    return await res.json();
  },

  async listDetectree2Matches(projectId) {
    const res = await fetch(`${API_BASE_URL}/projects/${projectId}/detectree2/matches`, { headers: authHeaders() });
    if (!res.ok) return [];
    return await res.json();
  },

  async listDetectree2Anomalies(projectId) {
    const res = await fetch(`${API_BASE_URL}/projects/${projectId}/detectree2/anomalies`, { headers: authHeaders() });
    if (!res.ok) return [];
    return await res.json();
  },

  async reviewDetectree2Anomaly(projectId, anomalyId, payload) {
    const res = await fetch(`${API_BASE_URL}/projects/${projectId}/detectree2/anomalies/${anomalyId}/review`, {
      method: 'POST',
      headers: authHeaders('application/json'),
      body: JSON.stringify(payload),
    });
    if (!res.ok) throw new Error(`Anomaly review failed (${res.status})`);
    return await res.json();
  }
};
