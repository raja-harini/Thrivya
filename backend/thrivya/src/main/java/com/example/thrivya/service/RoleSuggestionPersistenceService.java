package com.example.thrivya.service;

import com.example.thrivya.model.RoleSuggestion;
import com.example.thrivya.repository.RoleSuggestionRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

/**
 * Replaces a student's generated role suggestions atomically.
 *
 * Kept separate from RoleService so the remote AI inference call does not
 * execute while a database transaction is open.
 */
@Service
@RequiredArgsConstructor
public class RoleSuggestionPersistenceService {

    private final RoleSuggestionRepository suggestionRepository;

    @Transactional
    public void replaceSuggestions(
            Long profileId,
            List<RoleSuggestion> suggestions
    ) {
        suggestionRepository.deleteAllByProfileId(profileId);
        suggestionRepository.saveAll(suggestions);
    }
}
