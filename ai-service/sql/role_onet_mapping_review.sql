-- THRIVYA Stage 2: verify role-to-O*NET candidate mappings.
-- Read-only queries; safe to run before reviewing/approving candidates.

-- 1. Inspect all candidate rows.
SELECT
    id,
    role_title,
    role_domain,
    candidate_rank,
    onet_soc_code,
    occupation_title,
    review_status,
    dataset_version,
    rationale,
    reviewed_by,
    reviewed_at
FROM thrivya_reference.role_onet_mappings
ORDER BY role_title, candidate_rank, onet_soc_code;

-- 2. Count candidates and statuses by THRIVYA role.
SELECT
    role_title,
    COUNT(*) AS candidate_count,
    COUNT(*) FILTER (WHERE review_status = 'APPROVED') AS approved_count,
    COUNT(*) FILTER (WHERE review_status = 'PENDING') AS pending_count,
    COUNT(*) FILTER (WHERE review_status = 'REJECTED') AS rejected_count
FROM thrivya_reference.role_onet_mappings
GROUP BY role_title
ORDER BY role_title;

-- 3. Check that every candidate references an occupation in the same snapshot.
SELECT m.*
FROM thrivya_reference.role_onet_mappings m
LEFT JOIN thrivya_reference.onet_occupations o
  ON o.onet_soc_code = m.onet_soc_code
 AND o.dataset_version = m.dataset_version
WHERE o.id IS NULL;

-- Expected result for query 3: zero rows.

-- 4. Overall counts.
SELECT
    COUNT(*) AS total_candidates,
    COUNT(DISTINCT role_title) AS distinct_thrivya_roles,
    COUNT(*) FILTER (WHERE review_status = 'APPROVED') AS approved,
    COUNT(*) FILTER (WHERE review_status = 'PENDING') AS pending,
    COUNT(*) FILTER (WHERE review_status = 'REJECTED') AS rejected
FROM thrivya_reference.role_onet_mappings;
