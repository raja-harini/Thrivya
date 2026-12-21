
CREATE SCHEMA IF NOT EXISTS thrivya_reference;

CREATE TABLE IF NOT EXISTS thrivya_reference.onet_occupations (
    id BIGSERIAL PRIMARY KEY,
    onet_soc_code VARCHAR(32) NOT NULL,
    occupation_title TEXT NOT NULL,
    description TEXT,
    dataset_version VARCHAR(32) NOT NULL,
    imported_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    CONSTRAINT uq_onet_occupation_snapshot UNIQUE (onet_soc_code, dataset_version)
);

CREATE TABLE IF NOT EXISTS thrivya_reference.skill_crosswalk (
    id BIGSERIAL PRIMARY KEY,
    onet_skill VARCHAR(500) NOT NULL,
    onet_skill_key VARCHAR(500) NOT NULL,
    onet_element_ids TEXT,
    skill_group VARCHAR(40) NOT NULL,
    source VARCHAR(80) NOT NULL,
    canonical_skill TEXT,
    esco_uri TEXT,
    aliases TEXT,
    esco_skill_type VARCHAR(100),
    esco_reuse_level VARCHAR(100),
    mapping_method VARCHAR(50) NOT NULL,
    match_score NUMERIC(6,5),
    review_status VARCHAR(30) NOT NULL,
    dataset_version VARCHAR(32) NOT NULL,
    technology_key VARCHAR(500),
    imported_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    CONSTRAINT uq_skill_crosswalk_snapshot
        UNIQUE (skill_group, onet_skill_key, dataset_version),
    CONSTRAINT ck_skill_crosswalk_group
        CHECK (skill_group IN ('ESSENTIAL_SKILL', 'SOFTWARE_SKILL')),
    CONSTRAINT ck_skill_crosswalk_review
        CHECK (review_status IN ('PENDING', 'UNMATCHED', 'APPROVED', 'REJECTED'))
);

CREATE TABLE IF NOT EXISTS thrivya_reference.onet_occupation_skills (
    id BIGSERIAL PRIMARY KEY,
    occupation_id BIGINT NOT NULL
        REFERENCES thrivya_reference.onet_occupations(id),
    crosswalk_id BIGINT NOT NULL
        REFERENCES thrivya_reference.skill_crosswalk(id),
    element_id VARCHAR(80) NOT NULL,
    skill_label TEXT NOT NULL,
    data_value NUMERIC(12,5),
    scale_name VARCHAR(100),
    source_date VARCHAR(20),
    source VARCHAR(80) NOT NULL,
    skill_group VARCHAR(40) NOT NULL,
    hot_technology BOOLEAN,
    in_demand BOOLEAN,
    dataset_version VARCHAR(32) NOT NULL,
    source_row_hash CHAR(64) NOT NULL UNIQUE,
    imported_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE INDEX IF NOT EXISTS idx_onet_occ_skills_occupation
    ON thrivya_reference.onet_occupation_skills (occupation_id);
CREATE INDEX IF NOT EXISTS idx_onet_occ_skills_crosswalk
    ON thrivya_reference.onet_occupation_skills (crosswalk_id);
CREATE INDEX IF NOT EXISTS idx_skill_crosswalk_esco_uri
    ON thrivya_reference.skill_crosswalk (esco_uri);
CREATE INDEX IF NOT EXISTS idx_skill_crosswalk_technology_key
    ON thrivya_reference.skill_crosswalk (technology_key);


-- THRIVYA application-role to O*NET occupation candidate mappings.
-- Candidate rows start PENDING and must not be used by skill-gap inference
-- until review_status = 'APPROVED'.
CREATE TABLE IF NOT EXISTS thrivya_reference.role_onet_mappings (
    id BIGSERIAL PRIMARY KEY,
    role_title TEXT NOT NULL,
    role_domain TEXT,
    onet_soc_code VARCHAR(32) NOT NULL,
    occupation_title TEXT NOT NULL,
    candidate_rank INTEGER NOT NULL,
    rationale TEXT NOT NULL,
    review_status VARCHAR(20) NOT NULL DEFAULT 'PENDING',
    dataset_version VARCHAR(32) NOT NULL,
    reviewed_by TEXT,
    reviewed_at TIMESTAMPTZ,
    imported_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    CONSTRAINT uq_role_onet_candidate_snapshot
        UNIQUE (role_title, onet_soc_code, dataset_version),
    CONSTRAINT ck_role_onet_review_status
        CHECK (review_status IN ('PENDING', 'APPROVED', 'REJECTED')),
    CONSTRAINT fk_role_onet_occupation_snapshot
        FOREIGN KEY (onet_soc_code, dataset_version)
        REFERENCES thrivya_reference.onet_occupations (onet_soc_code, dataset_version)
);

CREATE INDEX IF NOT EXISTS idx_role_onet_mapping_role
    ON thrivya_reference.role_onet_mappings (role_title, review_status);
CREATE INDEX IF NOT EXISTS idx_role_onet_mapping_code
    ON thrivya_reference.role_onet_mappings (onet_soc_code, dataset_version);
