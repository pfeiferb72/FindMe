package at.findme.common.settings;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import at.findme.common.error.ApiException;

/**
 * Laufzeitkonfiguration aus der Tabelle {@code system_settings} (Kap. 7.5). Werte werden
 * zwischengespeichert und nach Änderungen sofort neu geladen – ohne Neustart der Anwendung.
 */
@Service
public class SettingsService {

    /** Ein Eintrag der Systemkonfiguration. */
    public record Setting(String key, String value, String valueType, String description) {
    }

    private final JdbcTemplate jdbc;
    private final Map<String, Setting> cache = new ConcurrentHashMap<>();
    private volatile boolean loaded;

    public SettingsService(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    private void ensureLoaded() {
        if (!loaded) {
            reload();
        }
    }

    public synchronized void reload() {
        Map<String, Setting> fresh = new LinkedHashMap<>();
        jdbc.query("select key, value, value_type, description from system_settings order by key", rs -> {
            fresh.put(rs.getString(1), new Setting(rs.getString(1), rs.getString(2), rs.getString(3), rs.getString(4)));
        });
        cache.clear();
        cache.putAll(fresh);
        loaded = true;
    }

    public List<Setting> all() {
        ensureLoaded();
        List<Setting> list = new ArrayList<>(cache.values());
        list.sort((a, b) -> a.key().compareTo(b.key()));
        return list;
    }

    public String getString(String key, String fallback) {
        ensureLoaded();
        Setting s = cache.get(key);
        return s == null ? fallback : s.value();
    }

    public int getInt(String key, int fallback) {
        String v = getString(key, null);
        if (v == null) {
            return fallback;
        }
        try {
            return Integer.parseInt(v.trim());
        } catch (NumberFormatException e) {
            return fallback;
        }
    }

    public boolean getBool(String key, boolean fallback) {
        String v = getString(key, null);
        return v == null ? fallback : Boolean.parseBoolean(v.trim());
    }

    public List<String> getList(String key) {
        String v = getString(key, "");
        if (v.isBlank()) {
            return Collections.emptyList();
        }
        List<String> out = new ArrayList<>();
        for (String s : Arrays.asList(v.split(","))) {
            if (!s.isBlank()) {
                out.add(s.trim());
            }
        }
        return out;
    }

    /** Liefert einen sprachabhängigen Text {@code prefix + "." + lang} mit Rückfall auf Deutsch. */
    public String localized(String prefix, String lang) {
        String v = getString(prefix + "." + normalizeLanguage(lang), null);
        return v != null ? v : getString(prefix + ".de", "");
    }

    public String normalizeLanguage(String lang) {
        if (lang == null) {
            return "de";
        }
        String l = lang.trim().toLowerCase();
        if (l.length() > 2) {
            l = l.substring(0, 2);
        }
        return getList("system.supportedLanguages").contains(l) ? l : "de";
    }

    public boolean maintenanceMode() {
        return getBool("system.maintenanceMode", false);
    }

    /**
     * Aktualisiert Einstellungen nach Typprüfung. Neue Schlüssel für öffentliche Texte
     * ({@code text.*}) dürfen angelegt werden, andere Schlüssel nur geändert.
     */
    @Transactional
    public List<String> update(Map<String, String> values, Long actorUserId) {
        ensureLoaded();
        List<String> changed = new ArrayList<>();
        for (Map.Entry<String, String> e : values.entrySet()) {
            String key = e.getKey();
            String value = e.getValue() == null ? "" : e.getValue();
            Setting current = cache.get(key);
            if (current == null) {
                if (!key.matches("text\\.[a-zA-Z0-9_.]{1,90}")) {
                    throw ApiException.badRequest("UNKNOWN_SETTING", "Unbekannte Einstellung: " + key);
                }
                jdbc.update("insert into system_settings (key, value, value_type, description, updated_by) values (?, ?, 'TEXT', 'Öffentlicher Text', ?)",
                        key, value, actorUserId);
                changed.add(key);
                continue;
            }
            validate(current, value);
            if (!value.equals(current.value())) {
                jdbc.update("update system_settings set value = ?, updated_at = now(), updated_by = ? where key = ?",
                        value, actorUserId, key);
                changed.add(key);
            }
        }
        reload();
        return changed;
    }

    private static void validate(Setting s, String value) {
        switch (s.valueType()) {
            case "INT" -> {
                try {
                    if (Integer.parseInt(value.trim()) < 0) {
                        throw ApiException.badRequest("INVALID_SETTING", s.key() + " darf nicht negativ sein");
                    }
                } catch (NumberFormatException ex) {
                    throw ApiException.badRequest("INVALID_SETTING", s.key() + " muss eine ganze Zahl sein");
                }
            }
            case "BOOL" -> {
                if (!value.equals("true") && !value.equals("false")) {
                    throw ApiException.badRequest("INVALID_SETTING", s.key() + " muss true oder false sein");
                }
            }
            case "LIST" -> {
                if (!value.matches("[a-zA-Z0-9_\\-]+(,[a-zA-Z0-9_\\-]+)*")) {
                    throw ApiException.badRequest("INVALID_SETTING", s.key() + " muss eine kommagetrennte Liste sein");
                }
            }
            default -> {
                if (value.length() > 10_000) {
                    throw ApiException.badRequest("INVALID_SETTING", s.key() + " ist zu lang");
                }
            }
        }
        if (s.key().equals("retention.deletedAccountDays") && Integer.parseInt(value.trim()) > 30) {
            throw ApiException.badRequest("INVALID_SETTING", "Gelöschte Konten müssen innerhalb von 30 Tagen bereinigt werden");
        }
    }
}
