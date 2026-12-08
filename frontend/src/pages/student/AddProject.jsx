import { useMemo, useState } from "react";
import { useNavigate } from "react-router-dom";
import { createManualProject } from "../../api/studentApi";

const MAX_SKILLS = 15;

function parseSkills(text) {
  const seen = new Set();
  const skills = [];

  text
    .split(/[,\n]+/)
    .map((value) => value.trim().replace(/\s+/g, " "))
    .filter(Boolean)
    .forEach((value) => {
      const key = value.toLowerCase();

      if (!seen.has(key)) {
        seen.add(key);
        skills.push(value);
      }
    });

  return skills;
}

export default function AddProject() {
  const navigate = useNavigate();

  const [form, setForm] = useState({
    title: "",
    studentDescription: "",
    skillsText: "",
    githubUrl: "",
    liveDemoUrl: "",
    evidenceText: "",
    status: "IN_PROGRESS",
  });

  const [error, setError] = useState("");
  const [fieldErrors, setFieldErrors] = useState({});
  const [submitting, setSubmitting] = useState(false);

  const skills = useMemo(
    () => parseSkills(form.skillsText),
    [form.skillsText]
  );

  function handleChange(event) {
    const { name, value } = event.target;

    setForm((previous) => ({
      ...previous,
      [name]: value,
    }));
  }

  async function handleSubmit(event) {
    event.preventDefault();

    if (submitting) {
      return;
    }

    setError("");
    setFieldErrors({});

    if (skills.length === 0) {
      setError("Add at least one skill used in this project.");
      return;
    }

    if (skills.length > MAX_SKILLS) {
      setError(`Add at most ${MAX_SKILLS} skills.`);
      return;
    }

    setSubmitting(true);

    try {
      const result = await createManualProject({
        title: form.title.trim(),
        studentDescription: form.studentDescription.trim(),
        skills,
        githubUrl: form.githubUrl.trim(),
        liveDemoUrl: form.liveDemoUrl.trim(),
        evidenceText: form.evidenceText.trim(),
        status: form.status,
      });

      navigate("/student/my-projects", {
        replace: true,
        state: {
          message: `"${result.title}" was added to My Projects.`,
        },
      });
    } catch (requestError) {
      const data = requestError.response?.data;

      setError(data?.message || "Unable to add this project");
      setFieldErrors(data?.errors || {});
      setSubmitting(false);
    }
  }

  return (
    <main style={styles.page}>
      <section style={styles.card}>
        <button onClick={() => navigate("/student/my-projects")}>
          Back to My Projects
        </button>

        <h1>Add a project</h1>

        <p style={styles.muted}>
          Add a project you built outside Thrivya's suggestions. Enter
          only work you actually did. Evidence you submit is stored as
          submitted and stays unreviewed until a reviewer checks it.
        </p>

        {error && <p style={styles.error}>{error}</p>}

        {Object.keys(fieldErrors).length > 0 && (
          <ul style={styles.errorList}>
            {Object.entries(fieldErrors).map(([field, text]) => (
              <li key={field}>{text}</li>
            ))}
          </ul>
        )}

        <form onSubmit={handleSubmit}>
          <label htmlFor="title">Project title</label>
          <input
            id="title"
            name="title"
            value={form.title}
            onChange={handleChange}
            maxLength={150}
            required
            style={styles.input}
          />

          <label htmlFor="studentDescription">
            What did you build? What was your part?
          </label>
          <textarea
            id="studentDescription"
            name="studentDescription"
            value={form.studentDescription}
            onChange={handleChange}
            rows={5}
            minLength={20}
            maxLength={3000}
            required
            placeholder="Example: Built a task-management REST API with Spring Boot and PostgreSQL. I wrote the controllers, validation, and database layer."
            style={styles.input}
          />

          <label htmlFor="skillsText">
            Skills used (separate with commas)
          </label>
          <input
            id="skillsText"
            name="skillsText"
            value={form.skillsText}
            onChange={handleChange}
            required
            placeholder="Java, Spring Boot, PostgreSQL, Docker"
            style={styles.input}
          />

          {skills.length > 0 && (
            <div style={styles.chips}>
              {skills.map((skill) => (
                <span key={skill} style={styles.chip}>
                  {skill}
                </span>
              ))}
              <small style={styles.muted}>
                {skills.length}/{MAX_SKILLS}
              </small>
            </div>
          )}

          <label htmlFor="githubUrl">
            GitHub repository URL (optional)
          </label>
          <input
            id="githubUrl"
            type="url"
            name="githubUrl"
            value={form.githubUrl}
            onChange={handleChange}
            placeholder="https://github.com/your-name/project"
            style={styles.input}
          />

          <label htmlFor="liveDemoUrl">
            Live demo URL (optional)
          </label>
          <input
            id="liveDemoUrl"
            type="url"
            name="liveDemoUrl"
            value={form.liveDemoUrl}
            onChange={handleChange}
            placeholder="https://your-demo-url.com"
            style={styles.input}
          />

          <label htmlFor="evidenceText">
            Evidence details (optional)
          </label>
          <textarea
            id="evidenceText"
            name="evidenceText"
            value={form.evidenceText}
            onChange={handleChange}
            rows={4}
            maxLength={3000}
            placeholder="Example: Dockerfile in the repository, README setup steps, Postman collection tested locally."
            style={styles.input}
          />

          <label htmlFor="status">Project status</label>
          <select
            id="status"
            name="status"
            value={form.status}
            onChange={handleChange}
            style={styles.input}
          >
            <option value="IN_PROGRESS">In progress</option>
            <option value="EVIDENCE_SUBMITTED">
              Evidence submitted
            </option>
            <option value="COMPLETED">Completed</option>
          </select>

          <p style={styles.hint}>
            "Evidence submitted" and "Completed" need a repository URL,
            a demo URL, or evidence details.
          </p>

          <button
            type="submit"
            disabled={submitting}
            style={styles.primaryButton}
          >
            {submitting ? "Adding project..." : "Add project"}
          </button>
        </form>
      </section>
    </main>
  );
}

const styles = {
  page: {
    minHeight: "100vh",
    padding: "32px",
    background: "#f4f7fb",
  },
  card: {
    maxWidth: "760px",
    margin: "0 auto",
    padding: "32px",
    background: "white",
    borderRadius: "18px",
  },
  muted: {
    color: "#64748b",
  },
  hint: {
    color: "#64748b",
    fontSize: "13px",
  },
  input: {
    display: "block",
    width: "100%",
    margin: "8px 0 18px",
    padding: "12px",
    border: "1px solid #cbd5e1",
    borderRadius: "8px",
    fontSize: "15px",
    boxSizing: "border-box",
  },
  chips: {
    display: "flex",
    flexWrap: "wrap",
    alignItems: "center",
    gap: "8px",
    margin: "-6px 0 18px",
  },
  chip: {
    padding: "5px 10px",
    borderRadius: "14px",
    background: "#dbeafe",
    color: "#1d4ed8",
    fontSize: "13px",
    fontWeight: 600,
  },
  primaryButton: {
    padding: "12px 20px",
    border: "none",
    borderRadius: "8px",
    background: "#2563eb",
    color: "white",
    cursor: "pointer",
  },
  error: {
    padding: "10px",
    background: "#fee2e2",
    color: "#991b1b",
    borderRadius: "8px",
  },
  errorList: {
    padding: "10px 10px 10px 28px",
    background: "#fee2e2",
    color: "#991b1b",
    borderRadius: "8px",
  },
};