import { useCallback, useEffect, useMemo, useState } from "react";
import { useNavigate } from "react-router-dom";
import { getSkillNormalizationPreview } from "../../api/studentApi";

const STATUS_META = {
  APPROVED: {
    label: "Approved",
    description: "An approved canonical mapping is available.",
    tone: "success",
  },
  PENDING_REVIEW: {
    label: "Pending review",
    description: "A candidate mapping exists but has not been approved.",
    tone: "warning",
  },
  AMBIGUOUS: {
    label: "Ambiguous",
    description: "More than one candidate was returned. Review is required.",
    tone: "warning",
  },
  UNMAPPED_SOURCE_SKILL: {
    label: "Unmapped source skill",
    description: "The source skill exists, but no approved canonical mapping is available.",
    tone: "muted",
  },
  NOT_FOUND: {
    label: "Not found",
    description: "No matching entry was found in the current reference catalogue.",
    tone: "muted",
  },
  REJECTED_MAPPING: {
    label: "Rejected mapping",
    description: "The available mapping has been rejected.",
    tone: "danger",
  },
};

const toneStyles = {
  success: { color: "#166534", background: "#dcfce7", borderColor: "#86efac" },
  warning: { color: "#92400e", background: "#fef3c7", borderColor: "#fcd34d" },
  muted: { color: "#475569", background: "#f1f5f9", borderColor: "#cbd5e1" },
  danger: { color: "#991b1b", background: "#fee2e2", borderColor: "#fca5a5" },
};

function getErrorMessage(error) {
  return (
    error.response?.data?.detail ||
    error.response?.data?.message ||
    error.message ||
    "Unable to retrieve skill normalization results."
  );
}

function StatusPill({ status }) {
  const meta = STATUS_META[status] || {
    label: status || "Unknown",
    tone: "muted",
  };

  return (
    <span style={{ ...styles.pill, ...toneStyles[meta.tone] }}>
      {meta.label}
    </span>
  );
}

function CandidateCard({ candidate }) {
  const approvedName = candidate.canonical_skill;
  const proposedName = candidate.canonical_skill_candidate;
  const displayName = approvedName || proposedName || candidate.onet_skill || "Unnamed candidate";

  return (
    <div style={styles.candidate}>
      <div style={styles.candidateTop}>
        <div>
          <strong style={styles.candidateName}>{displayName}</strong>
          {candidate.onet_skill && candidate.onet_skill !== displayName && (
            <div style={styles.subtle}>O*NET label: {candidate.onet_skill}</div>
          )}
        </div>
        <StatusPill status={candidate.mapping_status || candidate.review_status} />
      </div>

      <div style={styles.metadataGrid}>
        <div>
          <span style={styles.metaLabel}>Review status</span>
          <strong>{candidate.review_status || "—"}</strong>
        </div>
        <div>
          <span style={styles.metaLabel}>Mapping method</span>
          <strong>{candidate.mapping_method || "—"}</strong>
        </div>
        <div>
          <span style={styles.metaLabel}>Match score</span>
          <strong>
            {typeof candidate.match_score === "number"
              ? `${(candidate.match_score * 100).toFixed(1)}%`
              : "Not available"}
          </strong>
        </div>
        <div>
          <span style={styles.metaLabel}>Skill group</span>
          <strong>{candidate.skill_group || "—"}</strong>
        </div>
      </div>

      {candidate.esco_uri && (
        <div style={styles.uriRow}>
          <span style={styles.metaLabel}>Approved ESCO concept</span>
          <a href={candidate.esco_uri} target="_blank" rel="noreferrer">
            Open ESCO concept
          </a>
        </div>
      )}

      {!candidate.esco_uri && candidate.esco_uri_candidate && (
        <div style={styles.uriRow}>
          <span style={styles.metaLabel}>Proposed ESCO concept (not approved)</span>
          <a href={candidate.esco_uri_candidate} target="_blank" rel="noreferrer">
            Review ESCO concept
          </a>
        </div>
      )}

      {Array.isArray(candidate.matched_by) && candidate.matched_by.length > 0 && (
        <div style={styles.matchSignals}>
          Matched by: {candidate.matched_by.join(", ")}
        </div>
      )}
    </div>
  );
}

function SkillResult({ item, index }) {
  const meta = STATUS_META[item.status] || {
    description: "The catalogue returned an unclassified status.",
  };
  const candidates = Array.isArray(item.candidates) ? item.candidates : [];

  return (
    <article style={styles.skillCard}>
      <div style={styles.skillHeader}>
        <div style={styles.skillTitleGroup}>
          <span style={styles.index}>{index + 1}</span>
          <div>
            <h3 style={styles.skillTitle}>{item.input_skill || "Unnamed skill"}</h3>
            <p style={styles.normalizedText}>
              Normalized lookup: <strong>{item.normalized_input || "—"}</strong>
            </p>
          </div>
        </div>
        <StatusPill status={item.status} />
      </div>

      <p style={styles.statusDescription}>{meta.description}</p>

      {candidates.length > 0 ? (
        <div style={styles.candidateList}>
          <p style={styles.candidateHeading}>
            {candidates.length === 1 ? "Candidate mapping" : `${candidates.length} candidate mappings`}
          </p>
          {candidates.map((candidate, candidateIndex) => (
            <CandidateCard
              key={candidate.crosswalk_id ?? `${candidate.onet_skill}-${candidateIndex}`}
              candidate={candidate}
            />
          ))}
        </div>
      ) : (
        <p style={styles.noCandidate}>No catalogue candidates were returned for this skill.</p>
      )}
    </article>
  );
}

export default function SkillNormalization() {
  const navigate = useNavigate();
  const [data, setData] = useState(null);
  const [loading, setLoading] = useState(true);
  const [refreshing, setRefreshing] = useState(false);
  const [error, setError] = useState("");

  const loadPreview = useCallback(async (isRefresh = false) => {
    if (isRefresh) {
      setRefreshing(true);
    } else {
      setLoading(true);
    }
    setError("");

    try {
      const result = await getSkillNormalizationPreview();
      setData(result);
    } catch (requestError) {
      setError(getErrorMessage(requestError));
    } finally {
      setLoading(false);
      setRefreshing(false);
    }
  }, []);

  useEffect(() => {
    let cancelled = false;

    async function fetchInitialPreview() {
      try {
        const result = await getSkillNormalizationPreview();
        if (!cancelled) {
          setData(result);
        }
      } catch (requestError) {
        if (!cancelled) {
          setError(getErrorMessage(requestError));
        }
      } finally {
        if (!cancelled) {
          setLoading(false);
        }
      }
    }

    fetchInitialPreview();

    return () => {
      cancelled = true;
    };
  }, []);

  const counts = useMemo(() => {
    const results = Array.isArray(data?.results) ? data.results : [];
    return results.reduce((summary, item) => {
      const key = item.status || "UNKNOWN";
      summary[key] = (summary[key] || 0) + 1;
      return summary;
    }, {});
  }, [data]);

  const results = Array.isArray(data?.results) ? data.results : [];

  return (
    <main style={styles.page}>
      <div style={styles.container}>
        <button type="button" onClick={() => navigate("/student/skills")} style={styles.backButton}>
          ← Back to my skills
        </button>

        <header style={styles.header}>
          <div>
            <p style={styles.eyebrow}>THRIVYA / SKILL INTELLIGENCE</p>
            <h1 style={styles.title}>Skill normalization</h1>
            <p style={styles.intro}>
              Review how your active profile skills match the versioned O*NET and ESCO reference catalogue.
              This preview does not change your profile or approve any mapping.
            </p>
          </div>
          <button
            type="button"
            onClick={() => loadPreview(true)}
            disabled={loading || refreshing}
            style={{ ...styles.refreshButton, opacity: loading || refreshing ? 0.65 : 1 }}
          >
            {refreshing ? "Refreshing…" : "Refresh preview"}
          </button>
        </header>

        {error && (
          <section role="alert" style={styles.errorBox}>
            <strong>Could not load normalization results</strong>
            <p>{error}</p>
            <button type="button" onClick={() => loadPreview()} style={styles.retryButton}>
              Try again
            </button>
          </section>
        )}

        {loading && !data && !error && (
          <section style={styles.infoBox}>Loading your active skills and checking the reference catalogue…</section>
        )}

        {data && (
          <>
            <section style={styles.snapshot}>
              <div>
                <span style={styles.metaLabel}>Reference dataset version</span>
                <strong style={styles.snapshotValue}>{data.dataset_version || "Not supplied"}</strong>
              </div>
              <div>
                <span style={styles.metaLabel}>Skills checked</span>
                <strong style={styles.snapshotValue}>
                  {data.total_input_skills ?? results.length}
                </strong>
              </div>
              <p style={styles.snapshotNote}>
                Results are based on the current catalogue snapshot. A match score is not a measure of your proficiency.
              </p>
            </section>

            <section style={styles.summaryGrid} aria-label="Normalization status summary">
              {[
                ["APPROVED", "Approved"],
                ["PENDING_REVIEW", "Pending review"],
                ["AMBIGUOUS", "Ambiguous"],
                ["UNMAPPED_SOURCE_SKILL", "Unmapped"],
                ["NOT_FOUND", "Not found"],
              ].map(([key, label]) => (
                <div key={key} style={styles.summaryCard}>
                  <span style={styles.summaryLabel}>{label}</span>
                  <strong style={styles.summaryValue}>{counts[key] || 0}</strong>
                </div>
              ))}
            </section>

            <section style={styles.notice}>
              <strong>How to interpret these results</strong>
              <p>
                Only <b>APPROVED</b> entries provide an approved canonical mapping. Pending, ambiguous and
                unmapped entries need review. Not-found means the current catalogue did not return a candidate.
                None of these statuses indicates whether you personally have mastered a skill.
              </p>
            </section>

            <div style={styles.resultsHeader}>
              <div>
                <h2 style={styles.sectionTitle}>Your skill results</h2>
                <p style={styles.sectionSubtitle}>
                  {results.length} results returned from your active profile skills.
                </p>
              </div>
            </div>

            {results.length > 0 ? (
              <div style={styles.resultsList}>
                {results.map((item, index) => (
                  <SkillResult
                    key={`${item.input_skill || "skill"}-${index}`}
                    item={item}
                    index={index}
                  />
                ))}
              </div>
            ) : (
              <section style={styles.infoBox}>
                The service returned no skill results. Add active skills to your profile and refresh this preview.
              </section>
            )}
          </>
        )}
      </div>
    </main>
  );
}

const styles = {
  page: { width: "100%", minHeight: "100%", padding: "28px 24px 48px", color: "#172033" },
  container: { maxWidth: "1120px", margin: "0 auto" },
  backButton: { border: 0, background: "transparent", color: "#475569", cursor: "pointer", padding: "8px 0", fontWeight: 600 },
  header: { display: "flex", justifyContent: "space-between", alignItems: "flex-start", gap: 20, margin: "18px 0 24px", flexWrap: "wrap" },
  eyebrow: { color: "#64748b", fontSize: 11, fontWeight: 800, letterSpacing: "0.12em", margin: "0 0 8px" },
  title: { fontSize: "clamp(28px, 4vw, 38px)", margin: 0, letterSpacing: "-0.04em" },
  intro: { color: "#64748b", lineHeight: 1.65, maxWidth: 720, margin: "10px 0 0" },
  refreshButton: { border: 0, borderRadius: 10, padding: "11px 16px", background: "#243b67", color: "#fff", fontWeight: 700, cursor: "pointer" },
  snapshot: { display: "flex", alignItems: "center", flexWrap: "wrap", gap: 28, padding: 18, background: "#fff", border: "1px solid #e2e8f0", borderRadius: 14, marginBottom: 16 },
  metaLabel: { display: "block", color: "#64748b", fontSize: 11, textTransform: "uppercase", letterSpacing: "0.06em", marginBottom: 5 },
  snapshotValue: { fontSize: 17, color: "#172033" },
  snapshotNote: { flex: "1 1 280px", color: "#64748b", fontSize: 12, lineHeight: 1.5, margin: 0 },
  summaryGrid: { display: "grid", gridTemplateColumns: "repeat(auto-fit, minmax(145px, 1fr))", gap: 12, marginBottom: 16 },
  summaryCard: { background: "#fff", border: "1px solid #e2e8f0", borderRadius: 13, padding: "15px 17px" },
  summaryLabel: { display: "block", color: "#64748b", fontSize: 12, marginBottom: 8 },
  summaryValue: { display: "block", fontSize: 27, letterSpacing: "-0.04em" },
  notice: { background: "#eff6ff", border: "1px solid #bfdbfe", color: "#1e3a8a", borderRadius: 13, padding: "16px 18px", marginBottom: 26, lineHeight: 1.6, fontSize: 13 },
  errorBox: { background: "#fff1f2", border: "1px solid #fecdd3", color: "#9f1239", borderRadius: 12, padding: 18, margin: "20px 0" },
  retryButton: { background: "#9f1239", color: "#fff", border: 0, borderRadius: 8, padding: "9px 13px", cursor: "pointer", fontWeight: 700 },
  infoBox: { background: "#fff", border: "1px solid #e2e8f0", color: "#475569", borderRadius: 12, padding: 20, margin: "18px 0" },
  resultsHeader: { display: "flex", justifyContent: "space-between", alignItems: "end", marginBottom: 14 },
  sectionTitle: { fontSize: 21, margin: 0 },
  sectionSubtitle: { color: "#64748b", fontSize: 13, margin: "5px 0 0" },
  resultsList: { display: "grid", gap: 13 },
  skillCard: { background: "#fff", border: "1px solid #e2e8f0", borderRadius: 14, padding: 18, boxShadow: "0 2px 8px rgba(15, 23, 42, 0.035)" },
  skillHeader: { display: "flex", justifyContent: "space-between", alignItems: "flex-start", gap: 12, flexWrap: "wrap" },
  skillTitleGroup: { display: "flex", alignItems: "center", gap: 12 },
  index: { display: "grid", placeItems: "center", width: 30, height: 30, borderRadius: 9, background: "#f1f5f9", color: "#475569", fontWeight: 800, fontSize: 12 },
  skillTitle: { margin: 0, fontSize: 16 },
  normalizedText: { margin: "4px 0 0", color: "#64748b", fontSize: 12 },
  pill: { display: "inline-flex", alignItems: "center", border: "1px solid", borderRadius: 999, padding: "5px 9px", fontSize: 11, fontWeight: 800, whiteSpace: "nowrap" },
  statusDescription: { color: "#64748b", fontSize: 12, margin: "12px 0 0" },
  candidateList: { marginTop: 16, display: "grid", gap: 9 },
  candidateHeading: { color: "#475569", fontSize: 12, fontWeight: 800, margin: 0 },
  candidate: { border: "1px solid #e2e8f0", background: "#f8fafc", borderRadius: 10, padding: 13 },
  candidateTop: { display: "flex", justifyContent: "space-between", alignItems: "center", gap: 12, flexWrap: "wrap" },
  candidateName: { fontSize: 13 },
  subtle: { color: "#64748b", fontSize: 11, marginTop: 3 },
  metadataGrid: { display: "grid", gridTemplateColumns: "repeat(auto-fit, minmax(135px, 1fr))", gap: 12, marginTop: 13 },
  metadataGridItem: {},
  uriRow: { display: "flex", gap: 12, alignItems: "center", flexWrap: "wrap", marginTop: 12, fontSize: 12 },
  matchSignals: { color: "#64748b", fontSize: 11, marginTop: 11 },
  noCandidate: { color: "#64748b", background: "#f8fafc", borderRadius: 9, padding: 12, fontSize: 12, margin: "14px 0 0" },
};
