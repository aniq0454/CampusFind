package my.edu.uitm.campusfind;

import org.json.JSONObject;
import java.util.Locale;
import java.util.regex.Pattern;

final class Report {
    static final String[] KINDS = {"Lost", "Found"};
    static final String[] ZONES = {"Library", "Student Centre", "Lecture Blocks", "Sports Centre", "Residential Colleges", "Other campus area"};
    static final String[] CATEGORIES = {"Accessories", "Electronics", "Bags & Cases", "Books & Stationery", "Keys", "Other"};
    private static final Pattern CONTACT = Pattern.compile("[@]|https?:|www\\.|[0-9][0-9 .()+-]{6,}[0-9]", Pattern.CASE_INSENSITIVE);
    String id = "", owner = "", kind = "Lost", state = "Open", title = "", details = "", zone = ZONES[0], category = CATEGORIES[0], tag = "", photo = "";
    Integer latE3, lngE3;
    long createdAt;

    static String safeTag(String input) {
        String value = input == null ? "" : input.trim().toUpperCase(Locale.ROOT);
        return value.matches("CF-[A-Z0-9-]{2,29}") && !value.matches(".*[0-9]{7}.*") ? value : "";
    }

    static double coarse(double coordinate) { return Math.round(coordinate * 1000) / 1000.0; }
    static boolean hasContact(String input) { return CONTACT.matcher(input).find(); }
    boolean ownedBy(String uid) { return owner.equals(uid); }

    boolean matches(String query) {
        return (title + " " + details + " " + zone + " " + category + " " + tag + " " + kind + " " + state)
                .toLowerCase(Locale.ROOT).contains(query.trim().toLowerCase(Locale.ROOT));
    }

    String coordinates() { return String.format(Locale.ROOT, "%.3f, %.3f", latE3 / 1000.0, lngE3 / 1000.0); }

    JSONObject json(boolean creating) throws Exception {
        JSONObject item = new JSONObject().put("ownerUid", owner).put("kind", kind).put("state", state)
                .put("title", title).put("details", details).put("zone", zone).put("category", category)
                .put("createdAt", creating ? new JSONObject().put(".sv", "timestamp") : createdAt);
        if (!tag.isEmpty()) item.put("tag", tag);
        if (!photo.isEmpty()) item.put("photo", photo);
        if (latE3 != null && lngE3 != null) item.put("latE3", latE3).put("lngE3", lngE3);
        return item;
    }

    static Report from(String id, JSONObject item) {
        Report r = new Report();
        r.id = id; r.owner = item.optString("ownerUid"); r.kind = item.optString("kind", "Lost");
        r.state = item.optString("state", "Open"); r.title = item.optString("title"); r.details = item.optString("details");
        r.zone = item.optString("zone", ZONES[0]); r.category = item.optString("category", CATEGORIES[0]);
        r.createdAt = item.optLong("createdAt"); r.tag = item.optString("tag"); r.photo = item.optString("photo");
        if (item.has("latE3") && item.has("lngE3")) { r.latE3 = item.optInt("latE3"); r.lngE3 = item.optInt("lngE3"); }
        return r;
    }
}
