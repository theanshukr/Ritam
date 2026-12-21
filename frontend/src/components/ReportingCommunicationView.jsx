import React, { useState, useEffect, useCallback } from 'react';
import { apiClient } from '../api/client';
import { Bell, CheckCircle2, FileDown, FileText, Mail, Plus, RefreshCw, Send } from 'lucide-react';

const REPORT_TYPES = [
  'COMPLETE_PROJECT_REPORT',
  'ENVIRONMENTAL_CLEARANCE_SUMMARY',
  'ENVIRONMENTAL_BASELINE',
  'SATELLITE_MONITORING',
  'ENVIRONMENTAL_CHANGE',
  'FIELD_INSPECTION',
  'OBLIGATION_COMPLIANCE',
  'RISK_AND_CORRECTIVE_ACTION',
];

export default function ReportingCommunicationView({ selectedProject }) {
  const [reports, setReports] = useState([]);
  const [departments, setDepartments] = useState([]);
  const [communications, setCommunications] = useState([]);
  const [notifications, setNotifications] = useState([]);

  const [reportType, setReportType] = useState('COMPLETE_PROJECT_REPORT');
  const [reportTitle, setReportTitle] = useState('');

  const [deptName, setDeptName] = useState('');
  const [deptCode, setDeptCode] = useState('');
  const [deptEmail, setDeptEmail] = useState('');

  const [commDeptId, setCommDeptId] = useState('');
  const [commSubject, setCommSubject] = useState('Official Environmental Compliance & Monitoring Update');
  const [commBody, setCommBody] = useState('Please review the attached verified environmental report and supporting records.');
  const [commLetterType, setCommLetterType] = useState('MONITORING_REPORT');

  const [loading, setLoading] = useState(false);
  const [error, setError] = useState('');
  const [notice, setNotice] = useState('');

  const loadData = useCallback(async () => {
    if (!selectedProject?.id) return;
    setLoading(true);
    setError('');
    try {
      const [repList, deptList, commList, notifList] = await Promise.all([
        apiClient.listEnvironmentalReports(selectedProject.id),
        apiClient.listDepartments(),
        apiClient.listCommunications(selectedProject.id),
        apiClient.listNotifications(selectedProject.id),
      ]);
      setReports(repList || []);
      setDepartments(deptList || []);
      if (deptList?.length > 0 && !commDeptId) setCommDeptId(deptList[0].id);
      setCommunications(commList || []);
      setNotifications(notifList || []);
    } catch (err) {
      setError(err.message);
    } finally {
      setLoading(false);
    }
  }, [selectedProject?.id, commDeptId]);

  useEffect(() => {
    loadData();
  }, [loadData]);

  const handleGenerateReport = async (e) => {
    e.preventDefault();
    if (!selectedProject?.id) return;
    setError('');
    setNotice('');
    try {
      const created = await apiClient.generateEnvironmentalReport({
        projectId: selectedProject.id,
        reportType,
        title: reportTitle || `${reportType} — ${selectedProject.name}`,
      });
      setNotice(`Generated ${created.reportType} v${created.versionNumber}`);
      setReportTitle('');
      await loadData();
    } catch (err) {
      setError(err.message);
    }
  };

  const handleCreateDept = async (e) => {
    e.preventDefault();
    setError('');
    try {
      const d = await apiClient.createDepartment({
        name: deptName,
        departmentCode: deptCode,
        category: 'ENVIRONMENTAL_AUTHORITY',
        officialEmail: deptEmail,
      });
      setCommDeptId(d.id);
      setDeptName('');
      setDeptCode('');
      setDeptEmail('');
      setNotice(`Department ${d.name} added`);
      await loadData();
    } catch (err) {
      setError(err.message);
    }
  };

  const handleCreateComm = async (e) => {
    e.preventDefault();
    if (!selectedProject?.id || !commDeptId) return;
    setError('');
    try {
      const c = await apiClient.createCommunicationDraft({
        projectId: selectedProject.id,
        departmentId: commDeptId,
        attachedReportId: reports[0]?.id || null,
        letterType: commLetterType,
        subject: commSubject,
        messageBody: commBody,
        statutoryNotice: false,
      });
      setNotice(`Communication drafted: ${c.referenceNumber}`);
      await loadData();
    } catch (err) {
      setError(err.message);
    }
  };

  if (!selectedProject) {
    return <div style={{ padding: '32px', color: 'var(--text-secondary)' }}>Select a project to access Phase 9 Reporting &amp; Departmental Communication.</div>;
  }

  return (
    <div style={{ flex: 1, overflowY: 'auto', padding: '24px 32px', backgroundColor: 'var(--bg-canvas)' }}>
      <div style={{ display: 'flex', justifyContent: 'space-between', alignItems: 'center', marginBottom: '20px' }}>
        <div>
          <span className="editorial-kicker" style={{ color: 'var(--color-forest-bright)' }}>
            Phase 9 · Reporting &amp; Departmental Communication
          </span>
          <h1 style={{ fontFamily: 'var(--font-display)', fontSize: '24px', margin: '4px 0', color: 'var(--text-primary)' }}>
            {selectedProject.name} — Reports, Letters &amp; Notifications
          </h1>
        </div>
        <button onClick={loadData} disabled={loading} style={{ display: 'flex', alignItems: 'center', gap: '6px', padding: '8px 14px', borderRadius: '4px', border: '1px solid var(--border-light)', backgroundColor: '#fff', fontSize: '12px', fontWeight: 600, cursor: 'pointer' }}>
          <RefreshCw size={14} /> Refresh
        </button>
      </div>

      {error && <div style={{ padding: '12px 16px', marginBottom: '16px', borderRadius: '4px', backgroundColor: '#fef2f2', border: '1px solid #fecaca', color: '#991b1b', fontSize: '13px' }}>{error}</div>}
      {notice && <div style={{ padding: '12px 16px', marginBottom: '16px', borderRadius: '4px', backgroundColor: '#f0fdf4', border: '1px solid #bbf7d0', color: '#166534', fontSize: '13px' }}>{notice}</div>}

      <div style={{ display: 'grid', gridTemplateColumns: '1fr 1fr', gap: '20px', alignItems: 'start' }}>
        {/* Left: Centralized Reporting */}
        <div style={{ display: 'flex', flexDirection: 'column', gap: '16px' }}>
          <form onSubmit={handleGenerateReport} style={{ backgroundColor: '#fff', border: '1px solid var(--border-light)', borderRadius: '8px', padding: '16px', fontSize: '12px' }}>
            <h3 style={{ margin: '0 0 10px 0', fontSize: '14px', display: 'flex', alignItems: 'center', gap: '6px' }}>
              <FileText size={15} /> Generate Authoritative Report
            </h3>
            <select value={reportType} onChange={(e) => setReportType(e.target.value)} style={{ width: '100%', padding: '7px', marginBottom: '8px', border: '1px solid var(--border-light)', borderRadius: '4px' }}>
              {REPORT_TYPES.map((t) => <option key={t} value={t}>{t}</option>)}
            </select>
            <input value={reportTitle} onChange={(e) => setReportTitle(e.target.value)} placeholder="Custom report title (optional)" style={{ width: '100%', padding: '7px', marginBottom: '8px', border: '1px solid var(--border-light)', borderRadius: '4px' }} />
            <button type="submit" style={{ width: '100%', padding: '8px', backgroundColor: 'var(--color-forest)', color: '#fff', border: 'none', borderRadius: '4px', fontWeight: 600, cursor: 'pointer' }}>
              Generate PDF Report
            </button>
          </form>

          <div style={{ backgroundColor: '#fff', border: '1px solid var(--border-light)', borderRadius: '8px', padding: '16px', fontSize: '12px' }}>
            <h4 style={{ margin: '0 0 10px 0', fontSize: '14px' }}>Generated Reports ({reports.length})</h4>
            {reports.length === 0 ? <div style={{ color: 'var(--text-secondary)' }}>No reports generated yet.</div> : reports.map((r) => (
              <div key={r.id} style={{ padding: '10px', borderBottom: '1px solid var(--border-light)' }}>
                <div style={{ fontWeight: 700 }}>{r.title} (v{r.versionNumber})</div>
                <div style={{ color: 'var(--text-secondary)', fontSize: '11px', margin: '3px 0' }}>{r.reportType} · Status: {r.reviewStatus}</div>
                <div style={{ display: 'flex', gap: '8px', marginTop: '6px' }}>
                  <a href={`${import.meta.env.VITE_API_URL || 'http://localhost:8000/api/v1'}/reports/${r.id}/download`} target="_blank" rel="noreferrer" style={{ display: 'flex', alignItems: 'center', gap: '4px', color: 'var(--color-forest)', fontWeight: 600 }}>
                    <FileDown size={13} /> PDF
                  </a>
                  {r.reviewStatus === 'DRAFT' && (
                    <button onClick={() => apiClient.submitReportForReview(r.id).then(loadData)} style={{ padding: '3px 8px', fontSize: '11px', cursor: 'pointer' }}>Submit</button>
                  )}
                  {r.reviewStatus !== 'APPROVED' && (
                    <button onClick={() => apiClient.approveEnvironmentalReport(r.id, 'Approved').then(loadData).catch((e) => setError(e.message))} style={{ padding: '3px 8px', fontSize: '11px', backgroundColor: '#15803d', color: '#fff', border: 'none', borderRadius: '4px', cursor: 'pointer' }}>
                      Approve
                    </button>
                  )}
                </div>
              </div>
            ))}
          </div>
        </div>

        {/* Right: Departments, Communications & Notifications */}
        <div style={{ display: 'flex', flexDirection: 'column', gap: '16px' }}>
          <form onSubmit={handleCreateDept} style={{ backgroundColor: '#fff', border: '1px solid var(--border-light)', borderRadius: '8px', padding: '16px', fontSize: '12px' }}>
            <h3 style={{ margin: '0 0 10px 0', fontSize: '14px' }}>Department Directory ({departments.length})</h3>
            <div style={{ display: 'grid', gridTemplateColumns: '1fr 1fr 1fr auto', gap: '6px' }}>
              <input value={deptName} onChange={(e) => setDeptName(e.target.value)} placeholder="Dept Name" required style={{ padding: '6px', border: '1px solid var(--border-light)', borderRadius: '4px' }} />
              <input value={deptCode} onChange={(e) => setDeptCode(e.target.value)} placeholder="Code" required style={{ padding: '6px', border: '1px solid var(--border-light)', borderRadius: '4px' }} />
              <input value={deptEmail} onChange={(e) => setDeptEmail(e.target.value)} placeholder="Email" style={{ padding: '6px', border: '1px solid var(--border-light)', borderRadius: '4px' }} />
              <button type="submit" style={{ padding: '6px 10px', backgroundColor: 'var(--color-forest)', color: '#fff', border: 'none', borderRadius: '4px', cursor: 'pointer' }}><Plus size={14} /></button>
            </div>
          </form>

          <form onSubmit={handleCreateComm} style={{ backgroundColor: '#fff', border: '1px solid var(--border-light)', borderRadius: '8px', padding: '16px', fontSize: '12px' }}>
            <h3 style={{ margin: '0 0 10px 0', fontSize: '14px', display: 'flex', alignItems: 'center', gap: '6px' }}>
              <Mail size={15} /> Departmental Communication Composer
            </h3>
            <select value={commDeptId} onChange={(e) => setCommDeptId(e.target.value)} required style={{ width: '100%', padding: '7px', marginBottom: '8px', border: '1px solid var(--border-light)', borderRadius: '4px' }}>
              <option value="">Select Recipient Department...</option>
              {departments.map((d) => <option key={d.id} value={d.id}>{d.name} ({d.departmentCode})</option>)}
            </select>
            <select value={commLetterType} onChange={(e) => setCommLetterType(e.target.value)} style={{ width: '100%', padding: '7px', marginBottom: '8px', border: '1px solid var(--border-light)', borderRadius: '4px' }}>
              <option value="MONITORING_REPORT">Monitoring Report</option>
              <option value="INSPECTION_REQUEST">Inspection Request</option>
              <option value="ADDITIONAL_EVIDENCE_REQUEST">Additional Evidence Request</option>
              <option value="CORRECTIVE_ACTION_INSTRUCTION">Corrective Action Instruction</option>
            </select>
            <input value={commSubject} onChange={(e) => setCommSubject(e.target.value)} required style={{ width: '100%', padding: '7px', marginBottom: '8px', border: '1px solid var(--border-light)', borderRadius: '4px' }} />
            <textarea value={commBody} onChange={(e) => setCommBody(e.target.value)} rows={2} required style={{ width: '100%', padding: '7px', marginBottom: '8px', border: '1px solid var(--border-light)', borderRadius: '4px' }} />
            <button type="submit" disabled={!commDeptId} style={{ width: '100%', padding: '8px', backgroundColor: 'var(--color-forest)', color: '#fff', border: 'none', borderRadius: '4px', fontWeight: 600, cursor: 'pointer' }}>
              Create Official Draft
            </button>
          </form>

          <div style={{ backgroundColor: '#fff', border: '1px solid var(--border-light)', borderRadius: '8px', padding: '16px', fontSize: '12px' }}>
            <h4 style={{ margin: '0 0 10px 0', fontSize: '14px' }}>Communications ({communications.length})</h4>
            {communications.map((c) => (
              <div key={c.id} style={{ padding: '8px 0', borderBottom: '1px solid var(--border-light)' }}>
                <div style={{ fontWeight: 700 }}>{c.referenceNumber} · {c.subject}</div>
                <div style={{ fontSize: '11px', color: 'var(--text-secondary)', margin: '2px 0' }}>{c.letterType} · Status: {c.status}</div>
                <div style={{ display: 'flex', gap: '6px', marginTop: '4px' }}>
                  {c.status === 'DRAFT' && <button onClick={() => apiClient.approveCommunication(c.id).then(loadData).catch((e) => setError(e.message))} style={{ padding: '3px 8px', fontSize: '11px', cursor: 'pointer' }}>Approve</button>}
                  {c.status === 'APPROVED' && <button onClick={() => apiClient.dispatchCommunication(c.id).then(loadData).catch((e) => setError(e.message))} style={{ display: 'flex', alignItems: 'center', gap: '3px', padding: '3px 8px', fontSize: '11px', backgroundColor: '#1e40af', color: '#fff', border: 'none', borderRadius: '4px', cursor: 'pointer' }}><Send size={11} /> Dispatch</button>}
                  {c.status === 'DISPATCHED' && <button onClick={() => apiClient.acknowledgeCommunication(c.id, 'Acknowledged by department').then(loadData)} style={{ display: 'flex', alignItems: 'center', gap: '3px', padding: '3px 8px', fontSize: '11px', cursor: 'pointer' }}><CheckCircle2 size={11} /> Acknowledge</button>}
                  <a href={`${import.meta.env.VITE_API_URL || 'http://localhost:8000/api/v1'}/communications/${c.id}/letter.pdf`} target="_blank" rel="noreferrer" style={{ fontSize: '11px', color: 'var(--color-forest)', fontWeight: 600 }}>Letter PDF</a>
                </div>
              </div>
            ))}
          </div>

          <div style={{ backgroundColor: '#fff', border: '1px solid var(--border-light)', borderRadius: '8px', padding: '16px', fontSize: '12px' }}>
            <h4 style={{ margin: '0 0 8px 0', fontSize: '14px', display: 'flex', alignItems: 'center', gap: '6px' }}>
              <Bell size={14} /> Notifications ({notifications.length})
            </h4>
            {notifications.length === 0 ? <div style={{ color: 'var(--text-secondary)' }}>No notifications recorded.</div> : notifications.slice(0, 6).map((n) => (
              <div key={n.id} style={{ padding: '6px 0', borderBottom: '1px solid var(--border-light)' }}>
                <div style={{ fontWeight: 600 }}>{n.title}</div>
                <div style={{ fontSize: '11px', color: 'var(--text-secondary)' }}>{n.category} · {n.message}</div>
              </div>
            ))}
          </div>
        </div>
      </div>
    </div>
  );
}
