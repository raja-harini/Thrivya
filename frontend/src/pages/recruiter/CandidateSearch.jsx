import { useEffect, useState } from "react";
import { Link } from "react-router-dom";
import { Notice } from "../../components/career/CareerUI";
import {
  getJobInterviewers,
  assignJobInterviewer,
  revokeJobInterviewer,
} from "../../api/recruiterApi";

function MatchGroup({ title, candidates, label, jobId, interviewers, assigned, onAssign, onRevoke }) {
  const [assignmentsByShare, setAssignmentsByShare] = useState({});

  useEffect(() => {
    const next = {};
    for (const candidate of candidates) {
      next[candidate.shareId] = candidate.assignedInterviewers || [];
    }
    setAssignmentsByShare(next);
  }, [candidates]);

  async function assignCandidate(shareId, interviewerId) {
    if (!interviewerId) return;
    const result = await onAssign(shareId, interviewerId);
    if (result) {
      setAssignmentsByShare(current => ({
        ...current,
        [shareId]: [
          ...(current[shareId] || []).filter(item => item.interviewerId !== result.interviewerId),
          {
            assignmentId: result.assignmentId,
            interviewerId: result.interviewerId,
            interviewerName: result.interviewerName,
            status: "ASSIGNED",
          },
        ],
      }));
    }
  }

  async function revokeCandidate(shareId, assignment) {
    const result = await onRevoke(shareId, assignment.assignmentId);
    if (result) {
      setAssignmentsByShare(current => ({
        ...current,
        [shareId]: (current[shareId] || []).filter(item => item.assignmentId !== assignment.assignmentId),
      }));
    }
  }

  return (
    <section className="career-card">
      <h2>{title} ({candidates.length})</h2>
      {!candidates.length ? (
        <p className="career-muted">No {label.toLowerCase()} were found for this JD among profiles actively shared for this opportunity.</p>
      ) : (
        <div className="career-list">
          {candidates.map(candidate => {
            const assignments = assignmentsByShare[candidate.shareId] || [];
            const selected = assigned[candidate.shareId] || (assignments[0] ? String(assignments[0].interviewerId) : "");
            return (
              <article className="career-card" key={candidate.shareId}>
                <div className="career-row">
                  <div>
                    <h3>{candidate.candidateName || "Shared candidate"}</h3>
                    <p className="career-muted">{candidate.targetRole || "Target role not recorded"}</p>
                    <strong>{candidate.matchPercentage}% JD skill match</strong>
                  </div>
                  <label style={{ minWidth: 240 }}>
                    Assign interviewer
                    <select value={selected} onChange={event => assignCandidate(candidate.shareId, event.target.value)}>
                      <option value="">Select organization interviewer</option>
                      {interviewers.map(interviewer => (
                        <option key={interviewer.id} value={interviewer.id}>
                          {interviewer.name}{interviewer.department ? ` — ${interviewer.department}` : ""}
                        </option>
                      ))}
                    </select>
                  </label>
                </div>

                {assignments.length > 0 && (
                  <div className="career-card">
                    <h4>Assigned interviewers</h4>
                    <div className="career-list">
                      {assignments.map(assignment => (
                        <div className="career-row" key={assignment.assignmentId}>
                          <span><strong>{assignment.interviewerName}</strong> <span className="career-muted">· Active</span></span>
                          <button type="button" className="career-button" onClick={() => revokeCandidate(candidate.shareId, assignment)}>
                            Revoke access
                          </button>
                        </div>
                      ))}
                    </div>
                  </div>
                )}

                <p><strong>Matched required skills:</strong> {candidate.matchedSkills?.join(", ") || "None"}</p>
                <p><strong>Missing required skills:</strong> {candidate.missingSkills?.join(", ") || "No required skills missing"}</p>
                <p><strong>Submitted artifacts:</strong> {candidate.evidenceShared ? candidate.evidenceArtifactCount : "Not shared"}</p>
                <p><strong>Reviewed supported skills:</strong> {candidate.reviewResultsShared ? (candidate.reviewedSupportedSkills?.join(", ") || "No supported review recorded") : "Review results not shared"}</p>
                <p className="career-muted">Access: active share for this job opportunity. Profile and evidence permissions are rechecked on open.</p>
                <Link className="career-button" to={`/recruiter/career-evidence/shared/${candidate.shareId}?jobId=${jobId}`}>Open permitted profile</Link>
              </article>
            );
          })}
        </div>
      )}
    </section>
  );
}

export default function CandidateSearch({ candidates = { exactMatches: [], partialMatches: [] }, loading, error, jobId }) {
  const [interviewers, setInterviewers] = useState([]);
  const [assigned, setAssigned] = useState({});
  const [notice, setNotice] = useState("");
  const [departmentFilter, setDepartmentFilter] = useState("");
  const [interviewerLoadError, setInterviewerLoadError] = useState("");
  const [loadingInterviewers, setLoadingInterviewers] = useState(false);

  useEffect(() => {
    let active = true;
    if (!jobId) {
      setInterviewers([]);
      setInterviewerLoadError("");
      return undefined;
    }
    setLoadingInterviewers(true);
    setInterviewerLoadError("");
    getJobInterviewers(jobId)
      .then(items => { if (active) setInterviewers(Array.isArray(items) ? items : []); })
      .catch(error => {
        if (active) {
          setInterviewers([]);
          setInterviewerLoadError(error.response?.data?.message || "Could not load company interviewers. Check recruiter authorization and organization registration.");
        }
      })
      .finally(() => { if (active) setLoadingInterviewers(false); });
    return () => { active = false; };
  }, [jobId]);

  const departments = [...new Set(interviewers.map(item => item.department).filter(Boolean))].sort();
  const visibleInterviewers = departmentFilter ? interviewers.filter(item => item.department === departmentFilter) : interviewers;

  async function assign(shareId, interviewerId) {
    try {
      const result = await assignJobInterviewer(jobId, shareId, interviewerId);
      setAssigned(current => ({ ...current, [shareId]: String(interviewerId) }));
      setNotice(`Assigned ${result.interviewerName} to this candidate.`);
      return result;
    } catch (error) {
      setNotice(error.response?.data?.message || "Unable to assign interviewer");
      return null;
    }
  }

  async function revoke(shareId, assignmentId) {
    try {
      const result = await revokeJobInterviewer(jobId, shareId, assignmentId);
      setNotice(`Interviewer access revoked for ${result.interviewerName}.`);
      setAssigned(current => {
        const next = { ...current };
        delete next[shareId];
        return next;
      });
      return result;
    } catch (error) {
      setNotice(error.response?.data?.message || "Unable to revoke interviewer access");
      return null;
    }
  }

  if (!jobId) return <section className="career-card"><Notice>Select a saved JD to view matching shared profiles.</Notice></section>;
  if (loading) return <section className="career-card"><Notice>Matching profiles actively shared for this JD…</Notice></section>;
  if (error) return <section className="career-card"><Notice type="error">{error}</Notice></section>;

  const exact = candidates.exactMatches || [];
  const partial = candidates.partialMatches || [];
  return (
    <div className="career-list">
      <Notice>Results are limited to students who actively shared their profile for this JD. Interviewer options are restricted to technical interviewers registered with the recruiter's company organization.</Notice>
      {notice && <Notice>{notice}</Notice>}
      {loadingInterviewers && <Notice>Loading technical interviewers registered under your company…</Notice>}
      {interviewerLoadError && <Notice type="error">{interviewerLoadError}</Notice>}
      {!loadingInterviewers && !interviewerLoadError && interviewers.length === 0 && <Notice type="info">No technical interviewers are registered under this hiring organization's name yet. Confirm their account role and organization name in the database.</Notice>}
      {departments.length > 0 && (
        <label className="career-card">
          Filter interviewers by department
          <select value={departmentFilter} onChange={event => setDepartmentFilter(event.target.value)}>
            <option value="">All company interviewers</option>
            {departments.map(department => <option key={department} value={department}>{department}</option>)}
          </select>
        </label>
      )}
      <MatchGroup title="Exact Matches" candidates={exact} label="exact matches" jobId={jobId} interviewers={visibleInterviewers} assigned={assigned} onAssign={assign} onRevoke={revoke} />
      <MatchGroup title="Partial Matches" candidates={partial} label="partial matches" jobId={jobId} interviewers={visibleInterviewers} assigned={assigned} onAssign={assign} onRevoke={revoke} />
    </div>
  );
}
