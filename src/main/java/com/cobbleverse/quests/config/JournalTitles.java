package com.cobbleverse.quests.config;

import com.google.gson.Gson;
import net.fabricmc.loader.api.FabricLoader;
import java.nio.file.*;
import com.cobbleverse.quests.CobbleverseQuests;

public record JournalTitles(String journal, String daily, String weekly, String event) {
    public static final JournalTitles DEFAULT = new JournalTitles("QUEST JOURNAL", "Daily", "Weekly", "Event");
    private static final Path FILE = FabricLoader.getInstance().getConfigDir().resolve("cobbleverse-quests/journal-titles.json");
    private static final Gson GSON = new Gson();
    private static JournalTitles current = DEFAULT;
    public static JournalTitles current() { return current; }
    public boolean valid() { return validTitle(journal) && validTitle(daily) && validTitle(weekly) && validTitle(event); }
    private static boolean validTitle(String s) { return s != null && !s.isBlank() && s.length() <= 40 && s.chars().noneMatch(c -> Character.isISOControl(c) || c == 167); }
    public static void load() {
        current = DEFAULT;
        try { if (Files.exists(FILE)) { JournalTitles t = GSON.fromJson(Files.readString(FILE), JournalTitles.class); if (t == null || !t.valid()) throw new IllegalArgumentException("Invalid titles"); current = t; } }
        catch (Exception e) { CobbleverseQuests.LOGGER.error("Could not load journal titles", e); }
    }
    public static boolean save(JournalTitles t) {
        if (t == null || !t.valid()) return false;
        Path temp = null;
        try { Files.createDirectories(FILE.getParent()); temp = Files.createTempFile(FILE.getParent(), "titles", ".tmp"); Files.writeString(temp, GSON.toJson(t));
            try { Files.move(temp, FILE, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE); } catch (AtomicMoveNotSupportedException e) { Files.move(temp, FILE, StandardCopyOption.REPLACE_EXISTING); }
            current = t; return true;
        } catch (Exception e) { CobbleverseQuests.LOGGER.error("Could not save journal titles", e); return false; }
        finally { if (temp != null) try { Files.deleteIfExists(temp); } catch (Exception ignored) {} }
    }
    public String tab(int i) { return switch(i) { case 0 -> daily; case 1 -> weekly; default -> event; }; }
}
