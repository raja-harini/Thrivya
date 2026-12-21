package com.example.thrivya.service;

import com.example.thrivya.model.InterviewSchedule;

import java.time.Duration;
import java.time.Instant;
import java.util.Collection;

/**
 * Detects overlapping scheduled interview time windows.
 * Cancelled schedules do not reserve an interviewer's or student's time.
 */
public final class InterviewScheduleConflictChecker {
    private InterviewScheduleConflictChecker() {}

    public static boolean hasConflict(
            Collection<InterviewSchedule> existing,
            Instant requestedStart,
            Instant requestedEnd) {
        if (existing == null || requestedStart == null || requestedEnd == null) {
            return false;
        }
        for (InterviewSchedule schedule : existing) {
            if (schedule == null || schedule.getStartsAt() == null
                    || schedule.getDurationMinutes() == null
                    || "CANCELLED".equalsIgnoreCase(schedule.getStatus())) {
                continue;
            }
            Instant existingStart = schedule.getStartsAt();
            Instant existingEnd = existingStart.plus(Duration.ofMinutes(schedule.getDurationMinutes()));
            if (existingStart.isBefore(requestedEnd) && existingEnd.isAfter(requestedStart)) {
                return true;
            }
        }
        return false;
    }
}
