import { Link } from "react-router-dom";

import CareerContextSections from "./CareerContextSections";
import {
  Notice,
  StatusBadge,
} from "./CareerUI";
import { formatDate, humanize } from "./CareerUtils";

export default function CareerProfileView({
  profile,
  evidenceBasePath = "/student/career-evidence/artifacts",
  hideStudentId = false,
  evidenceQuery = "",
}) {
  if (!profile) {
    return <p>Career profile is not available.</p>;
  }

  const coverage = profile.reviewedEvidenceCoveragePercentage;
  const groupedSkills = groupSkills(profile);

  const roleSkills = groupedSkills.filter(
    (skill) => skill.requiredForSelectedRole || skill.gap
  );
  const additionalSkills = groupedSkills.filter(
    (skill) => !skill.requiredForSelectedRole && !skill.gap
  );

  return (
    <>
      <section className="career-card">
        <div className="career-row">
          <div>
            <h2>{profile.studentName || "Student profile"}</h2>
            <p>
              Target role: {profile.selectedRoleTitle || "Not selected"}
            </p>
            {!hideStudentId && (
              <p className="career-muted">Student ID: {profile.studentId}</p>
            )}
          </div>
          <div className="career-muted">
            Generated: {formatDate(profile.generatedAt)}
          </div>
        </div>

        <Notice>{profile.profileBasis}</Notice>

        {profile.sharing && (
          <p>
            Sharing permission: <StatusBadge value={profile.sharing.status} />
            {" · "}Expires {formatDate(profile.sharing.expiresAt)}
            <br />
            Skills: {profile.sharing.shareSkillClaims ? "shared" : "not shared"}
            {" · "}Artifacts: {profile.sharing.shareEvidenceArtifacts ? "shared" : "not shared"}
            {" · "}Review results: {profile.sharing.shareReviewResults ? "shared" : "not shared"}
          </p>
        )}
      </section>

      <section className="career-stats">
        <Stat title="Role requirements" value={profile.totalRoleRequirements} />
        <Stat
          title="Requirements with scoped support"
          value={profile.requirementsWithSupportedEvidence}
        />
        <Stat
          title="Reviewed evidence coverage"
          value={coverage == null ? null : `${coverage}%`}
        />
      </section>

      <section className="career-card">
        <h2>What the numbers mean</h2>
        {coverage != null && (
          <progress
            className="career-progress"
            max="100"
            value={Math.min(100, Math.max(0, coverage))}
            aria-label="Reviewed evidence coverage"
          />
        )}
        <p>{profile.coverageExplanation}</p>
        <Notice type="warning">
          Evidence coverage is not a proficiency score, employability
          prediction, or guarantee of mastery.
        </Notice>
      </section>

      <section className="career-card">
        <h2>Skills for the selected role</h2>
        <p className="career-muted">
          Each skill and its current claim appear once. Source categories are
          combined into a comma-separated list; artifact and review history
          remains linked to its original evidence records.
        </p>
        {roleSkills.length === 0 ? (
          <p>No role skills or evidence gaps are available.</p>
        ) : (
          <div className="career-grid">
            {roleSkills.map((skill) => (
              <SkillGroup
                key={skill.key}
                skill={skill}
                evidenceBasePath={evidenceBasePath}
                evidenceQuery={evidenceQuery}
              />
            ))}
          </div>
        )}
      </section>

      <section className="career-card">
        <h2>Additional skills</h2>
        {additionalSkills.length === 0 ? (
          <p>No additional skills have been submitted.</p>
        ) : (
          <div className="career-grid">
            {additionalSkills.map((skill) => (
              <SkillGroup
                key={skill.key}
                skill={skill}
                evidenceBasePath={evidenceBasePath}
                evidenceQuery={evidenceQuery}
              />
            ))}
          </div>
        )}
      </section>

      <section className="career-card">
        <h2>Profile limitations</h2>
        <ul>
          {profile.limitations?.map((item, index) => (
            <li key={index}>{item}</li>
          ))}
        </ul>
      </section>

      <CareerContextSections context={profile.context} />
    </>
  );
}

function groupSkills(profile) {
  const map = new Map();

  const claimLists = [
    profile.strengths ?? [],
    profile.developing ?? [],
    profile.additionalSkills ?? [],
  ];

  for (const list of claimLists) {
    for (const claim of list) {
      const key = claim.skillId != null
        ? `skill-${claim.skillId}`
        : `name-${(claim.skillName || "unknown").toLowerCase()}`;

      if (!map.has(key)) {
        map.set(key, {
          key,
          skillId: claim.skillId,
          skillName: claim.skillName || "Unnamed skill",
          requiredForSelectedRole: Boolean(claim.requiredForSelectedRole),
          rolePriority: claim.rolePriority,
          claims: [],
          gap: null,
        });
      }

      const group = map.get(key);
      group.requiredForSelectedRole =
        group.requiredForSelectedRole || Boolean(claim.requiredForSelectedRole);
      if (group.rolePriority == null) {
        group.rolePriority = claim.rolePriority;
      }
      group.claims.push(claim);
    }
  }

  // Combine historical repeated imports into one display card per source
  // category while retaining all artifact links and claim IDs. Different
  // source categories (resume, manual, progress, project) remain traceable.
  for (const group of map.values()) {
    group.claims = mergeClaimsBySource(group.claims);
  }

  for (const gap of profile.roleEvidenceGaps ?? []) {
    const key = gap.skillId != null
      ? `skill-${gap.skillId}`
      : `name-${(gap.skillName || "unknown").toLowerCase()}`;

    if (!map.has(key)) {
      map.set(key, {
        key,
        skillId: gap.skillId,
        skillName: gap.skillName || "Unnamed skill",
        requiredForSelectedRole: true,
        rolePriority: gap.rolePriority,
        claims: [],
        gap: null,
      });
    }

    const group = map.get(key);
    group.requiredForSelectedRole = true;
    group.gap = gap;
  }

  return [...map.values()].sort((a, b) =>
    a.skillName.localeCompare(b.skillName, undefined, {
      sensitivity: "base",
    })
  );
}

function mergeClaimsBySource(claims) {
  if (!claims?.length) return [];

  const statusRank = {
    SUPPORTED: 6,
    PARTIALLY_SUPPORTED: 5,
    NEEDS_REVIEW: 4,
    SUBMITTED: 3,
    SELF_REPORTED: 2,
    INSUFFICIENT: 1,
    CONTRADICTED: 1,
    NO_EVIDENCE: 0,
  };
  const ordered = [...claims].sort((a, b) =>
    new Date(b.claimCreatedAt || 0) - new Date(a.claimCreatedAt || 0)
  );
  const strongest = [...claims].sort((a, b) =>
    (statusRank[b.evidenceStatus] ?? 0) - (statusRank[a.evidenceStatus] ?? 0)
  )[0];
  const uniqueText = (values) => [...new Set(values
    .filter(Boolean)
    .flatMap((value) => String(value)
      // Older API rows may contain literal "\n" separators rather than
      // actual line breaks. Normalize them before de-duplicating display text.
      .replace(/\\r\\n/g, "\n")
      .replace(/\\n/g, "\n")
      .replace(/\\r/g, "\n")
      .split(/\r?\n/))
    .map((value) => value.trim())
    .filter(Boolean))];
  const artifactIds = [...new Set(claims.flatMap((item) => item.artifactIds || []))];
  const reviewIds = [...new Set(claims.flatMap((item) => item.reviewIds || []))];
  const sourceClaimIds = [...new Set(claims.flatMap((item) =>
    [item.claimId, ...(item.sourceClaimIds || [])].filter(Boolean)
  ))];
  const sourceTypes = uniqueText(claims.flatMap((item) =>
    item.claimSources?.length ? item.claimSources : [item.claimSourceType]
  ));
  const reviewedCount = claims.reduce((sum, item) => sum + (item.reviewedArtifactCount || 0), 0);
  const supportedCount = claims.reduce((sum, item) => sum + (item.supportedArtifactCount || 0), 0);
  const submittedCount = claims.reduce((sum, item) => sum + (item.submittedArtifactCount || 0), 0);
  const latestReviewedAt = claims.map((item) => item.latestReviewedAt).filter(Boolean).sort().at(-1) || null;

  return [{
    ...ordered[0],
    claimSourceType: sourceTypes.join(", ") || "STUDENT_CLAIM",
    claimSources: sourceTypes,
    claimText: uniqueText(claims.map((item) => item.claimText)).join("\n"),
    sourceProvenance: uniqueText(claims.map((item) => item.sourceProvenance)).join("\n"),
    sourceClaimIds,
    evidenceStatus: strongest?.evidenceStatus || ordered[0]?.evidenceStatus,
    evidenceStatusExplanation: claims.length > 1
      ? "Sources are consolidated into one skill claim. Evidence and review outcomes remain individually scoped to their original artifacts."
      : ordered[0]?.evidenceStatusExplanation,
    supportedScope: uniqueText(claims.map((item) => item.supportedScope)).join("\n") || null,
    limitations: uniqueText(claims.map((item) => item.limitations)).join("\n") || null,
    submittedArtifactCount: claims.some((item) => item.submittedArtifactCount != null) ? submittedCount : null,
    reviewedArtifactCount: claims.some((item) => item.reviewedArtifactCount != null) ? reviewedCount : null,
    supportedArtifactCount: claims.some((item) => item.supportedArtifactCount != null) ? supportedCount : null,
    latestReviewedAt,
    artifactIds,
    reviewIds,
  }];
}

function SkillGroup({ skill, evidenceBasePath, evidenceQuery = "" }) {
  return (
    <article className="career-skill">
      <div className="career-row">
        <h3>{skill.skillName}</h3>
        {skill.rolePriority != null && (
          <span className="career-muted">
            Role priority: {skill.rolePriority}
          </span>
        )}
      </div>

      {skill.gap && (
        <section>
          <h4>Role evidence gap</h4>
          <StatusBadge value={skill.gap.evidenceStatus} />
          <p>{skill.gap.evidenceStatusExplanation}</p>
        </section>
      )}

      {skill.claims.length === 0 ? (
        <p className="career-muted">
          No claim has been submitted for this role requirement.
        </p>
      ) : (
        skill.claims.map((claim, index) => (
          <section
            className="career-claim-source"
            key={`${claim.claimId ?? "claim"}-${index}`}
          >
            <div className="career-row">
              <h4>
                Source: {humanize(claim.claimSourceType) || "Student claim"}
              </h4>
              <StatusBadge value={claim.evidenceStatus} />
            </div>

            {claim.claimText && (
              <p className="career-claim">{claim.claimText}</p>
            )}
            {claim.sourceProvenance && (
              <>
                <h4>Combined source context</h4>
                <p className="career-prewrap">{claim.sourceProvenance}</p>
                <p className="career-muted">
                  Source context is student/profile data. It is not independent review.
                </p>
              </>
            )}

            {claim.claimId && (
              <p className="career-muted">
                Claim #{claim.claimId}
                {claim.sourceClaimIds?.length > 1 && (
                  <> · Grouped source claims: {claim.sourceClaimIds.map((id) => `#${id}`).join(", ")}</>
                )}
                {claim.claimCreatedAt && (
                  <> · Latest created {formatDate(claim.claimCreatedAt)}</>
                )}
              </p>
            )}

            <p>{claim.evidenceStatusExplanation}</p>

            {claim.supportedScope && (
              <>
                <h4>Supported scope</h4>
                <p className="career-prewrap">{claim.supportedScope}</p>
              </>
            )}

            {claim.limitations && (
              <>
                <h4>Review limitations</h4>
                <p className="career-prewrap">{claim.limitations}</p>
              </>
            )}

            <p className="career-muted">
              Knowledge depth: {humanize(claim.knowledgeDepthStatus)}
            </p>

            {claim.submittedArtifactCount != null && (
              <p className="career-muted">
                Submitted artifacts: {claim.submittedArtifactCount}
                {claim.reviewedArtifactCount != null && (
                  <> · Reviewed: {claim.reviewedArtifactCount}</>
                )}
                {claim.supportedArtifactCount != null && (
                  <> · Supported: {claim.supportedArtifactCount}</>
                )}
              </p>
            )}

            {claim.latestReviewedAt && (
              <p className="career-muted">
                Last review: {formatDate(claim.latestReviewedAt)}
              </p>
            )}

            <div className="career-actions">
              {claim.artifactIds?.map((artifactId) => (
                <Link
                  key={artifactId}
                  className="career-button career-button-secondary"
                  to={`${evidenceBasePath}/${artifactId}${evidenceQuery}`}
                >
                  View artifact #{artifactId}
                </Link>
              ))}
            </div>
          </section>
        ))
      )}
    </article>
  );
}

function Stat({ title, value }) {
  return (
    <article className="career-card">
      <p className="career-muted">{title}</p>
      <div className="career-stat-value">
        {value == null ? "Not shared / unavailable" : value}
      </div>
    </article>
  );
}
