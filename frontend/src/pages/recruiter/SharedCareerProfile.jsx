import { useParams, useSearchParams } from "react-router-dom";
import useCareerQuery from "../../hooks/useCareerQuery";
import CareerProfileView from "../../components/career/CareerProfileView";
import {
  CareerPage,
  Notice,
  QueryState,
} from "../../components/career/CareerUI";

export default function SharedCareerProfile() {
  const { shareId, studentId } = useParams();
  const [searchParams] = useSearchParams();
  const jobId = searchParams.get("jobId");
  const referenceId = shareId || studentId;
  const legacyStudentRoute = !shareId && Boolean(studentId);

  const valid = /^[1-9]\d*$/.test(referenceId || "");

  const query = useCareerQuery(
    valid && /^[1-9]\d*$/.test(jobId || "")
      ? legacyStudentRoute
        ? `/recruiter/candidates/${studentId}/career-profile?jobId=${jobId}`
        : `/recruiter/shared-profiles/${shareId}/career-profile?jobId=${jobId}`
      : null
  );

  return (
    <CareerPage
      title="Shared candidate career profile"
      backTo="/recruiter/career-evidence"
      description="Review scoped claims, evidence, and limitations before assessing technical depth."
    >
      {!valid && (
        <Notice type="error">Invalid profile-share reference or job ID.</Notice>
      )}

      {valid && (
        <button
          className="career-button career-button-secondary"
          onClick={query.reload}
          disabled={query.loading}
        >
          Refresh permissions and profile
        </button>
      )}

      <QueryState loading={query.loading} error={query.error} />

      {query.data && (
        <CareerProfileView
          profile={query.data}
          hideStudentId
          evidenceBasePath={
            legacyStudentRoute
              ? `/recruiter/career-evidence/candidates/${studentId}/artifacts`
              : `/recruiter/career-evidence/shared/${shareId}/evidence`
          }
          evidenceQuery={`?jobId=${jobId}`}
        />
      )}
    </CareerPage>
  );
}