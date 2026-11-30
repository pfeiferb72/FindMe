package at.findme.notification;

import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import at.findme.common.error.ApiException;

/** E-Mail-Vorlagen aus der Datenbank, ohne Programmänderung pflegbar (Kap. 7.5). */
@Service
public class EmailTemplateService {

    public record Template(String code, String language, String subject, String body) {
    }

    public record Rendered(String subject, String body) {
    }

    private static final Pattern PLACEHOLDER = Pattern.compile("\\{\\{([a-zA-Z0-9_]+)}}");

    private final JdbcTemplate jdbc;

    public EmailTemplateService(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    public Optional<Template> find(String code, String language) {
        List<Template> list = jdbc.query(
                "select code, language, subject, body from email_templates where code = ? and language = ?",
                (rs, i) -> new Template(rs.getString(1), rs.getString(2), rs.getString(3), rs.getString(4)),
                code, language);
        if (list.isEmpty() && !"de".equals(language)) {
            return find(code, "de");
        }
        return list.stream().findFirst();
    }

    public List<Template> all() {
        return jdbc.query("select code, language, subject, body from email_templates order by code, language",
                (rs, i) -> new Template(rs.getString(1), rs.getString(2), rs.getString(3), rs.getString(4)));
    }

    @Transactional
    public void save(String code, String language, String subject, String body) {
        if (subject == null || subject.isBlank() || body == null || body.isBlank()) {
            throw ApiException.badRequest("INVALID_TEMPLATE", "Betreff und Text sind erforderlich");
        }
        int updated = jdbc.update("update email_templates set subject = ?, body = ?, updated_at = now() where code = ? and language = ?",
                subject, body, code, language);
        if (updated == 0) {
            jdbc.update("insert into email_templates (code, language, subject, body) values (?, ?, ?, ?)",
                    code, language, subject, body);
        }
    }

    public Optional<Rendered> render(String code, String language, Map<String, String> vars) {
        return find(code, language).map(t -> new Rendered(
                apply(t.subject(), vars).replace('\n', ' '), apply(t.body(), vars)));
    }

    /** Ersetzt {{platzhalter}}; unbekannte Platzhalter werden entfernt. */
    static String apply(String text, Map<String, String> vars) {
        Matcher m = PLACEHOLDER.matcher(text);
        StringBuilder sb = new StringBuilder();
        while (m.find()) {
            String v = vars.getOrDefault(m.group(1), "");
            m.appendReplacement(sb, Matcher.quoteReplacement(v));
        }
        m.appendTail(sb);
        return sb.toString();
    }
}
