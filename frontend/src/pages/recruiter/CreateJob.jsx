import { useState } from "react";
import { createRecruiterJob } from "../../api/recruiterApi";
import { Notice } from "../../components/career/CareerUI";

function commaList(value) {
  return value.split(",").map((item) => item.trim()).filter(Boolean);
}

export default function CreateJob({ onCreated }) {
  const [companyName, setCompanyName] = useState("");
  const [title, setTitle] = useState("");
  const [description, setDescription] = useState("");
  const [requiredSkills, setRequiredSkills] = useState("");
  const [preferredSkills, setPreferredSkills] = useState("");
  const [experienceLevel, setExperienceLevel] = useState("");
  const [saving, setSaving] = useState(false);
  const [error, setError] = useState("");

  async function submit(event) {
    event.preventDefault();
    setSaving(true);
    setError("");
    try {
      const job = await createRecruiterJob({
        companyName: companyName.trim(),
        title: title.trim(),
        description: description.trim(),
        requiredSkills: commaList(requiredSkills),
        preferredSkills: commaList(preferredSkills),
        experienceLevel: experienceLevel.trim() || null,
      });
      setCompanyName("");
      setTitle("");
      setDescription("");
      setRequiredSkills("");
      setPreferredSkills("");
      setExperienceLevel("");
      onCreated?.(job);
    } catch (requestError) {
      setError(requestError.response?.data?.message ||
        "Unable to save the job description. Confirm recruiter approval and try again.");
    } finally {
      setSaving(false);
    }
  }

  return (
    <section className="career-card">
      <h2>Post a job description</h2>
      <p className="career-muted">Create a JD under your approved recruiter account. Students see the company and opportunity and can choose to share for this role.</p>
      {error && <Notice type="error">{error}</Notice>}
      <form className="career-form" onSubmit={submit}>
        <label>Company / hiring organization name
          <input value={companyName} onChange={(e) => setCompanyName(e.target.value)} maxLength={180} required />
        </label>
        <label>Job title
          <input value={title} onChange={(e) => setTitle(e.target.value)} maxLength={180} required />
        </label>
        <label>Job description
          <textarea value={description} onChange={(e) => setDescription(e.target.value)} rows={5} maxLength={12000} required />
        </label>
        <label>Required skills (comma-separated)
          <input value={requiredSkills} onChange={(e) => setRequiredSkills(e.target.value)} placeholder="Java, SQL, Spring Boot, REST API" required />
        </label>
        <label>Preferred skills (optional, comma-separated)
          <input value={preferredSkills} onChange={(e) => setPreferredSkills(e.target.value)} placeholder="Docker, AWS" />
        </label>
        <label>Experience level (optional)
          <input value={experienceLevel} onChange={(e) => setExperienceLevel(e.target.value)} placeholder="Entry-level / Fresher" maxLength={100} />
        </label>
        <button className="career-button" disabled={saving}>{saving ? "Saving…" : "Save job description"}</button>
      </form>
    </section>
  );
}
