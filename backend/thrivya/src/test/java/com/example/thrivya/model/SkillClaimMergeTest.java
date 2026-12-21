package com.example.thrivya.model;

import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;

class SkillClaimMergeTest {

    @Test
    void mergeClaimTextNormalizesLegacyEscapedNewlinesAndRemovesDuplicates() {
        SkillClaim claim = SkillClaim.builder()
                .claimText("Resume mentions Java.\\nStudent listed Java as a skill."
                        + "\\nResume mentions Java.")
                .build();

        claim.mergeClaimText("Student listed Java as a skill.");

        assertEquals(
                "Resume mentions Java.\nStudent listed Java as a skill.",
                claim.getClaimText()
        );
    }

    @Test
    void mergeSourceProvenanceReplacesDuplicateSourceKeysAndNormalizesLegacySeparators() {
        SkillClaim claim = SkillClaim.builder()
                .sourceType("RESUME_TEXT")
                .sourceProvenance(
                        "RESUME_TEXT#legacy | Java | Resume mentions Java."
                                + "\\nRESUME_TEXT#legacy | Java | Resume mentions Java."
                )
                .build();

        claim.mergeSourceProvenance(
                "MANUAL_PROGRESS#4 | Java | Completed a Java OOP mini project."
        );

        assertEquals(
                "RESUME_TEXT#legacy | Java | Resume mentions Java.\n"
                        + "MANUAL_PROGRESS#4 | Java | Completed a Java OOP mini project.",
                claim.getSourceProvenance()
        );
        assertEquals(
                List.of("RESUME_TEXT", "MANUAL_PROGRESS"),
                claim.getClaimSources()
        );
    }
}
