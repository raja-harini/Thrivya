package com.example.thrivya.service;

import com.example.thrivya.model.SkillClaim;
import com.example.thrivya.model.User;
import jakarta.persistence.EntityManager;
import jakarta.persistence.TypedQuery;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.*;

class ClaimProvenanceOwnershipServiceTest {

    @Test
    void onlyReturnsProvenanceWhoseSourceRecordBelongsToClaimOwner() {
        EntityManager entityManager = mock(EntityManager.class);
        @SuppressWarnings("unchecked")
        TypedQuery<Long> query = mock(TypedQuery.class);

        when(entityManager.createQuery(anyString(), eq(Long.class))).thenReturn(query);
        when(query.setParameter(eq("sourceId"), anyLong())).thenReturn(query);
        when(query.setParameter(eq("ownerId"), anyLong())).thenReturn(query);
        when(query.getSingleResult()).thenReturn(1L, 0L);

        User owner = user(7L);
        SkillClaim claim = SkillClaim.builder()
                .user(owner)
                .sourceType("RESUME_TEXT")
                .sourceRecordId(12L)
                .sourceProvenance(
                        "RESUME_TEXT#12 | Java | Current student's resume excerpt."
                                + "\\nRESUME_TEXT#99 | Java | Another student's resume excerpt."
                )
                .build();

        ClaimProvenanceOwnershipService service =
                new ClaimProvenanceOwnershipService(entityManager);

        assertEquals(
                List.of("RESUME_TEXT#12 | Java | Current student's resume excerpt."),
                service.getOwnedProvenanceLines(owner, claim)
        );
        verify(entityManager, times(2)).createQuery(anyString(), eq(Long.class));
    }

    @Test
    void rejectsProvenanceWhenClaimOwnerDoesNotMatchRequestedOwner() {
        EntityManager entityManager = mock(EntityManager.class);
        User actualOwner = user(7L);
        User otherUser = user(8L);
        SkillClaim claim = SkillClaim.builder()
                .user(actualOwner)
                .sourceType("MANUAL_INPUT")
                .sourceProvenance("MANUAL_INPUT#profile | Java | Listed by owner.")
                .build();

        ClaimProvenanceOwnershipService service =
                new ClaimProvenanceOwnershipService(entityManager);

        assertTrue(service.getOwnedProvenanceLines(otherUser, claim).isEmpty());
        verifyNoInteractions(entityManager);
    }

    private User user(Long id) {
        User user = new User();
        user.setId(id);
        return user;
    }
}
