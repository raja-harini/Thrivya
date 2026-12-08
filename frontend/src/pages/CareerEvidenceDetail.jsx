import { useParams, useSearchParams } from "react-router-dom";

import useCareerQuery from "../hooks/useCareerQuery";

import EvidenceDetails from "../components/career/EvidenceDetails";

import {
  CareerPage,
  Notice,
  QueryState,
} from "../components/career/CareerUI";

export default function CareerEvidenceDetail({
  audience = "student",
  accessMode = "studentId",
}) {
  const { artifactId, studentId, shareId } = useParams();
  const [searchParams] = useSearchParams();
  const jobId = searchParams.get("jobId");

  const validArtifact = /^[1-9]\d*$/.test(
    artifactId || ""
  );

  const validStudent = audience !== "recruiter" || (accessMode === "share"
    ? /^[1-9]\d*$/.test(shareId || "") && /^[1-9]\d*$/.test(jobId || "")
    : /^[1-9]\d*$/.test(studentId || ""));

  const valid = validArtifact && validStudent;

  const path = !valid
    ? null
    : audience === "recruiter"
    ? accessMode === "share"
      ? `/recruiter/shared-profiles/${shareId}/evidence/${artifactId}?jobId=${jobId}`
      : `/recruiter/candidates/${studentId}/evidence/${artifactId}?jobId=${jobId}`
    : `/student/career-profile/evidence/${artifactId}`;

  const query = useCareerQuery(path);

  return (
    <CareerPage
      title="Evidence and review details"
      description="Inspect the submitted material and the exact scope of any review."
      backTo={
        audience === "recruiter"
          ? accessMode === "share"
            ? `/recruiter/career-evidence/shared/${shareId}?jobId=${jobId}`
            : `/recruiter/career-evidence/candidates/${studentId}`
          : "/student/career-evidence"
      }
    >
      {!valid && (
        <Notice type="error">
          Invalid profile-share reference or artifact identifier.
        </Notice>
      )}

      <QueryState
        loading={query.loading}
        error={query.error}
      />

      {query.data && (
        <EvidenceDetails evidence={query.data} />
      )}
    </CareerPage>
  );
}