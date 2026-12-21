import { useState } from "react";
import { createRecruiterJob, previewJobDescriptionSkills } from "../../api/recruiterApi";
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
  const [previewError, setPreviewError] = useState("");
  const [previewing, setPreviewing] = useState(false);
  const [skillCandidates, setSkillCandidates] = useState([]);
  const [selectedCandidates, setSelectedCandidates] = useState([]);
  // Skills added by checking a candidate are tracked separately so unchecking
  // one never removes a skill the recruiter had already typed manually.
  const [autoAddedSkills, setAutoAddedSkills] = useState([]);

  async function previewSkills() {
    setPreviewing(true);
    setPreviewError("");
    setSkillCandidates([]);
    setSelectedCandidates([]);
    try {
      const result = await previewJobDescriptionSkills({
        title: title.trim(),
        description: description.trim(),
      });
      const candidates = Array.isArray(result?.candidates) ? result.candidates : [];
      setSkillCandidates(candidates);
    } catch (requestError) {
      setPreviewError(requestError.response?.data?.message ||
        requestError.response?.data?.detail ||
        "Unable to extract skill candidates. Check the job description and AI service.");
    } finally {
      setPreviewing(false);
    }
  }

  function toggleCandidate(skill) {
    const isSelected = selectedCandidates.includes(skill);

    if (isSelected) {
      setSelectedCandidates((current) =>
        current.filter((item) => item !== skill)
      );

      // Remove only values that this preview workflow itself inserted.
      // Recruiter-entered required skills are never removed by unchecking.
      const wasAutoAdded = autoAddedSkills.some(
        (item) => item.toLowerCase() === skill.toLowerCase()
      );
      if (wasAutoAdded) {
        setRequiredSkills((currentText) =>
          commaList(currentText)
            .filter((item) => item.toLowerCase() !== skill.toLowerCase())
            .join(", ")
        );
        setAutoAddedSkills((current) =>
          current.filter((item) => item.toLowerCase() !== skill.toLowerCase())
        );
      }
      return;
    }

    setSelectedCandidates((current) => [...current, skill]);

    // Selection is the human approval step. The selected canonical ESCO
    // label is automatically added to Required skills without another click.
    const alreadyPresent = commaList(requiredSkills).some(
      (item) => item.toLowerCase() === skill.toLowerCase()
    );
    if (!alreadyPresent) {
      setRequiredSkills((currentText) => {
        const existing = commaList(currentText);
        if (existing.some((item) => item.toLowerCase() === skill.toLowerCase())) {
          return currentText;
        }
        return [...existing, skill].join(", ");
      });
      setAutoAddedSkills((current) =>
        current.some((item) => item.toLowerCase() === skill.toLowerCase())
          ? current
          : [...current, skill]
      );
    }
  }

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
      setSkillCandidates([]);
      setSelectedCandidates([]);
      setAutoAddedSkills([]);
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
        <div className="career-form">
          <button
            type="button"
            className="career-button"
            disabled={previewing || !title.trim() || !description.trim()}
            onClick={previewSkills}
          >
            {previewing ? "Extracting skill candidates…" : "Extract skill candidates from JD"}
          </button>
          {previewError && <Notice type="error">{previewError}</Notice>}
          {skillCandidates.length > 0 && (
            <div className="career-card">
              <h3>Detected skill candidates ({skillCandidates.length})</h3>
              <p className="career-muted">
                These are exact ESCO label/alias matches, not automatically verified requirements.
                Review the list and select only skills that genuinely belong in this job.
                Selecting a candidate automatically adds its canonical skill label to Required skills;
                unchecking it removes only the value added by this preview. Skills you typed yourself are preserved.
                {skillCandidates.length === 100 ? " The preview displays at most 100 candidates." : ""}
              </p>
              <div className="career-form">
                {skillCandidates.map((candidate) => (
                  <label key={candidate.source_id}>
                    <input
                      type="checkbox"
                      checked={selectedCandidates.includes(candidate.skill)}
                      onChange={() => toggleCandidate(candidate.skill)}
                    />
                    {candidate.skill}
                    <span className="career-muted">
                      {" "}· {candidate.match_type === "ALIAS" ? "matched alias" : "canonical label"}
                      {" "}· {candidate.occurrence_count} occurrence(s)
                      {candidate.ambiguous_phrase && (
                        <strong> · Ambiguous alias: {candidate.ambiguous_matched_phrase}</strong>
                      )}
                    </span>
                  </label>
                ))}
              </div>
              <p className="career-muted" role="status">
                {selectedCandidates.length} skill(s) approved and added automatically to Required skills.
                Review the fields below before saving the job.
              </p>
            </div>
          )}
          {skillCandidates.length === 0 && !previewing && !previewError && (
            <p className="career-muted">Skill extraction is a reviewable preview. It does not save or modify the job.</p>
          )}
        </div>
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
