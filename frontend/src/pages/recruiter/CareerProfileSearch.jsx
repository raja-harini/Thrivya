import { useEffect, useState } from "react";
import { Link } from "react-router-dom";
import { getRecruiterJobs, getJobCandidateMatches } from "../../api/recruiterApi";
import JobList from "./JobList";
import CandidateSearch from "./CandidateSearch";
import { CareerPage, Notice } from "../../components/career/CareerUI";

export default function CareerProfileSearch() {
  const [jobs, setJobs] = useState([]);
  const [selectedJobId, setSelectedJobId] = useState("");
  const [candidates, setCandidates] = useState([]);
  const [jobsLoading, setJobsLoading] = useState(true);
  const [matchesLoading, setMatchesLoading] = useState(false);
  const [error, setError] = useState("");
  const [filters, setFilters] = useState({ minMatchPercentage: "", minEvidenceArtifacts: "", requiredEvidenceOutcome: "" });

  useEffect(() => {
    let active = true;
    async function loadInitialJobs() {
      setJobsLoading(true);
      setError("");
      try {
        const data = await getRecruiterJobs();
        if (!active) return;
        setJobs(Array.isArray(data) ? data : []);
        setSelectedJobId(data?.[0]?.id ? String(data[0].id) : "");
      } catch (requestError) {
        if (active) setError(requestError.response?.data?.message ||
          "Unable to load your job descriptions. Recruiter approval may be required.");
      } finally {
        if (active) setJobsLoading(false);
      }
    }
    loadInitialJobs();
    return () => { active = false; };
  }, []);

  useEffect(() => {
    let active = true;
    async function loadMatches() {
      if (!selectedJobId) { setCandidates([]); setMatchesLoading(false); return; }
      setMatchesLoading(true);
      setError("");
      try {
        const params = Object.fromEntries(Object.entries(filters).filter(([,v]) => v !== ""));
        const data = await getJobCandidateMatches(selectedJobId, params);
        if (active) setCandidates(data);
      } catch (requestError) {
        if (active) {
          setCandidates([]);
          setError(requestError.response?.data?.message || "Unable to load JD matches.");
        }
      } finally {
        if (active) setMatchesLoading(false);
      }
    }
    loadMatches();
    return () => { active = false; };
  }, [selectedJobId, filters]);

  return (
    <CareerPage
      title="JD-based candidate matching"
      backTo="/recruiter"
      description="Choose one of your saved job descriptions to review only the candidate profiles actively shared for that opportunity."
    >
      <Notice>
        Thrivya does not provide a public student directory. Candidate matching is limited to active shares for the selected JD. Profile and evidence access are independently authorized and scoped.
      </Notice>
      <div className="career-actions">
        <Link className="career-button" to="/recruiter/jobs">Manage / create job descriptions</Link>
      </div>
      {error && !selectedJobId && <Notice type="error">{error}</Notice>}
      {jobsLoading ? <section className="career-card"><Notice>Loading your JDs…</Notice></section> :
        <JobList jobs={jobs} selectedJobId={selectedJobId} onSelect={setSelectedJobId} />}
      {selectedJobId && <section className="career-card"><h2>Evidence-aware filters</h2><p className="career-muted">Filters use only evidence and review results the student explicitly shared for this JD.</p><div className="career-actions"><label>Minimum JD match %<input type="number" min="0" max="100" value={filters.minMatchPercentage} onChange={e=>setFilters(v=>({...v,minMatchPercentage:e.target.value}))}/></label><label>Minimum submitted artifacts<input type="number" min="0" value={filters.minEvidenceArtifacts} onChange={e=>setFilters(v=>({...v,minEvidenceArtifacts:e.target.value}))}/></label><label>Review outcome<select value={filters.requiredEvidenceOutcome} onChange={e=>setFilters(v=>({...v,requiredEvidenceOutcome:e.target.value}))}><option value="">Any / not filtered</option><option value="SUPPORTED">Supported</option><option value="PARTIALLY_SUPPORTED">Partially supported</option><option value="INSUFFICIENT">Insufficient</option><option value="NEEDS_REVIEW">Needs review</option><option value="CONTRADICTED">Contradicted</option></select></label></div></section>}
      <CandidateSearch candidates={candidates} loading={matchesLoading} error={error} jobId={selectedJobId} />
    </CareerPage>
  );
}
