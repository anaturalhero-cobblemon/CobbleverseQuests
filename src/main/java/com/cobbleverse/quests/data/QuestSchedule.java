
package com.cobbleverse.quests.data;

import com.cobbleverse.quests.config.QuestDefinition;

import java.time.DayOfWeek;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.temporal.TemporalAdjusters;

public final class QuestSchedule {

    public static final ZoneId RESET_ZONE =
        ZoneId.of("America/Los_Angeles");

    private QuestSchedule() {}

    public static long now() {
        return System.currentTimeMillis();
    }

    private static boolean empty(String value) {
        return value == null || value.isBlank();
    }

    private static long parseDate(String value) {

        String date = value.trim().replace(' ', 'T');

        LocalDateTime local;

        if (date.length() == 10) {

            local = LocalDate.parse(date)
                .atStartOfDay();

        } else {

            local = LocalDateTime.parse(date);
        }

        return local.atZone(RESET_ZONE)
            .toInstant()
            .toEpochMilli();
    }

    public static long nextDailyReset(long time) {

        LocalDate today = Instant.ofEpochMilli(time)
            .atZone(RESET_ZONE)
            .toLocalDate();

        return today.plusDays(1)
            .atStartOfDay(RESET_ZONE)
            .toInstant()
            .toEpochMilli();
    }

    public static long nextWeeklyReset(long time) {

        LocalDate today = Instant.ofEpochMilli(time)
            .atZone(RESET_ZONE)
            .toLocalDate();

        LocalDate nextMonday = today.with(
            TemporalAdjusters.next(DayOfWeek.MONDAY)
        );

        return nextMonday
            .atStartOfDay(RESET_ZONE)
            .toInstant()
            .toEpochMilli();
    }

    public static long eventStart(
            QuestDefinition quest) {

        if (empty(quest.eventStart)) {
            return 0L;
        }

        return parseDate(quest.eventStart);
    }

    public static long eventEnd(
            QuestDefinition quest) {

        if (empty(quest.eventEnd)) {
            return Long.MAX_VALUE;
        }

        return parseDate(quest.eventEnd);
    }

    public static boolean isEventActive(
            QuestDefinition quest, long time) {

        if (quest == null
                || !quest.enabled
                || !"event".equalsIgnoreCase(
                    quest.period)) {

            return false;
        }

        try {

            long start = eventStart(quest);
            long end = eventEnd(quest);

            return end > start
                && time >= start
                && time < end;

        } catch (RuntimeException exception) {

            // Invalid dates must never activate an event.
            return false;
        }
    }

    public static long expiration(
            QuestDefinition quest, long time) {

        if ("daily".equalsIgnoreCase(quest.period)) {
            return nextDailyReset(time);
        }

        if ("weekly".equalsIgnoreCase(quest.period)) {
            return nextWeeklyReset(time);
        }

        if ("event".equalsIgnoreCase(quest.period)) {

            try {
                return eventEnd(quest);
            } catch (RuntimeException exception) {
                return 0L;
            }
        }

        return 0L;
    }
}
