package com.example.thrivya.service;

import com.example.thrivya.model.InterviewSchedule;
import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class InterviewScheduleConflictCheckerTest {

    private static InterviewSchedule schedule(String start, int minutes, String status) {
        return InterviewSchedule.builder()
                .startsAt(Instant.parse(start))
                .durationMinutes(minutes)
                .status(status)
                .build();
    }

    @Test
    void detectsPartialOverlap() {
        var existing = List.of(schedule("2026-12-22T10:00:00Z", 60, "SCHEDULED"));
        assertTrue(InterviewScheduleConflictChecker.hasConflict(
                existing, Instant.parse("2026-12-22T10:45:00Z"),
                Instant.parse("2026-12-22T11:30:00Z")));
    }

    @Test
    void allowsBackToBackInterviews() {
        var existing = List.of(schedule("2026-12-22T10:00:00Z", 60, "SCHEDULED"));
        assertFalse(InterviewScheduleConflictChecker.hasConflict(
                existing, Instant.parse("2026-12-22T11:00:00Z"),
                Instant.parse("2026-12-22T11:45:00Z")));
    }

    @Test
    void ignoresCancelledSchedules() {
        var existing = List.of(schedule("2026-12-22T10:00:00Z", 60, "CANCELLED"));
        assertFalse(InterviewScheduleConflictChecker.hasConflict(
                existing, Instant.parse("2026-12-22T10:15:00Z"),
                Instant.parse("2026-12-22T11:00:00Z")));
    }

    @Test
    void detectsConflictWhenRequestedWindowContainsExistingWindow() {
        var existing = List.of(schedule("2026-12-22T10:15:00Z", 30, "SCHEDULED"));
        assertTrue(InterviewScheduleConflictChecker.hasConflict(
                existing, Instant.parse("2026-12-22T10:00:00Z"),
                Instant.parse("2026-12-22T11:00:00Z")));
    }
}
