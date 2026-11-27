package at.findme.admin;

import java.util.ArrayList;
import java.util.List;

/** Einfacher Baukasten für parametrisierte SQL-Bedingungen (verhindert SQL-Injection, SEC05). */
final class AdminQueries {

    private final StringBuilder where = new StringBuilder(" where 1 = 1");
    private final List<Object> args = new ArrayList<>();

    AdminQueries and(String condition, Object... values) {
        where.append(" and (").append(condition).append(')');
        for (Object v : values) {
            args.add(v);
        }
        return this;
    }

    String where() {
        return where.toString();
    }

    Object[] args(Object... extra) {
        List<Object> all = new ArrayList<>(args);
        for (Object e : extra) {
            all.add(e);
        }
        return all.toArray();
    }

    static String like(String q) {
        return "%" + q.toLowerCase().replace("\\", "\\\\").replace("%", "\\%").replace("_", "\\_") + "%";
    }

    static int size(Integer size) {
        return size == null ? 50 : Math.max(1, Math.min(size, 200));
    }

    static int offset(Integer page, int size) {
        return (page == null ? 0 : Math.max(0, page)) * size;
    }
}
