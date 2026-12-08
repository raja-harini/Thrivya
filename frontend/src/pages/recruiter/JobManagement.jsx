import { useEffect, useState } from "react";
import { Link } from "react-router-dom";
import { getRecruiterJobs } from "../../api/recruiterApi";
import CreateJob from "./CreateJob";
import { CareerPage, Notice } from "../../components/career/CareerUI";

export default function JobManagement() {
  const [jobs, setJobs] = useState([]);
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState("");

  useEffect(() => {
    let active = true;
    async function loadJobs() {
      setLoading(true);
      setError("");
      try {
        const data = await getRecruiterJobs();
        if (active) setJobs(Array.isArray(data) ? data : []);
      } catch (requestError) {
        if (active) setError(
          requestError.response?.data?.message ||
          "Unable to load your job descriptions. Recruiter approval may be required."
        );
      } finally {
        if (active) setLoading(false);
      }
    }
    loadJobs();
    return () => { active = false; };
  }, []);

  function handleCreated(job) {
    setJobs((previous) => [job, ...previous.filter((item) => String(item.id) !== String(job.id))]);
  }

  return (
    <CareerPage
      title="Job description management"
      backTo="/recruiter"
      description="Create and maintain the opportunities that students can choose to share their career profiles for."
    >
      <Notice>
        Students see the company and opportunity and can independently choose whether to share for a role. Creating a JD does not grant access to student profiles.
      </Notice>
      <CreateJob onCreated={handleCreated} />
      <section className="career-card">
        <div className="career-row">
          <div>
            <h2>Your job descriptions</h2>
            <p className="career-muted">Manage your saved opportunities here. Candidate matching is on a separate page.</p>
          </div>
          <Link className="career-button" to="/recruiter/career-evidence">Go to JD matching</Link>
        </div>
        {loading ? <Notice>Loading your JDs…</Notice> :
          error ? <Notice type="error">{error}</Notice> :
          !jobs.length ? <Notice>No job descriptions yet. Create one above to start JD-based matching.</Notice> :
          <div className="career-list">
            {jobs.map((job) => (
              <article className="career-card" key={job.id}>
                <h3>{job.companyName ? `${job.companyName} — ` : ""}{job.title}</h3>
                {job.experienceLevel && <p className="career-muted">Experience: {job.experienceLevel}</p>}
                <p><strong>Required skills:</strong> {job.requiredSkills?.join(", ") || "Not specified"}</p>
                {job.preferredSkills?.length > 0 && <p><strong>Preferred skills:</strong> {job.preferredSkills.join(", ")}</p>}
                <Link className="career-button" to="/recruiter/career-evidence">Find shared candidates</Link>
              </article>
            ))}
          </div>
        }
      </section>
    </CareerPage>
  );
}
