import { useEffect, useState } from "react";
import { getMarketDemandInsights } from "../api/studentApi";

function formatCount(value) {
  return new Intl.NumberFormat("en-IN").format(Number(value || 0));
}

export default function MarketDemandPanel() {
  const [data, setData] = useState(null);
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState("");

  useEffect(() => {
    let cancelled = false;

    async function load() {
      try {
        const result = await getMarketDemandInsights();
        if (!cancelled) {
          setData(result);
          setError("");
        }
      } catch (requestError) {
        if (!cancelled) {
          setError(
            requestError.response?.data?.message ||
              "India job-market snapshot is temporarily unavailable."
          );
        }
      } finally {
        if (!cancelled) {
          setLoading(false);
        }
      }
    }

    load();
    return () => {
      cancelled = true;
    };
  }, []);

  return (
    <section style={styles.panel} aria-labelledby="market-demand-heading">
      <div style={styles.header}>
        <div>
          <p style={styles.eyebrow}>MARKET CONTEXT · INDIA</p>
          <h3 id="market-demand-heading" style={styles.title}>
            Technology skill demand
          </h3>
          <p style={styles.subtitle}>
            Observed skill frequency in the Jobspiq India technology-jobs snapshot.
          </p>
        </div>
        {data?.snapshot_date && (
          <span style={styles.snapshot}>
            Snapshot: {data.snapshot_date}
          </span>
        )}
      </div>

      {loading && <p style={styles.muted}>Loading market-demand snapshot…</p>}

      {!loading && error && (
        <p role="status" style={styles.muted}>{error}</p>
      )}

      {!loading && data && (
        <>
          <div style={styles.summary}>
            <div>
              <span style={styles.label}>Observation window</span>
              <strong>{data.observation_window_days} days</strong>
            </div>
            <div>
              <span style={styles.label}>Skills in snapshot</span>
              <strong>{data.total_skills_in_snapshot}</strong>
            </div>
            <div>
              <span style={styles.label}>Profile labels matched</span>
              <strong>{data.matched_profile_skills?.length || 0}</strong>
            </div>
          </div>

          {Array.isArray(data.matched_profile_skills) &&
            data.matched_profile_skills.length > 0 ? (
              <div style={styles.block}>
                <h4 style={styles.subheading}>Your profile skills found in this snapshot</h4>
                <div style={styles.chips}>
                  {data.matched_profile_skills.map((item) => (
                    <span key={`${item.profile_skill}-${item.rank}`} style={styles.chip}>
                      {item.profile_skill}: {formatCount(item.active_jobs)} jobs
                    </span>
                  ))}
                </div>
              </div>
            ) : (
              <p style={styles.emptyMatch} role="status">
                No active profile skills matched the labels in this snapshot.
                Add or update your skills in your career profile, then revisit this panel.
                Matching currently uses conservative normalized label equality; aliases are not inferred.
              </p>
            )}

          <div style={styles.block}>
            <h4 style={styles.subheading}>Most frequently listed skills</h4>
            <div style={styles.tableWrap}>
              <table style={styles.table}>
                <thead>
                  <tr>
                    <th style={styles.th}>Rank</th>
                    <th style={styles.th}>Skill</th>
                    <th style={styles.th}>Active jobs</th>
                    <th style={styles.th}>Share of tech jobs</th>
                  </tr>
                </thead>
                <tbody>
                  {(data.top_skills || []).map((item) => (
                    <tr key={item.rank}>
                      <td style={styles.td}>{item.rank}</td>
                      <td style={styles.tdStrong}>{item.skill}</td>
                      <td style={styles.td}>{formatCount(item.active_jobs)}</td>
                      <td style={styles.td}>{Number(item.share_of_tech_jobs_percent).toFixed(1)}%</td>
                    </tr>
                  ))}
                </tbody>
              </table>
            </div>
          </div>

          <p style={styles.note}>{data.interpretation}</p>
          <p style={styles.attribution}>Source: {data.attribution}</p>
        </>
      )}
    </section>
  );
}

const styles = {
  panel: {
    marginTop: 24,
    padding: 18,
    border: "1px solid #dbe3ef",
    borderRadius: 12,
    background: "#fff",
  },
  header: {
    display: "flex",
    alignItems: "flex-start",
    justifyContent: "space-between",
    gap: 16,
    flexWrap: "wrap",
  },
  eyebrow: {
    margin: "0 0 5px",
    color: "#64748b",
    fontSize: 10,
    fontWeight: 800,
    letterSpacing: "0.12em",
  },
  title: { margin: 0, color: "#172033", fontSize: 18 },
  subtitle: { margin: "6px 0 0", color: "#64748b", fontSize: 13, lineHeight: 1.5 },
  snapshot: {
    padding: "6px 9px",
    borderRadius: 7,
    background: "#f1f5f9",
    color: "#475569",
    fontSize: 12,
    fontWeight: 700,
  },
  summary: {
    display: "grid",
    gridTemplateColumns: "repeat(auto-fit, minmax(125px, 1fr))",
    gap: 10,
    marginTop: 16,
  },
  label: { display: "block", marginBottom: 4, color: "#64748b", fontSize: 11 },
  block: { marginTop: 18 },
  subheading: { margin: "0 0 9px", color: "#334155", fontSize: 13 },
  chips: { display: "flex", flexWrap: "wrap", gap: 7 },
  chip: {
    padding: "6px 9px",
    borderRadius: 7,
    background: "#eff6ff",
    color: "#1d4ed8",
    fontSize: 12,
  },
  tableWrap: { overflowX: "auto" },
  table: { width: "100%", borderCollapse: "collapse", fontSize: 12, textAlign: "left" },
  th: { padding: "8px 10px", borderBottom: "1px solid #e2e8f0", color: "#64748b", fontWeight: 700 },
  td: { padding: "8px 10px", borderBottom: "1px solid #f1f5f9", color: "#475569" },
  tdStrong: { padding: "8px 10px", borderBottom: "1px solid #f1f5f9", color: "#172033", fontWeight: 700 },
  note: { margin: "14px 0 0", color: "#64748b", fontSize: 12, lineHeight: 1.55 },
  attribution: { margin: "7px 0 0", color: "#94a3b8", fontSize: 11 },
  muted: { margin: "14px 0 0", color: "#64748b", fontSize: 13 },
  emptyMatch: {
    margin: "14px 0 0",
    padding: 12,
    border: "1px solid #e2e8f0",
    borderRadius: 8,
    color: "#64748b",
    fontSize: 12,
    lineHeight: 1.55,
  },
};
