import { useCallback, useEffect, useState } from "react";
import {
  careerErrorMessage,
  getCareerData,
} from "../api/careerEvidenceApi";

export default function useCareerQuery(path) {
  const [result, setResult] = useState({
    path,
    revision: 0,
    data: null,
    loading: Boolean(path),
    error: "",
  });
  const [revision, setRevision] = useState(0);

  const reload = useCallback(() => {
    setRevision((value) => value + 1);
  }, []);

  useEffect(() => {
    if (!path) {
      return undefined;
    }

    const controller = new AbortController();
    let active = true;

    getCareerData(path, controller.signal)
      .then((data) => {
        if (active) {
          setResult({ path, revision, data, loading: false, error: "" });
        }
      })
      .catch((requestError) => {
        if (active && !controller.signal.aborted) {
          setResult({
            path,
            revision,
            data: null,
            loading: false,
            error: careerErrorMessage(requestError),
          });
        }
      });

    return () => {
      active = false;
      controller.abort();
    };
  }, [path, revision]);

  const isCurrentPath = result.path === path && result.revision === revision;

  return {
    data: isCurrentPath ? result.data : null,
    loading: path ? (!isCurrentPath || result.loading) : false,
    error: isCurrentPath ? result.error : "",
    reload,
  };
}
