package my.edu.uitm.campusfind;

import org.json.JSONObject;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.Iterator;
import java.util.List;

final class Firebase {
    private static final String KEY = BuildConfig.FIREBASE_KEY;
    private static final String DB = BuildConfig.DATABASE_URL.replaceAll("/+$", "");
    private static final String LOCAL = "http://" + BuildConfig.DEMO_HOST + ":9099/";
    private static final String AUTH = (BuildConfig.DEMO ? LOCAL + "identitytoolkit.googleapis.com" : "https://identitytoolkit.googleapis.com") + "/v1/";
    private static final String SECURE = (BuildConfig.DEMO ? LOCAL + "securetoken.googleapis.com" : "https://securetoken.googleapis.com") + "/v1/";

    static final class Session {
        final String uid, email;
        String refresh, token;
        long expires;
        Session(String uid, String email, String refresh) {
            this.uid = uid;
            this.email = email;
            this.refresh = refresh;
        }
        void update(String token, String refresh, long expiresIn) {
            this.token = token;
            this.refresh = refresh;
            this.expires = android.os.SystemClock.elapsedRealtime() + Math.max(0, expiresIn - 60) * 1000;
        }
    }

    static boolean configured() {
        return BuildConfig.DEMO || (!KEY.isEmpty() && DB.matches("https://[A-Za-z0-9.-]+[.](firebaseio[.]com|firebasedatabase[.]app)"));
    }

    Session authenticate(boolean signup, String email, String password) throws Exception {
        requireConfig();
        JSONObject body = new JSONObject().put("email", email).put("password", password).put("returnSecureToken", true);
        JSONObject result = object(call("POST", AUTH + (signup ? "accounts:signUp" : "accounts:signInWithPassword") + "?key=" + encode(KEY), body.toString(), "application/json"));
        Session session = new Session(result.getString("localId"), result.getString("email"), result.getString("refreshToken"));
        session.update(result.getString("idToken"), session.refresh, result.getLong("expiresIn"));
        return session;
    }

    void reset(String email) throws Exception {
        requireConfig();
        JSONObject body = new JSONObject().put("requestType", "PASSWORD_RESET").put("email", email);
        try { call("POST", AUTH + "accounts:sendOobCode?key=" + encode(KEY), body.toString(), "application/json"); }
        catch (Failure err) { if (!"EMAIL_NOT_FOUND".equals(err.code)) throw err; }
    }

    private void refresh(Session session) throws Exception {
        JSONObject result = object(call("POST", SECURE + "token?key=" + encode(KEY),
                "grant_type=refresh_token&refresh_token=" + encode(session.refresh), "application/x-www-form-urlencoded"));
        if (!session.uid.equals(result.getString("user_id"))) throw new Failure(401, "INVALID_REFRESH_TOKEN");
        session.update(result.getString("id_token"), result.getString("refresh_token"), result.getLong("expires_in"));
    }

    List<Report> reports(Session session) throws Exception {
        String response = db("GET", session, "", null);
        List<Report> all = new ArrayList<>();
        if (response.trim().equals("null")) return all;
        JSONObject root = object(response);
        for (Iterator<String> it = root.keys(); it.hasNext();) {
            String id = it.next();
            JSONObject item = root.optJSONObject(id);
            if (item != null) all.add(Report.from(id, item));
        }
        all.sort(Comparator.comparingLong((Report report) -> report.createdAt).reversed());
        return all;
    }

    void create(Session session, Report report) throws Exception {
        db("POST", session, "", report.json(true).toString());
    }

    void update(Session session, Report report) throws Exception {
        db("PUT", session, "/" + encode(report.id), report.json(false).toString());
    }

    void markReturned(Session session, Report report) throws Exception {
        db("PUT", session, "/" + encode(report.id) + "/state", JSONObject.quote("Returned"));
    }

    void delete(Session session, Report report) throws Exception {
        db("DELETE", session, "/" + encode(report.id), null);
    }

    private String db(String method, Session session, String path, String payload) throws Exception {
        requireConfig();
        if (session.token == null || session.expires <= android.os.SystemClock.elapsedRealtime()) refresh(session);
        return call(method, DB + "/reports" + path + ".json?" + (BuildConfig.DEMO ? "ns=demo-campusfind-default-rtdb&" : "") + "auth=" + encode(session.token), payload, "application/json");
    }

    private static void requireConfig() throws Failure {
        if (!configured()) throw new Failure(0, "NOT_CONFIGURED");
    }

    private static String encode(String value) throws IOException { return URLEncoder.encode(value, "UTF-8"); }
    private static JSONObject object(String value) throws Exception { return new JSONObject(value); }

    private static String call(String method, String address, String payload, String type) throws Exception {
        HttpURLConnection connection = (HttpURLConnection) new URL(address).openConnection();
        try {
            connection.setRequestMethod(method);
            connection.setConnectTimeout(7500);
            connection.setReadTimeout(10000);
            connection.setInstanceFollowRedirects(false);
            connection.setUseCaches(false);
            connection.setRequestProperty("Accept", "application/json");
            if (payload != null) {
                byte[] bytes = payload.getBytes(StandardCharsets.UTF_8);
                connection.setDoOutput(true);
                connection.setRequestProperty("Content-Type", type + "; charset=UTF-8");
                connection.setFixedLengthStreamingMode(bytes.length);
                try (OutputStream stream = connection.getOutputStream()) { stream.write(bytes); }
            }
            int status = connection.getResponseCode();
            boolean success = status >= 200 && status < 300;
            String response = read(success ? connection.getInputStream() : connection.getErrorStream());
            if (success) return response;
            String code = "";
            try {
                JSONObject error = object(response).optJSONObject("error");
                if (error != null) code = error.optString("message").split(" : ", 2)[0];
            } catch (Exception ignored) { }
            throw new Failure(status, code);
        } finally { connection.disconnect(); }
    }

    private static String read(InputStream source) throws IOException {
        if (source == null) return "";
        try (InputStream stream = source; ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            byte[] buffer = new byte[8192];
            int count;
            while ((count = stream.read(buffer)) != -1) {
                if (out.size() + count > 12 * 1024 * 1024) throw new IOException("Large response");
                out.write(buffer, 0, count);
            }
            return new String(out.toByteArray(), StandardCharsets.UTF_8);
        }
    }

    static final class Failure extends Exception {
        final int status;
        final String code;
        Failure(int status, String code) { this.status = status; this.code = code; }
        boolean sessionEnded() { return code.matches("INVALID_REFRESH_TOKEN|TOKEN_EXPIRED|USER_DISABLED|USER_NOT_FOUND"); }
    }

    static String message(Exception error) {
        if (error instanceof Failure) {
            Failure failure = (Failure) error;
            switch (failure.code) {
                case "NOT_CONFIGURED": return "This build needs a Firebase API key and database URL.";
                case "EMAIL_EXISTS": return "An account already uses this email. Try signing in.";
                case "INVALID_LOGIN_CREDENTIALS": case "INVALID_PASSWORD": case "EMAIL_NOT_FOUND": return "Email or password is incorrect.";
                case "WEAK_PASSWORD": return "Use a stronger password of at least 6 characters.";
                case "INVALID_EMAIL": return "Enter a valid email address.";
                case "TOO_MANY_ATTEMPTS_TRY_LATER": return "Too many attempts. Please wait and try again.";
                case "OPERATION_NOT_ALLOWED": return "Email/password sign-in is not enabled on this Firebase project.";
                case "INVALID_REFRESH_TOKEN": case "TOKEN_EXPIRED": case "USER_DISABLED": case "USER_NOT_FOUND": return "Your session ended. Please sign in again.";
                default:
                    if (failure.status == 401 || failure.status == 403) return "The board denied this action. Check your sign-in, ownership and Firebase rules.";
                    return "Firebase could not complete the request. Please try again.";
            }
        }
        return BuildConfig.DEMO ? "Could not reach the demo service. Check the local Firebase emulators and host." : "Could not reach the service. Check your connection and Firebase settings.";
    }
}
