
import { useEffect, useMemo, useState } from "react";
import {
  getLatestOnetSkillGapAnalysis,
  runOnetSkillGapAnalysis,
} from "../api/studentApi";

function getRequestMessage(error, fallback) {
  return (
    error.response?.data?.message ||
    error.response?.data?.detail ||
    error.message ||
    fallback
  );
}

function formatPercent(value) {
  if (value === null || value === undefined || Number.isNaN(Number(value))) {
    return "—";
  }

  return `${Number(value).toFixed(1)}%`;
}

function humanize(value) {
  return String(value || "Not specified")
    .toLowerCase()
    .replaceAll("_", " ")
    .replace(/\b\w/g, (character) => character.toUpperCase());
}

export default function OnetSkillGapPanel() {
  const [analysis, setAnalysis] = useState(null);
  const [loading, setLoading] = useState(false);
  const [initialLoading, setInitialLoading] = useState(true);
  const [error, setError] = useState("");
  const [showAllMissing, setShowAllMissing] = useState(false);

  useEffect(() => {
    let active = true;

    getLatestOnetSkillGapAnalysis()
      .then((result) => {
        if (active) setAnalysis(result);
      })
      .catch((requestError) => {
        // A 404 simply means the student has not run this analysis yet.
        if (active && requestError.response?.status !== 404) {
          setError(
            getRequestMessage(
              requestError,
              "Unable to load the latest O*NET analysis."
            )
          );
        }
      })
      .finally(() => {
        if (active) setInitialLoading(false);
      });

    return () => {
      active = false;
    };
  }, []);

  async function handleRunAnalysis() {
    setLoading(true);
    setError("");
    setShowAllMissing(false);

    try {
      const result = await runOnetSkillGapAnalysis();
      setAnalysis(result);
    } catch (requestError) {
      setError(
        getRequestMessage(
          requestError,
          "Unable to run the O*NET skill-gap analysis."
        )
      );
    } finally {
      setLoading(false);
    }
  }

  const result = analysis?.analysisResult || {};
  const summary = result.summary || {};
  const matchedSkills = Array.isArray(result.matched_skills)
    ? result.matched_skills
    : [];

  const missingSkills = useMemo(
    () =>
      Array.isArray(result.not_observed_skills)
        ? result.not_observed_skills
        : [],
    [result.not_observed_skills]
  );

  const visibleMissingSkills = useMemo(
    () => (showAllMissing ? missingSkills : missingSkills.slice(0, 15)),
    [missingSkills, showAllMissing]
  );

  return (
    <section style={styles.panel}>
      <div style={styles.header}>
        <div>
          <p style={styles.eyebrow}>REAL REFERENCE DATA · O*NET</p>
          <h2 style={styles.title}>Occupation-based skill coverage</h2>
          <p style={styles.description}>
            Compare your active profile skills with the requirements of your
            selected occupation using the imported O*NET reference catalogue.
          </p>
        </div>

        <button
          type="button"
          onClick={handleRunAnalysis}
          disabled={loading || initialLoading}
          style={{
            ...styles.button,
            opacity: loading || initialLoading ? 0.65 : 1,
            cursor: loading || initialLoading ? "not-allowed" : "pointer",
          }}
        >
          {loading
            ? "Running analysis..."
            : analysis
              ? "Re-run O*NET analysis"
              : "Run O*NET analysis"}
        </button>
      </div>

      {error && (
        <p role="alert" style={styles.error}>
          {error}
        </p>
      )}

      {initialLoading && (
        <p style={styles.muted}>
          Checking for a previous O*NET analysis...
        </p>
      )}

      {!initialLoading && !analysis && !error && (
        <div style={styles.empty}>
          <h3 style={styles.emptyTitle}>No O*NET analysis yet</h3>
          <p style={styles.muted}>
            Select a career role with an approved O*NET occupation mapping and
            add active profile skills before running this analysis.
          </p>
        </div>
      )}

      {analysis && (
        <>
          <div style={styles.meta}>
            <span>
              <strong>Selected role:</strong>{" "}
              {analysis.roleTitle ||
                result.occupation?.role_title ||
                "—"}
            </span>

            <span>
              O*NET-SOC:{" "}
              {analysis.onetSocCode ||
                result.occupation?.onet_soc_code ||
                "—"}
            </span>

            <span>
              Dataset:{" "}
              {analysis.datasetVersion ||
                result.dataset_version ||
                "—"}
            </span>
          </div>

          <div style={styles.metrics}>
            <Metric
              label="Weighted catalogue overlap"
              value={formatPercent(summary.overall_coverage_percent)}
              hint="Includes provisional technology-key matches"
            />

            <Metric
              label="Confirmed coverage"
              value={formatPercent(
                summary.confirmed_overall_coverage_percent
              )}
              hint="Excludes provisional-only matches"
            />

            <Metric
              label="Matched requirements"
              value={
                summary.matched_requirement_count ?? matchedSkills.length
              }
              hint={`${
                summary.provisional_matched_requirement_count ?? 0
              } provisional`}
            />

            <Metric
              label="Not observed"
              value={
                summary.not_observed_skill_count ?? missingSkills.length
              }
              hint="Requirements not matched to supplied skills"
            />
          </div>

          <p style={styles.notice}>
            {result.score_interpretation ||
              "Coverage measures overlap with the O*NET occupation catalogue. It is not a proficiency score, hiring probability, or proof of mastery."}
          </p>

          <div style={styles.columns}>
            <div style={styles.listCard}>
              <h3 style={styles.sectionTitle}>
                Matched requirements ({matchedSkills.length})
              </h3>

              {matchedSkills.length === 0 ? (
                <p style={styles.muted}>
                  No requirements were matched.
                </p>
              ) : (
                matchedSkills.map((item, index) => (
                  <article
                    key={`${item.required_skill}-${index}`}
                    style={styles.skillRow}
                  >
                    <div style={styles.skillName}>
                      {item.required_skill || item.skill}
                    </div>

                    <div style={styles.detail}>
                      Matched to:{" "}
                      <strong>{item.provided_skill || "—"}</strong>
                    </div>

                    <div style={styles.tags}>
                      <span style={styles.tag}>
                        {humanize(item.skill_group)}
                      </span>

                      <span style={styles.tag}>
                        {humanize(item.match_basis)}
                      </span>

                      {item.is_provisional_match && (
                        <span style={styles.provisional}>
                          Provisional match
                        </span>
                      )}

                      {item.canonical_mapping_approved && (
                        <span style={styles.approved}>
                          Approved crosswalk
                        </span>
                      )}
                    </div>
                  </article>
                ))
              )}
            </div>

            <div style={styles.listCard}>
              <h3 style={styles.sectionTitle}>
                Requirements not observed (
                {summary.not_observed_skill_count ?? missingSkills.length})
              </h3>

              {missingSkills.length === 0 ? (
                <p style={styles.muted}>
                  No unmatched requirements were returned.
                </p>
              ) : (
                <>
                  {visibleMissingSkills.map((item, index) => (
                    <article
                      key={`${item.skill}-${index}`}
                      style={styles.skillRow}
                    >
                      <div style={styles.skillName}>
                        {item.skill}
                      </div>

                      <div style={styles.detail}>
                        {humanize(item.skill_group)}

                        {item.importance !== null &&
                          item.importance !== undefined
                          ? ` · Importance ${Number(
                              item.importance
                            ).toFixed(2)}`
                          : ""}
                      </div>

                      <div style={styles.tags}>
                        {item.in_demand && (
                          <span style={styles.tag}>In demand</span>
                        )}

                        {item.hot_technology && (
                          <span style={styles.tag}>
                            Hot technology
                          </span>
                        )}

                        <span style={styles.tag}>
                          Crosswalk:{" "}
                          {humanize(item.crosswalk_review_status)}
                        </span>
                      </div>
                    </article>
                  ))}

                  {missingSkills.length > 15 && (
                    <button
                      type="button"
                      style={styles.textButton}
                      onClick={() =>
                        setShowAllMissing((current) => !current)
                      }
                    >
                      {showAllMissing
                        ? "Show fewer requirements"
                        : `Show all ${missingSkills.length} requirements`}
                    </button>
                  )}
                </>
              )}
            </div>
          </div>

          <p style={styles.footer}>
            Analysis method:{" "}
            {humanize(
              analysis.analysisMethod || result.analysis_method
            )}
            . This is a versioned reference-catalogue comparison, not an
            assessment of personal proficiency.
          </p>
        </>
      )}
    </section>
  );
}

function Metric({ label, value, hint }) {
  return (
    <article style={styles.metric}>
      <div style={styles.metricLabel}>{label}</div>
      <div style={styles.metricValue}>{value}</div>
      <div style={styles.metricHint}>{hint}</div>
    </article>
  );
}

const styles = {
  panel: {
    margin: "24px 0",
    padding: "24px",
    border: "1px solid #dbe3ef",
    borderRadius: "16px",
    background: "#ffffff",
    boxShadow: "0 5px 16px rgba(15, 23, 42, 0.05)",
  },

  header: {
    display: "flex",
    justifyContent: "space-between",
    alignItems: "flex-start",
    flexWrap: "wrap",
    gap: "18px",
  },

  eyebrow: {
    margin: "0 0 8px",
    color: "#2563eb",
    fontSize: "11px",
    fontWeight: 800,
    letterSpacing: "1px",
  },

  title: {
    margin: "0 0 8px",
    color: "#172554",
    fontSize: "22px",
  },

  description: {
    maxWidth: "720px",
    margin: 0,
    color: "#64748b",
    lineHeight: 1.55,
  },

  button: {
    border: 0,
    borderRadius: "9px",
    padding: "11px 16px",
    background: "#1d4ed8",
    color: "#ffffff",
    fontWeight: 700,
  },

  error: {
    marginTop: "18px",
    padding: "12px",
    borderRadius: "8px",
    background: "#fef2f2",
    color: "#991b1b",
  },

  empty: {
    marginTop: "18px",
    padding: "18px",
    borderRadius: "10px",
    background: "#f8fafc",
  },

  emptyTitle: {
    margin: "0 0 6px",
    color: "#1e293b",
  },

  muted: {
    color: "#64748b",
    lineHeight: 1.5,
  },

  meta: {
    display: "flex",
    flexWrap: "wrap",
    gap: "10px 22px",
    marginTop: "20px",
    color: "#475569",
    fontSize: "13px",
  },

  metrics: {
    display: "grid",
    gridTemplateColumns: "repeat(auto-fit, minmax(180px, 1fr))",
    gap: "12px",
    marginTop: "18px",
  },

  metric: {
    padding: "16px",
    borderRadius: "10px",
    background: "#f8fafc",
    border: "1px solid #e2e8f0",
  },

  metricLabel: {
    color: "#475569",
    fontSize: "12px",
    fontWeight: 700,
  },

  metricValue: {
    marginTop: "7px",
    color: "#0f172a",
    fontSize: "25px",
    fontWeight: 800,
  },

  metricHint: {
    marginTop: "4px",
    color: "#64748b",
    fontSize: "11px",
    lineHeight: 1.4,
  },

  notice: {
    marginTop: "16px",
    padding: "12px 14px",
    borderLeft: "3px solid #64748b",
    background: "#f8fafc",
    color: "#475569",
    fontSize: "13px",
    lineHeight: 1.55,
  },

  columns: {
    display: "grid",
    gridTemplateColumns: "repeat(auto-fit, minmax(280px, 1fr))",
    gap: "16px",
    marginTop: "18px",
    alignItems: "start",
  },

  listCard: {
    minWidth: 0,
    padding: "16px",
    border: "1px solid #e2e8f0",
    borderRadius: "11px",
  },

  sectionTitle: {
    margin: "0 0 12px",
    color: "#1e293b",
    fontSize: "16px",
  },

  skillRow: {
    padding: "12px 0",
    borderTop: "1px solid #edf2f7",
  },

  skillName: {
    color: "#0f172a",
    fontWeight: 700,
  },

  detail: {
    marginTop: "4px",
    color: "#64748b",
    fontSize: "12px",
  },

  tags: {
    display: "flex",
    flexWrap: "wrap",
    gap: "6px",
    marginTop: "8px",
  },

  tag: {
    padding: "4px 7px",
    borderRadius: "6px",
    background: "#f1f5f9",
    color: "#475569",
    fontSize: "10px",
  },

  provisional: {
    padding: "4px 7px",
    borderRadius: "6px",
    background: "#fff7ed",
    color: "#9a3412",
    fontSize: "10px",
    fontWeight: 700,
  },

  approved: {
    padding: "4px 7px",
    borderRadius: "6px",
    background: "#ecfdf5",
    color: "#166534",
    fontSize: "10px",
    fontWeight: 700,
  },

  textButton: {
    marginTop: "10px",
    padding: 0,
    border: 0,
    background: "transparent",
    color: "#1d4ed8",
    fontWeight: 700,
    cursor: "pointer",
  },

  footer: {
    margin: "16px 0 0",
    color: "#64748b",
    fontSize: "11px",
  },
};
