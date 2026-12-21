
import { useEffect, useState } from "react";
import { useNavigate } from "react-router-dom";

import {
  uploadResume,
  getConsentPolicy,
  getConsentStatus,
  grantResumeClassificationConsent,
  withdrawResumeClassificationConsent,
} from "../../api/studentApi";

import SkillList from "../../components/SkillList";

export default function ResumeUpload({
  embedded = false,
  onComplete,
}) {
  const navigate = useNavigate();

  const [file, setFile] = useState(null);
  const [result, setResult] = useState(null);

  const [error, setError] = useState("");
  const [consentError, setConsentError] = useState("");

  const [loading, setLoading] = useState(false);
  const [consentLoading, setConsentLoading] = useState(true);
  const [consentUpdating, setConsentUpdating] = useState(false);

  const [policy, setPolicy] = useState(null);
  const [consentGranted, setConsentGranted] = useState(null);

  // =====================================================
  // Load consent policy and current consent status
  // =====================================================

  useEffect(() => {
    let isMounted = true;

    async function loadConsentInformation() {
      setConsentLoading(true);
      setConsentError("");

      try {
        const [policyResponse, statusResponse] =
          await Promise.all([
            getConsentPolicy(),
            getConsentStatus(),
          ]);

        if (!isMounted) return;

        setPolicy(policyResponse);
        setConsentGranted(
          statusResponse?.consentGranted === true
        );
      } catch (requestError) {
        if (!isMounted) return;

        setConsentError(
          requestError.response?.data?.message ||
            "Unable to load consent information. You can still upload your resume."
        );
      } finally {
        if (isMounted) {
          setConsentLoading(false);
        }
      }
    }

    loadConsentInformation();

    return () => {
      isMounted = false;
    };
  }, []);

  // =====================================================
  // File validation
  // =====================================================

  function handleFileChange(event) {
    const selectedFile =
      event.target.files?.[0] || null;

    setFile(null);
    setResult(null);
    setError("");

    if (!selectedFile) {
      return;
    }

    const allowedTypes = [
      "application/pdf",
      "application/vnd.openxmlformats-officedocument.wordprocessingml.document",
      "application/msword",
    ];

    const allowedExtensions = [
      ".pdf",
      ".docx",
      ".doc",
    ];

    const lowerFileName =
      selectedFile.name.toLowerCase();

    const hasAllowedExtension =
      allowedExtensions.some((extension) =>
        lowerFileName.endsWith(extension)
      );

    const hasAllowedType =
      !selectedFile.type ||
      allowedTypes.includes(selectedFile.type);

    if (!hasAllowedType || !hasAllowedExtension) {
      setError(
        "Only PDF, DOC, and DOCX files are allowed."
      );
      return;
    }

    const maxFileSize = 5 * 1024 * 1024;

    if (selectedFile.size > maxFileSize) {
      setError(
        "The file must not exceed 5 MB."
      );
      return;
    }

    setFile(selectedFile);
  }

  // =====================================================
  // Grant consent
  // =====================================================

  async function handleGrantConsent() {
    if (!policy || consentGranted !== false) {
      return;
    }

    setConsentUpdating(true);
    setConsentError("");

    try {
      await grantResumeClassificationConsent();

      setConsentGranted(true);
    } catch (requestError) {
      setConsentError(
        requestError.response?.data?.message ||
          "Unable to grant consent. Please try again."
      );
    } finally {
      setConsentUpdating(false);
    }
  }

  // =====================================================
  // Withdraw consent
  // =====================================================

  async function handleWithdrawConsent() {
    if (consentGranted !== true) {
      return;
    }

    setConsentUpdating(true);
    setConsentError("");

    try {
      await withdrawResumeClassificationConsent();

      setConsentGranted(false);
    } catch (requestError) {
      setConsentError(
        requestError.response?.data?.message ||
          "Unable to withdraw consent. Please try again."
      );
    } finally {
      setConsentUpdating(false);
    }
  }

  // =====================================================
  // Resume upload
  // =====================================================

  async function handleSubmit(event) {
    event.preventDefault();

    setError("");
    setResult(null);

    if (!file) {
      setError(
        "Please select a PDF, DOC, or DOCX resume."
      );
      return;
    }

    setLoading(true);

    try {
      const response = await uploadResume(file);

      setResult(response);

      if (onComplete) {
        onComplete(response);
      }
    } catch (requestError) {
      setError(
        requestError.response?.data?.message ||
          requestError.message ||
          "Unable to upload resume."
      );
    } finally {
      setLoading(false);
    }
  }

  // =====================================================
  // AI classification response
  // =====================================================

  const classification =
    result?.resumeClassification;

  const classificationStatus =
    result?.resumeClassificationStatus;

  const predictedCategory =
    classification?.predicted_category ||
    classification?.predictedCategory;

  const modelVersion =
    classification?.model_version ||
    classification?.modelVersion;

  // =====================================================
  // Render
  // =====================================================

  return (
    <main style={styles.page}>
      <section style={styles.card}>
        {!embedded && (
          <button
            type="button"
            style={styles.backButton}
            onClick={() => navigate("/student")}
          >
            ← Back to dashboard
          </button>
        )}

        <h1 style={styles.heading}>
          Upload your resume
        </h1>

        <p style={styles.description}>
          Upload your current resume and THRIVYA will
          extract readable text and identify your skills.
        </p>

        <p style={styles.supportedFormats}>
          Supported formats: PDF, DOC, and DOCX.
          Maximum size: 5 MB.
        </p>

        {/* =================================================
            Optional AI classification consent
        ================================================== */}

        <section style={styles.consentCard}>
          <div style={styles.consentHeader}>
            <h2 style={styles.consentHeading}>
              AI Resume Classification
            </h2>

            <span style={styles.optionalBadge}>
              OPTIONAL
            </span>
          </div>

          <p style={styles.consentDescription}>
            Allow THRIVYA to process the extracted text
            of your uploaded resume using its AI service
            to identify a broad resume category.
          </p>

          {policy?.noticeText && (
            <div style={styles.policyNotice}>
              {policy.noticeText}
            </div>
          )}

          <div style={styles.consentStatus}>
            <span>Consent status</span>

            <strong
              style={{
                color:
                  consentGranted === true
                    ? "#15803d"
                    : consentGranted === false
                      ? "#b45309"
                      : "#64748b",
              }}
            >
              {consentLoading
                ? "Loading..."
                : consentGranted === true
                  ? "Granted"
                  : consentGranted === false
                    ? "Not granted"
                    : "Unknown"}
            </strong>
          </div>

          {consentError && (
            <p style={styles.error}>
              {consentError}
            </p>
          )}

          {!consentLoading &&
            consentGranted === false && (
              <button
                type="button"
                style={{
                  ...styles.grantButton,
                  opacity:
                    consentUpdating || !policy ? 0.6 : 1,
                }}
                onClick={handleGrantConsent}
                disabled={consentUpdating || !policy}
              >
                {consentUpdating
                  ? "Updating..."
                  : "I Agree - Enable AI Classification"}
              </button>
            )}

          {!consentLoading &&
            consentGranted === true && (
              <button
                type="button"
                style={styles.withdrawButton}
                onClick={handleWithdrawConsent}
                disabled={consentUpdating}
              >
                {consentUpdating
                  ? "Updating..."
                  : "Withdraw Consent"}
              </button>
            )}

          <p style={styles.privacyNote}>
            This processing is optional. Declining will
            not prevent you from uploading your resume
            or using other available THRIVYA features.
            You can withdraw your consent through your
            privacy settings.
          </p>
        </section>

        {/* =================================================
            Resume upload form
        ================================================== */}

        {error && (
          <p style={styles.error}>
            {error}
          </p>
        )}

        <form onSubmit={handleSubmit}>
          <label
            htmlFor="resumeFile"
            style={styles.label}
          >
            Resume file
          </label>

          <input
            id="resumeFile"
            type="file"
            accept=".pdf,.doc,.docx,application/pdf,application/msword,application/vnd.openxmlformats-officedocument.wordprocessingml.document"
            onChange={handleFileChange}
            style={styles.fileInput}
          />

          {file && (
            <div style={styles.fileInfo}>
              <p>
                <strong>Selected file:</strong>{" "}
                {file.name}
              </p>

              <p>
                <strong>Size:</strong>{" "}
                {(file.size / 1024).toFixed(1)} KB
              </p>

              <p>
                <strong>Type:</strong>{" "}
                {file.type || "Detected from extension"}
              </p>
            </div>
          )}

          <button
            type="submit"
            disabled={loading || !file}
            style={{
              ...styles.primaryButton,
              ...(loading || !file
                ? styles.disabledButton
                : {}),
            }}
          >
            {loading
              ? "Uploading and analyzing..."
              : "Upload resume"}
          </button>
        </form>

        {/* =================================================
            Upload result
        ================================================== */}

        {result && (
          <section style={styles.result}>
            <p style={styles.success}>
              {result.message ||
                "Resume uploaded successfully."}
            </p>

            {/* AI classification */}

            <div style={styles.classificationCard}>
              <h2 style={styles.resultHeading}>
                AI Resume Classification
              </h2>

              {classificationStatus === "COMPLETED" ? (
                <>
                  <p style={styles.classificationLabel}>
                    Predicted resume category
                  </p>

                  <strong style={styles.category}>
                    {predictedCategory ||
                      "No category was returned"}
                  </strong>

                  {modelVersion && (
                    <p style={styles.helperText}>
                      Model version: {modelVersion}
                    </p>
                  )}
                </>
              ) : classificationStatus ===
                "SKIPPED_NO_CONSENT" ? (
                <p style={styles.helperText}>
                  Classification was skipped because
                  consent was not granted. Your resume
                  was uploaded successfully.
                </p>
              ) : classificationStatus === "UNAVAILABLE" ? (
                <p style={styles.helperText}>
                  Your resume was uploaded successfully,
                  but the AI classification service was
                  unavailable.
                </p>
              ) : (
                <p style={styles.helperText}>
                  Classification status:{" "}
                  {classificationStatus || "Not provided"}
                </p>
              )}
            </div>

            {/* Extracted skills */}

            <h2 style={styles.resultHeading}>
              Extracted skills
            </h2>

            <SkillList
              skills={result.skills || []}
            />

            {/* Extracted text preview */}

            <h2 style={styles.resultHeading}>
              Extracted text preview
            </h2>

            {result.extractedText ? (
              <pre style={styles.preview}>
                {result.extractedText}
              </pre>
            ) : (
              <p style={styles.noText}>
                No readable text was found in this file.
              </p>
            )}

            {/* Continue to role selection */}

            {embedded && (
              <button
                type="button"
                onClick={() => {
                  if (onComplete) {
                    onComplete(result);
                  }
                }}
                style={styles.continueButton}
              >
                Continue to role selection
              </button>
            )}
          </section>
        )}
      </section>
    </main>
  );
}

// =====================================================
// Component styles
// =====================================================

const styles = {
  page: {
    minHeight: "100vh",
    padding: "32px",
    background: "#f4f7fb",
    boxSizing: "border-box",
  },

  card: {
    maxWidth: "900px",
    margin: "0 auto",
    padding: "32px",
    borderRadius: "18px",
    background: "white",
    boxShadow: "0 10px 30px rgba(15, 23, 42, 0.12)",
    boxSizing: "border-box",
  },

  backButton: {
    border: "none",
    background: "transparent",
    color: "#2563eb",
    cursor: "pointer",
    marginBottom: "20px",
    padding: 0,
    fontSize: "15px",
  },

  heading: {
    color: "#172033",
    marginBottom: "10px",
  },

  description: {
    color: "#475569",
    lineHeight: 1.6,
  },

  supportedFormats: {
    color: "#64748b",
    fontSize: "14px",
    marginBottom: "24px",
  },

  consentCard: {
    marginBottom: "28px",
    padding: "20px",
    border: "1px solid #dbeafe",
    borderRadius: "12px",
    background: "#f8fbff",
  },

  consentHeader: {
    display: "flex",
    justifyContent: "space-between",
    alignItems: "center",
    flexWrap: "wrap",
    gap: "12px",
  },

  consentHeading: {
    margin: 0,
    fontSize: "19px",
    color: "#172033",
  },

  optionalBadge: {
    padding: "5px 10px",
    borderRadius: "20px",
    background: "#dbeafe",
    color: "#1d4ed8",
    fontSize: "11px",
    fontWeight: 700,
  },

  consentDescription: {
    color: "#475569",
    fontSize: "14px",
    lineHeight: 1.6,
  },

  policyNotice: {
    padding: "14px",
    marginTop: "12px",
    marginBottom: "14px",
    background: "#ffffff",
    border: "1px solid #e2e8f0",
    borderRadius: "8px",
    color: "#475569",
    fontSize: "13px",
    lineHeight: 1.7,
  },

  consentStatus: {
    display: "flex",
    justifyContent: "space-between",
    gap: "12px",
    padding: "12px 0",
    borderTop: "1px solid #e2e8f0",
    borderBottom: "1px solid #e2e8f0",
    fontSize: "14px",
    color: "#334155",
  },

  grantButton: {
    marginTop: "16px",
    padding: "11px 16px",
    border: "none",
    borderRadius: "8px",
    background: "#2563eb",
    color: "#ffffff",
    fontWeight: 600,
    cursor: "pointer",
  },

  withdrawButton: {
    marginTop: "16px",
    padding: "11px 16px",
    border: "1px solid #fecaca",
    borderRadius: "8px",
    background: "#ffffff",
    color: "#b91c1c",
    fontWeight: 600,
    cursor: "pointer",
  },

  privacyNote: {
    marginBottom: 0,
    color: "#64748b",
    fontSize: "12px",
    lineHeight: 1.6,
  },

  label: {
    display: "block",
    marginBottom: "8px",
    fontWeight: 600,
    color: "#172033",
  },

  fileInput: {
    display: "block",
    width: "100%",
    marginBottom: "18px",
    padding: "12px",
    border: "1px solid #cbd5e1",
    borderRadius: "8px",
    background: "#ffffff",
    boxSizing: "border-box",
  },

  fileInfo: {
    marginBottom: "18px",
    padding: "12px 16px",
    borderRadius: "8px",
    background: "#f8fafc",
    color: "#475569",
    fontSize: "14px",
  },

  primaryButton: {
    display: "block",
    width: "100%",
    marginTop: "18px",
    padding: "13px 18px",
    border: "none",
    borderRadius: "8px",
    background: "#2563eb",
    color: "white",
    fontWeight: 600,
    cursor: "pointer",
  },

  continueButton: {
    display: "block",
    width: "100%",
    marginTop: "18px",
    padding: "13px 18px",
    border: "none",
    borderRadius: "8px",
    background: "#16a34a",
    color: "white",
    fontWeight: 600,
    cursor: "pointer",
  },

  disabledButton: {
    background: "#93c5fd",
    cursor: "not-allowed",
  },

  result: {
    marginTop: "32px",
    paddingTop: "24px",
    borderTop: "1px solid #e2e8f0",
  },

  resultHeading: {
    marginTop: "20px",
    marginBottom: "12px",
    fontSize: "19px",
    color: "#172033",
  },

  classificationCard: {
    marginTop: "20px",
    padding: "18px",
    border: "1px solid #dbeafe",
    borderRadius: "10px",
    background: "#f8fbff",
  },

  classificationLabel: {
    color: "#64748b",
    fontSize: "13px",
  },

  category: {
    display: "inline-block",
    color: "#1d4ed8",
    fontSize: "20px",
  },

  helperText: {
    color: "#64748b",
    fontSize: "13px",
    lineHeight: 1.6,
  },

  preview: {
    maxHeight: "300px",
    overflowY: "auto",
    padding: "16px",
    borderRadius: "8px",
    background: "#f8fafc",
    color: "#334155",
    whiteSpace: "pre-wrap",
    wordBreak: "break-word",
    lineHeight: 1.5,
  },

  noText: {
    padding: "12px",
    borderRadius: "8px",
    background: "#fff7ed",
    color: "#c2410c",
  },

  error: {
    marginBottom: "18px",
    padding: "10px",
    borderRadius: "8px",
    background: "#fee2e2",
    color: "#b91c1c",
    fontSize: "13px",
  },

  success: {
    marginBottom: "18px",
    padding: "10px",
    borderRadius: "8px",
    background: "#dcfce7",
    color: "#15803d",
  },
};
