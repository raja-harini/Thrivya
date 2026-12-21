package com.example.thrivya.model;

/** Approved THRIVYA-role to O*NET occupation mapping from the reference schema. */
public record RoleOnetMapping(
        String roleTitle,
        String onetSocCode,
        String occupationTitle,
        Integer candidateRank,
        String datasetVersion
) {
}
