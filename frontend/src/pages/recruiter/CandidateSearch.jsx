import { useEffect, useState } from "react";
import { Link } from "react-router-dom";
import { Notice } from "../../components/career/CareerUI";
import {
  getJobInterviewers,
  assignJobInterviewer,
  revokeJobInterviewer,
} from "../../api/recruiterApi";

function MatchGroup({ title, candidates, label, jobId, interviewers, assigned, onAssign, onRevoke }) {
  const [assignmentOverrides, setAssignmentOverrides] = useState({});
  const assignmentsByShare = Object.fromEntries(
    candidates.map((candidate) => [
      candidate.shareId,
      assignmentOverrides[candidate.shareId] ?? candidate.assignedInterviewers ?? [],
    ])
  );

  async function assignCandidate(shareId, interviewerId) {
    if (!interviewerId) return;
    const result = await onAssign(shareId, interviewerId);
    if (result) {
      setAssignmentOverrides(current => ({
        ...current,
        [shareId]: [
          ...((current[shareId] ?? assignmentsByShare[shareId] ?? []).filter(item => item.interviewerId !== result.interviewerId)),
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
      setAssignmentOverrides(current => ({
        ...current,
        [shareId]: (current[shareId] ?? assignmentsByShare[shareId] ?? []).filter(item => item.assignmentId !== assignment.assignmentId),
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
                    <strong>{candidate.matchPercentage}% required-skill profile overlap</strong>
                    <p className="career-muted">Calculated from the candidate's currently shared skill claims. This is not verified proficiency or an employability prediction.</p>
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

                <p>
                  <strong>Required-skill coverage:</strong>{" "}
                  {(candidate.matchedSkills?.length || 0)} /{" "}
                  {((candidate.matchedSkills?.length || 0) + (candidate.missingSkills?.length || 0))}{" "}
                  required skills matched
                </p>
                <p><strong>Matched required skills:</strong> {candidate.matchedSkills?.join(", ") || "None"}</p>
                <p><strong>Missing required skills:</strong> {candidate.missingSkills?.join(", ") || "No required skills missing"}</p>
                {(candidate.matchedPreferredSkills?.length > 0 || candidate.missingPreferredSkills?.length > 0) && (
                  <>
                    <p><strong>Matched preferred skills:</strong> {candidate.matchedPreferredSkills?.join(", ") || "None"}</p>
                    <p><strong>Missing preferred skills:</strong> {candidate.missingPreferredSkills?.join(", ") || "None"}</p>
                    <p className="career-muted">Preferred skills are shown separately and do not affect the required-skill match percentage.</p>
                  </>
                )}
                <p><strong>Submitted artifacts:</strong> {candidate.evidenceShared ? candidate.evidenceArtifactCount : "Not shared"}</p>
                <p><strong>Reviewed supported skills:</strong> {candidate.reviewResultsShared ? (candidate.reviewedSupportedSkills?.join(", ") || "No supported review recorded") : "Review results not shared"}</p>
                {candidate.evidenceShared && Number(candidate.evidenceArtifactCount || 0) === 0 && (
                  <Notice type="info">
                    No evidence artifacts have been submitted for this shared profile. The skill-overlap percentage reflects profile claims only; no practical skill demonstration is available to assess here.
                  </Notice>
                )}
                {!candidate.evidenceShared && (
                  <Notice type="info">
                    Evidence artifacts are not included in this share. The skill-overlap percentage reflects profile claims only; evidence cannot be assessed from this view.
                  </Notice>
                )}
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
  const [interviewerResult, setInterviewerResult] = useState(null);
  const [assigned, setAssigned] = useState({});
  const [notice, setNotice] = useState("");
  const [departmentFilter, setDepartmentFilter] = useState("");

  useEffect(() => {
    if (!jobId) return undefined;

    let active = true;
    getJobInterviewers(jobId)
      .then(items => {
        if (active) {
          setInterviewerResult({
            jobId,
            items: Array.isArray(items) ? items : [],
            error: "",
          });
        }
      })
      .catch(error => {
        if (active) {
          setInterviewerResult({
            jobId,
            items: [],
            error: error.response?.data?.message || "Could not load company interviewers. Check recruiter authorization and organization registration.",
          });
        }
      });

    return () => {
      active = false;
    };
  }, [jobId]);

  const resultMatchesJob = interviewerResult?.jobId === jobId;
  const interviewers = resultMatchesJob ? interviewerResult.items : [];
  const interviewerLoadError = resultMatchesJob ? interviewerResult.error : "";
  const loadingInterviewers = Boolean(jobId) && !resultMatchesJob;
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
      <Notice>
        Results are limited to students who actively shared their profile for this JD. Interviewer options are restricted to technical interviewers registered with the recruiter's company organization.
        The percentage is matched required skills divided by all required skills, using the candidate's currently shared skill claims. It is a profile-claim overlap measure, not verified proficiency or an employability prediction. Submitted artifacts and reviewer outcomes are displayed separately and count only when the student shares those permissions. Matching currently compares normalized canonical skill labels; it is not semantic or alias-based matching. Profiles with zero required-skill overlap are omitted from these results.
      </Notice>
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
