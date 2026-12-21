package com.example.thrivya.service;

import com.example.thrivya.model.RoleOnetMapping;
import org.springframework.dao.DataAccessException;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;

import java.util.List;

/**
 * Resolves only human-approved mappings. Pending and rejected candidates
 * are intentionally invisible to the application inference workflow.
 */
@Service
public class RoleOnetMappingService {

    private static final String FIND_APPROVED_MAPPING = """
            SELECT role_title,
                   onet_soc_code,
                   occupation_title,
                   candidate_rank,
                   dataset_version
            FROM thrivya_reference.role_onet_mappings
            WHERE LOWER(BTRIM(role_title)) = LOWER(BTRIM(?))
              AND review_status = 'APPROVED'
            ORDER BY candidate_rank, onet_soc_code
            """;

    private final JdbcTemplate jdbcTemplate;

    public RoleOnetMappingService(JdbcTemplate jdbcTemplate) {
        this.jdbcTemplate = jdbcTemplate;
    }


    /**
     * Returns only reviewed/approved application-role mappings.
     * Pending candidate mappings are deliberately excluded from inference.
     */
    public List<RoleOnetMapping> findAllApprovedMappings(String datasetVersion) {
        if (datasetVersion == null || datasetVersion.isBlank()) {
            throw new ResponseStatusException(
                    HttpStatus.BAD_GATEWAY,
                    "The role ranker did not provide a dataset version."
            );
        }

        try {
            return jdbcTemplate.query(
                    """
                    SELECT role_title,
                           onet_soc_code,
                           occupation_title,
                           candidate_rank,
                           dataset_version
                    FROM thrivya_reference.role_onet_mappings
                    WHERE review_status = 'APPROVED'
                      AND dataset_version = ?
                    ORDER BY role_title, candidate_rank, onet_soc_code
                    """,
                    (rs, rowNum) -> new RoleOnetMapping(
                            rs.getString("role_title"),
                            rs.getString("onet_soc_code"),
                            rs.getString("occupation_title"),
                            rs.getInt("candidate_rank"),
                            rs.getString("dataset_version")
                    ),
                    datasetVersion
            );
        } catch (DataAccessException exception) {
            throw new ResponseStatusException(
                    HttpStatus.SERVICE_UNAVAILABLE,
                    "The THRIVYA O*NET role-mapping catalogue is unavailable.",
                    exception
            );
        }
    }


    /**
     * Returns approved mappings for the newest imported O*NET snapshot.
     * Dataset versions use the ISO date format (yyyy-MM-dd), so MAX selects
     * the latest snapshot consistently.
     */
    public List<RoleOnetMapping> findAllApprovedMappingsForLatestDataset() {
        try {
            return jdbcTemplate.query(
                    """
                    SELECT m.role_title,
                           m.onet_soc_code,
                           m.occupation_title,
                           m.candidate_rank,
                           m.dataset_version
                    FROM thrivya_reference.role_onet_mappings m
                    WHERE m.review_status = 'APPROVED'
                      AND m.dataset_version = (
                          SELECT MAX(o.dataset_version)
                          FROM thrivya_reference.onet_occupations o
                      )
                    ORDER BY m.role_title, m.candidate_rank, m.onet_soc_code
                    """,
                    (rs, rowNum) -> new RoleOnetMapping(
                            rs.getString("role_title"),
                            rs.getString("onet_soc_code"),
                            rs.getString("occupation_title"),
                            rs.getInt("candidate_rank"),
                            rs.getString("dataset_version")
                    )
            );
        } catch (DataAccessException exception) {
            throw new ResponseStatusException(
                    HttpStatus.SERVICE_UNAVAILABLE,
                    "The approved THRIVYA role mappings could not be loaded.",
                    exception
            );
        }
    }

    public RoleOnetMapping resolveApprovedMapping(String roleTitle) {
        if (roleTitle == null || roleTitle.isBlank()) {
            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    "A selected THRIVYA role is required."
            );
        }

        final List<RoleOnetMapping> mappings;
        try {
            mappings = jdbcTemplate.query(
                    FIND_APPROVED_MAPPING,
                    (rs, rowNum) -> new RoleOnetMapping(
                            rs.getString("role_title"),
                            rs.getString("onet_soc_code"),
                            rs.getString("occupation_title"),
                            rs.getInt("candidate_rank"),
                            rs.getString("dataset_version")
                    ),
                    roleTitle
            );
        } catch (DataAccessException exception) {
            throw new ResponseStatusException(
                    HttpStatus.SERVICE_UNAVAILABLE,
                    "The THRIVYA O*NET role-mapping catalogue is unavailable.",
                    exception
            );
        }

        if (mappings.isEmpty()) {
            throw new ResponseStatusException(
                    HttpStatus.NOT_FOUND,
                    "No approved O*NET mapping exists for role: " + roleTitle
            );
        }

        if (mappings.size() != 1) {
            throw new ResponseStatusException(
                    HttpStatus.CONFLICT,
                    "Expected exactly one approved O*NET mapping for role '"
                            + roleTitle + "' but found " + mappings.size()
                            + ". Resolve the mapping review conflict first."
            );
        }

        return mappings.getFirst();
    }
}
