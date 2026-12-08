import { useState } from "react";
import axiosClient from "../../api/axiosClient";

export default function ImportClaimsButton({ onDone }) {
  const [loading, setLoading] = useState(false);
  const [message, setMessage] = useState("");
  const [error, setError] = useState("");

  async function handleImport() {
    setLoading(true);
    setMessage("");
    setError("");

    try {
      const response = await axiosClient.post(
        "/student/career-profile/claims/import-from-profile"
      );

      const result = response.data;
      const skipped = result.notImportedReasons?.length
        ? ` Not imported: ${result.notImportedReasons.join("; ")}`
        : "";

      setMessage(`${result.message}${skipped}`);

      if (onDone) {
        onDone();
      }
    } catch (requestError) {
      setError(
        requestError.response?.data?.message ||
          "Unable to import claims"
      );
    } finally {
      setLoading(false);
    }
  }

  return (
    <section style={{ margin: "16px 0" }}>
      <button onClick={handleImport} disabled={loading}>
        {loading ? "Importing..." : "Create claims from my skill profile"}
      </button>

      <p style={{ color: "#64748b", fontSize: "13px" }}>
        This creates self-reported claims from your resume, manual skills and
        learning updates. They are not verified until a reviewer supports them.
      </p>

      {message && <p style={{ color: "#166534" }}>{message}</p>}
      {error && <p style={{ color: "#991b1b" }}>{error}</p>}
    </section>
  );
}