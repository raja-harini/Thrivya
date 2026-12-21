import { useEffect, useCallback, useState } from "react";
import { Link } from "react-router-dom";

import useCareerQuery from "../../hooks/useCareerQuery";
import CareerProfileView from "../../components/career/CareerProfileView";
import ImportClaimsButton from "../../components/career/ImportClaimsButton";
import {
  CareerPage,
  QueryState,
} from "../../components/career/CareerUI";

import { syncClaims } from "../../api/careerEvidenceApi";

export default function CareerEvidenceProfile() {
  const query = useCareerQuery("/student/career-profile");
  const reloadCareerQuery = query.reload;
  const [syncError, setSyncError] = useState("");

  const loadProfile = useCallback(async () => {
    try {
      await syncClaims();
      setSyncError("");
      reloadCareerQuery();
    } catch (requestError) {
      setSyncError(
        requestError.response?.data?.message ||
          "Unable to load career profile"
      );
    }
  }, [reloadCareerQuery]);

  useEffect(() => {
    let active = true;

    syncClaims()
      .then(() => {
        if (!active) return;
        setSyncError("");
        reloadCareerQuery();
      })
      .catch((requestError) => {
        if (!active) return;
        setSyncError(
          requestError.response?.data?.message ||
            "Unable to load career profile"
        );
      });

    return () => {
      active = false;
    };
  }, [reloadCareerQuery]);

  return (
    <CareerPage
      title="My career evidence profile"
      description="Understand what you claim, what evidence exists, and what reviewers have actually checked."
    >
      <div className="career-actions">
        <Link className="career-button" to="/student/career-evidence/claims">
          Manage claims and evidence
        </Link>
        <Link
          className="career-button career-button-secondary"
          to="/student/career-evidence/sharing"
        >
          Manage recruiter sharing
        </Link>
        <button
          className="career-button career-button-secondary"
          onClick={loadProfile}
          disabled={query.loading}
        >
          Refresh profile
        </button>
      </div>

      <ImportClaimsButton onDone={loadProfile} />

      <QueryState loading={query.loading} error={syncError || query.error} />

      {query.data && (
        <CareerProfileView
          profile={query.data}
          evidenceBasePath="/student/career-evidence/artifacts"
        />
      )}
    </CareerPage>
  );
}
