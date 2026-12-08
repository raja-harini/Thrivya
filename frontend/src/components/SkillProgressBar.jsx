
import React from "react";

export default function SkillProgressBar({
  progressUpdates = [],
}) {
  if (!progressUpdates.length) {
    return (
      <section>
        <h2>Learning progress</h2>
        <p>No learning progress updates found.</p>
      </section>
    );
  }

  return (
    <section>
      <h2>Learning progress</h2>

      {progressUpdates.map((update, index) => (
        <article
          className="career-skill"
          key={`${update.skillName}-${update.createdAt}-${index}`}
        >
          <div className="career-row">
            <strong>
              {update.skillName || "General learning"}
            </strong>

            {update.reportedLevel != null && (
              <span>
                Level: {update.reportedLevel}
              </span>
            )}
          </div>

          <p>{update.updateText}</p>

          {update.createdAt && (
            <small>
              {new Date(
                update.createdAt
              ).toLocaleDateString()}
            </small>
          )}
        </article>
      ))}
    </section>
  );
}
