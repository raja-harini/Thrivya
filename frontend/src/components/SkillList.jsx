export default function SkillList({ skills = [] }) {
  const grouped = new Map();
  for (const skill of skills) {
    const name = skill.skillName ?? skill.name ?? "Unknown skill";
    const key = String(name).trim().toLocaleLowerCase();
    if (!grouped.has(key)) {
      grouped.set(key, {
        skillName: name,
        sources: new Set(),
        evidence: new Set(),
        confidence: null,
      });
    }
    const item = grouped.get(key);
    const sources = skill.sources ?? skill.claimSources ?? [skill.source ?? skill.claimSourceType];
    for (const source of sources) {
      if (source) String(source).split(",").map(value => value.trim()).filter(Boolean).forEach(value => item.sources.add(value));
    }
    const evidence = skill.evidenceText ?? skill.evidence ?? skill.sourceProvenance;
    if (evidence) String(evidence).split(/\r?\n/).map(value => value.trim()).filter(Boolean).forEach(value => item.evidence.add(value));
    const confidence = skill.extractionConfidence ?? skill.confidence ?? null;
    if (confidence != null && (item.confidence == null || confidence > item.confidence)) item.confidence = confidence;
  }

  const uniqueSkills = [...grouped.values()];
  if (!uniqueSkills.length) return <p>No skills have been added yet.</p>;

  return (
    <div style={styles.container}>
      {uniqueSkills.map(skill => (
        <article key={skill.skillName.toLocaleLowerCase()} style={styles.card}>
          <div style={styles.row}>
            <strong>{skill.skillName}</strong>
            <span style={styles.source}>{[...skill.sources].join(", ") || "Unknown source"}</span>
          </div>
          {skill.confidence != null && (
            <p style={styles.confidence}>Extraction confidence: {Math.round(skill.confidence * 100)}%</p>
          )}
          {skill.evidence.size > 0 && (
            <p style={styles.evidence}>Evidence: {[...skill.evidence].join(" · ")}</p>
          )}
        </article>
      ))}
    </div>
  );
}

const styles = {
  container: { display: "grid", gap: "12px" },
  card: { padding: "14px", border: "1px solid #dbe3ef", borderRadius: "10px", background: "#f8fafc" },
  row: { display: "flex", justifyContent: "space-between", gap: "12px", flexWrap: "wrap" },
  source: { color: "#2563eb", fontSize: "12px", fontWeight: 600 },
  confidence: { margin: "8px 0", color: "#475569", fontSize: "13px" },
  evidence: { margin: 0, color: "#64748b", fontSize: "13px" },
};
