import { SafeExternalLink } from "./CareerUI";
import { formatDate } from "./CareerUtils";

export default function CareerContextSections({ context }) {
  if (!context) {
    return (
      <section className="career-card">
        <h2>Career context</h2>
        <p>Career context is not available in this view.</p>
      </section>
    );
  }

  const profileSkills = groupProfileSkills(context.profileSkills ?? []);
  const projects = context.projects ?? [];
  const plannedProjects = projects.filter((project) =>
    ["SELECTED", "SUGGESTED"].includes(project.status)
  );
  const activeProjects = projects.filter((project) =>
    !["SELECTED", "SUGGESTED"].includes(project.status)
  );
  const progressUpdates = context.progressUpdates ?? [];
  const roleRequirementCoverage = context.roleRequirementCoverage ?? [];

  return (
    <>
      <section className="career-card">
        <h2>Skills in my profile (self-reported)</h2>
        <p className="career-muted">
          These records come from your resume or profile input. Extraction
          confidence means the system detected a skill mention; it is not a
          proficiency score or independent verification.
        </p>
        {profileSkills.length === 0 ? (
          <p>No profile skills yet.</p>
        ) : (
          <div className="career-grid">
            {profileSkills.map((group) => (
              <article className="career-skill" key={group.skillName}>
                <h3>{group.skillName}</h3>
                <ul>
                  {group.records.map((skill, index) => (
                    <li key={`${skill.source}-${index}`}>
                      <strong>Source:</strong> {skill.source || "Not specified"}
                      {skill.extractionConfidence != null && (
                        <>
                          {" · "}Extraction confidence:{" "}
                          {Math.round(skill.extractionConfidence * 100)}%
                        </>
                      )}
                      {skill.evidenceText && (
                        <p className="career-prewrap">{skill.evidenceText}</p>
                      )}
                    </li>
                  ))}
                </ul>
              </article>
            ))}
          </div>
        )}
      </section>

      <section className="career-card">
        <h2>Projects and personal contributions</h2>
        <p className="career-muted">
          Project descriptions and links are student-provided unless a
          separate review is explicitly shown.
        </p>
        {projects.length === 0 ? (
          <p>No projects selected or saved in My Projects.</p>
        ) : (
          <>
            <h3>Completed or in-progress projects</h3>
            {activeProjects.length === 0 ? (
              <p>No completed or in-progress projects are recorded.</p>
            ) : (
              <div className="career-grid">
                {activeProjects.map((project) => (
                  <ProjectCard project={project} key={project.projectId} />
                ))}
              </div>
            )}
            <h3>Selected or planned projects</h3>
            {plannedProjects.length === 0 ? (
              <p>No selected or planned projects.</p>
            ) : (
              <div className="career-grid">
                {plannedProjects.map((project) => (
                  <ProjectCard project={project} key={project.projectId} />
                ))}
              </div>
            )}
          </>
        )}
      </section>

      <section className="career-card">
        <h2>Learning progress (self-reported)</h2>
        <p className="career-muted">
          Latest saved learning updates. These do not become reviewed skill
          evidence automatically.
        </p>
        {progressUpdates.length === 0 ? (
          <p>No progress updates yet. Add a learning update to see it here.</p>
        ) : (
          <div className="career-grid">
            {progressUpdates.map((update, index) => (
              <article
                className="career-skill"
                key={`${update.skillName}-${update.createdAt}-${index}`}
              >
                <strong>{update.skillName || "General update"}</strong>
                <p className="career-prewrap">{update.updateText}</p>
                {update.reportedLevel != null && (
                  <p>Self-reported level: {Math.round(update.reportedLevel * 100)}%</p>
                )}
                {update.createdAt && (
                  <p className="career-muted">
                    {formatDate(update.createdAt)}
                  </p>
                )}
              </article>
            ))}
          </div>
        )}
      </section>

      <section className="career-card">
        <h2>Profile-based role skill gaps</h2>
        <p className="career-muted">
          Calculated from saved profile skill data and the selected role's
          configured requirements. This is separate from reviewed evidence
          coverage and is not a verified proficiency score.
        </p>
        {roleRequirementCoverage.length === 0 ? (
          <p>No saved skill-gap analysis for the selected role yet.</p>
        ) : (
          <div className="career-grid">
            {roleRequirementCoverage.map((gap, index) => (
              <article className="career-skill" key={`${gap.skillName}-${index}`}>
                <strong>{gap.skillName}</strong>
                <p>
                  Gap: {Math.round(gap.gapPercentage ?? 0)}%
                  {" · "}Priority {gap.priorityLevel ?? "—"}
                  {" · "}{gap.status || "Not calculated"}
                </p>
              </article>
            ))}
          </div>
        )}
      </section>
    </>
  );
}


function groupProfileSkills(skills) {
  const groups = new Map();
  for (const skill of skills) {
    const key = String(skill.skillName || "Unnamed skill")
      .trim()
      .toLocaleLowerCase("en-IN");
    if (!groups.has(key)) {
      groups.set(key, {
        skillName: skill.skillName || "Unnamed skill",
        records: [],
      });
    }
    groups.get(key).records.push(skill);
  }
  return [...groups.values()].sort((a, b) =>
    a.skillName.localeCompare(b.skillName, "en", { sensitivity: "base" })
  );
}

function ProjectCard({ project }) {
  const hasDetails = Boolean(project.projectDetailsProvided || project.studentDescription);
  return (
    <article className="career-skill">
      <div className="career-row">
        <h3>{project.title || "Untitled project"}</h3>
        <span>{project.status || "Status not recorded"}</span>
      </div>
      {project.sourceType && (
        <p className="career-muted">Project source: {project.sourceType}</p>
      )}
      {hasDetails && project.studentDescription && (
        <>
          <h4>Student description / contribution</h4>
          <p className="career-prewrap">{project.studentDescription}</p>
        </>
      )}
      {project.evidenceText && (
        <>
          <h4>Project evidence notes (student-provided)</h4>
          <p className="career-prewrap">{project.evidenceText}</p>
        </>
      )}
      <ul>
        <li>Project details: {hasDetails ? "Provided" : "Not provided"}</li>
        <li>Repository reference: {project.githubUrl ? "Provided" : "Not provided"}</li>
        <li>Live demo reference: {project.liveDemoUrl ? "Provided" : "Not provided"}</li>
        <li>Formal skill evidence artifacts: {project.formalSkillEvidenceArtifactCount ?? 0}</li>
        <li>Reviewed skill evidence artifacts: {project.reviewedSkillEvidenceArtifactCount ?? 0}</li>
        <li>Supported skill evidence artifacts: {project.supportedSkillEvidenceArtifactCount ?? 0}</li>
      </ul>
      <p className="career-muted">
        A project description or URL is a reference, not a reviewed skill-evidence artifact.
      </p>
      {project.githubUrl && (
        <p><SafeExternalLink url={project.githubUrl}>Open repository</SafeExternalLink></p>
      )}
      {project.liveDemoUrl && (
        <p><SafeExternalLink url={project.liveDemoUrl}>Open live demo</SafeExternalLink></p>
      )}
      {project.startedAt && <p className="career-muted">Started: {formatDate(project.startedAt)}</p>}
      {project.completedAt && <p className="career-muted">Completed: {formatDate(project.completedAt)}</p>}
    </article>
  );
}
