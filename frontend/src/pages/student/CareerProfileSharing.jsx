import { useEffect, useState } from "react";
import useCareerQuery from "../../hooks/useCareerQuery";
import {
  careerErrorMessage,
  createCareerProfileShare,
  revokeCareerProfileShare,
  fetchShareableOpportunities,
} from "../../api/careerEvidenceApi";
import {
  CareerPage,
  Notice,
  QueryState,
  StatusBadge,
} from "../../components/career/CareerUI";
import { formatDate } from "../../components/career/CareerUtils";

export default function CareerProfileSharing() {
  const query = useCareerQuery(
    "/student/career-profile/shares"
  );

  const [opportunities, setOpportunities] = useState([]);
  const [opportunitiesLoading, setOpportunitiesLoading] = useState(true);
  const [form, setForm] = useState({
    jobDescriptionId: "",
    days: "7",
    shareSkillClaims: true,
    shareEvidenceArtifacts: false,
    shareReviewResults: false,
  });

  const [busy, setBusy] = useState(false);
  const [error, setError] = useState("");
  const [message, setMessage] = useState("");

  // Resolve the selected JD from the approved, open opportunities returned
  // by the backend. The dropdown intentionally displays only company + role.
  const selectedOpportunity = opportunities.find(
    (job) => String(job.id) === String(form.jobDescriptionId)
  );

  useEffect(() => {
    let active = true;
    fetchShareableOpportunities().then((data) => { if (active) setOpportunities(data || []); })
      .catch((err) => { if (active) setError(careerErrorMessage(err)); })
      .finally(() => { if (active) setOpportunitiesLoading(false); });
    return () => { active = false; };
  }, []);

  function change(event) {
    const { name, value, type, checked } = event.target;

    setForm((previous) => {
      const next = {
        ...previous,
        [name]: type === "checkbox" ? checked : value,
      };

      if (name === "shareSkillClaims" && !checked) {
        next.shareEvidenceArtifacts = false;
        next.shareReviewResults = false;
      }

      return next;
    });
  }

  async function submit(event) {
    event.preventDefault();
    setError("");
    setMessage("");

    if (!form.shareSkillClaims) {
      setError("Enable skill-claim sharing before creating a grant.");
      return;
    }

    if (!form.jobDescriptionId) {
      setError("Select a company job opportunity before sharing.");
      return;
    }

    setBusy(true);

    try {
      const expiresAt = new Date(
        Date.now() + Number(form.days) * 24 * 60 * 60 * 1000
      ).toISOString();

      const saved = await createCareerProfileShare({
        jobDescriptionId: Number(form.jobDescriptionId),
        expiresAt,
        shareSkillClaims: form.shareSkillClaims,
        shareEvidenceArtifacts: form.shareEvidenceArtifacts,
        shareReviewResults: form.shareReviewResults,
      });

      setMessage(`Sharing grant #${saved.shareId} created.`);
      query.reload();
    } catch (requestError) {
      setError(careerErrorMessage(requestError));
    } finally {
      setBusy(false);
    }
  }

  async function revoke(shareId) {
    if (!window.confirm("Revoke this recruiter's access?")) {
      return;
    }

    setBusy(true);
    setError("");
    setMessage("");

    try {
      await revokeCareerProfileShare(shareId);
      setMessage("Sharing permission revoked.");
      query.reload();
    } catch (requestError) {
      setError(careerErrorMessage(requestError));
    } finally {
      setBusy(false);
    }
  }

  return (
    <CareerPage
      title="Recruiter sharing permissions"
      backTo="/student/career-evidence"
      description="Choose which parts of your current profile an approved recruiter can access."
    >
      <Notice type="warning">
        Company name is displayed from the job posting. In this test build, recruiter-account approval does not independently verify the company's legal identity or recruiter employment. Check the company/JD before sharing.
      </Notice>

      <Notice type="warning">
        Sharing covers current permitted profile content, including
        later updates during the grant period. Revoking access blocks
        future requests but cannot erase material already copied.
      </Notice>

      <Notice type="error">{error}</Notice>
      <Notice type="success">{message}</Notice>

      <section className="career-card">
        <h2>Create or replace sharing permission</h2>

        <p className="career-muted">
          Choose the company name and job opportunity. Your profile is shared for this specific JD with its approved recruiter account; you do not need a recruiter's personal details or database ID.
        </p>

        <form className="career-form" onSubmit={submit}>
          <label>Company and job opportunity
            <select name="jobDescriptionId" required value={form.jobDescriptionId} onChange={change}>
              <option value="">{opportunitiesLoading ? "Loading opportunities…" : "Select a company / JD"}</option>
              {opportunities.map((job) => (
                <option key={job.id} value={job.id}>
                  {job.companyName} — {job.title}
                </option>
              ))}
            </select>
          </label>

          {!opportunitiesLoading && opportunities.length === 0 && (
            <Notice>
              No approved, open job opportunities are currently available to share with.
            </Notice>
          )}

          {selectedOpportunity && (
            <section className="career-card" aria-live="polite">
              <h3>Job description details</h3>
              <div className="career-row">
                <div>
                  <p className="career-muted">Company</p>
                  <strong>{selectedOpportunity.companyName || "Company not specified"}</strong>
                </div>
                <div>
                  <p className="career-muted">Job title</p>
                  <strong>{selectedOpportunity.title || "Role not specified"}</strong>
                </div>
              </div>

              <h4>Job description</h4>
              <p className="career-prewrap">
                {selectedOpportunity.description || "No job description was provided."}
              </p>

              <h4>Required skills</h4>
              {selectedOpportunity.requiredSkills?.length ? (
                <ul>
                  {selectedOpportunity.requiredSkills.map((skill) => (
                    <li key={skill}>{skill}</li>
                  ))}
                </ul>
              ) : (
                <p className="career-muted">No required skills listed.</p>
              )}

              <h4>Preferred skills</h4>
              {selectedOpportunity.preferredSkills?.length ? (
                <ul>
                  {selectedOpportunity.preferredSkills.map((skill) => (
                    <li key={skill}>{skill}</li>
                  ))}
                </ul>
              ) : (
                <p className="career-muted">No preferred skills listed.</p>
              )}

              <h4>Experience level</h4>
              <p>{selectedOpportunity.experienceLevel || "Not specified"}</p>

              <p className="career-muted">
                Only the company and role appear in the selector. These details are shown here so you can review the full saved JD before sharing your profile.
              </p>
            </section>
          )}

          <label>
            Access duration in days
            <input
              name="days"
              type="number"
              min="1"
              max="30"
              step="1"
              required
              value={form.days}
              onChange={change}
            />
          </label>

          <label className="career-check">
            <input
              type="checkbox"
              name="shareSkillClaims"
              checked={form.shareSkillClaims}
              onChange={change}
            />
            Share skill claims
          </label>

          <label className="career-check">
            <input
              type="checkbox"
              name="shareEvidenceArtifacts"
              checked={form.shareEvidenceArtifacts}
              disabled={!form.shareSkillClaims}
              onChange={change}
            />
            Share supporting artifact references
          </label>

          <label className="career-check">
            <input
              type="checkbox"
              name="shareReviewResults"
              checked={form.shareReviewResults}
              disabled={!form.shareSkillClaims}
              onChange={change}
            />
            Share scoped review results
          </label>

          <button className="career-button" disabled={busy}>
            {busy ? "Saving…" : "Create sharing permission"}
          </button>
        </form>
      </section>

      <section className="career-card">
        <h2>Sharing history</h2>

        <QueryState loading={query.loading} error={query.error} />

        {query.data?.length === 0 && (
          <p>No profile-sharing grants yet.</p>
        )}

        {query.data?.map((share) => (
          <article className="career-skill" key={share.shareId}>
            <div className="career-row">
              <h3>
                {share.companyName ? `${share.companyName} — ${share.jobTitle || "Job opportunity"}` : "Job opportunity share"}
              </h3>
              <StatusBadge value={share.status} />
            </div>

            <p>Grant #{share.shareId}</p>
            <p>Shared opportunity: {share.companyName || "Company not recorded"} — {share.jobTitle || "Job title not recorded"}</p>
            <p>Created: {formatDate(share.createdAt)}</p>
            <p>Expires: {formatDate(share.expiresAt)}</p>

            <ul>
              <li>
                Claims: {share.shareSkillClaims ? "Shared" : "Hidden"}
              </li>
              <li>
                Artifacts:{" "}
                {share.shareEvidenceArtifacts ? "Shared" : "Hidden"}
              </li>
              <li>
                Reviews:{" "}
                {share.shareReviewResults ? "Shared" : "Hidden"}
              </li>
            </ul>

            {share.active && (
              <button
                className="career-button career-button-danger"
                disabled={busy}
                onClick={() => revoke(share.shareId)}
              >
                Revoke access
              </button>
            )}
          </article>
        ))}
      </section>
    </CareerPage>
  );
}