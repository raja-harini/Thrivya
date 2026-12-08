import { Notice } from "../../components/career/CareerUI";

export default function JobList({ jobs = [], selectedJobId, onSelect }) {
  if (!jobs.length) {
    return <section className="career-card"><Notice>No job descriptions yet. Create one to start JD-based matching.</Notice></section>;
  }
  return (
    <section className="career-card">
      <h2>Your job descriptions</h2>
      <label>Select a JD
        <select value={selectedJobId || ""} onChange={(event) => onSelect(event.target.value)} required>
          <option value="">Choose a job description</option>
          {jobs.map((job) => <option key={job.id} value={job.id}>{job.companyName ? `${job.companyName} — ` : ""}{job.title}</option>)}
        </select>
      </label>
      {selectedJobId && jobs.find((job) => String(job.id) === String(selectedJobId)) && (
        <p className="career-muted">
          Required skills: {jobs.find((job) => String(job.id) === String(selectedJobId)).requiredSkills?.join(", ")}
        </p>
      )}
    </section>
  );
}
