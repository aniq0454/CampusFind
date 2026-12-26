package my.edu.uitm.campusfind;

import android.Manifest;
import android.annotation.SuppressLint;
import android.app.Activity;
import android.app.AlertDialog;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.location.Location;
import android.location.LocationListener;
import android.location.LocationManager;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.provider.MediaStore;
import android.text.Editable;
import android.text.InputType;
import android.text.TextWatcher;
import android.util.Base64;
import android.util.Patterns;
import android.view.Gravity;
import android.view.View;
import android.view.inputmethod.InputMethodManager;
import android.widget.ArrayAdapter;
import android.widget.EditText;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.Spinner;
import android.widget.TextView;
import android.widget.Toast;
import com.google.zxing.integration.android.IntentIntegrator;
import com.google.zxing.integration.android.IntentResult;
import java.io.ByteArrayOutputStream;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.Executors;
import java.util.concurrent.ExecutorService;
import java.util.function.Consumer;
import static my.edu.uitm.campusfind.Ui.*;

public final class MainActivity extends Activity {
    private static final int PHOTO = 101, CAMERA = 102, LOCATION = 103, NOTIFY = 104;
    private static final int TEXT = InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_CAP_SENTENCES;
    private final Firebase api = new Firebase();
    private final ExecutorService io = Executors.newSingleThreadExecutor();
    private final Handler main = new Handler(Looper.getMainLooper());
    private Ui ui;
    private SessionStore store;
    private Firebase.Session session;
    private LinearLayout shell, body, results;
    private TextView feedback, photoStatus, tagStatus, gpsStatus;
    private ImageView preview;
    private EditText title, description;
    private Spinner kind, category, zone;
    private LocationManager locationManager;
    private LocationListener locationListener;
    private Runnable locationTimeout;
    private Report draft, detail;
    private List<Report> reports = new ArrayList<>();
    private String tab = "Browse", filter = "All", query = "", emailDraft = "", authMode = "login", boardError = "";
    private boolean busy, loaded, quickReminder, wantsPhoto;

    @Override public void onCreate(Bundle state) {
        setTheme(R.style.AppTheme);
        super.onCreate(state);
        if (Build.VERSION.SDK_INT >= 26) getWindow().getDecorView().setSystemUiVisibility(View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR | View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR);
        ui = new Ui(this);
        store = new SessionStore(this);
        session = Firebase.configured() ? store.load() : null;
        if (session != null && state != null && state.getBundle("draft") != null) {
            Bundle saved = state.getBundle("draft");
            draft = new Report();
            draft.id = saved.getString("id", ""); draft.owner = session.uid; draft.state = saved.getString("state", "Open");
            draft.title = saved.getString("title", ""); draft.details = saved.getString("details", ""); draft.kind = saved.getString("kind", "Lost");
            draft.category = saved.getString("category", Report.CATEGORIES[0]); draft.zone = saved.getString("zone", Report.ZONES[0]);
            draft.tag = saved.getString("tag", ""); draft.photo = saved.getString("photo", ""); draft.createdAt = saved.getLong("createdAt");
            if (saved.containsKey("lat")) { draft.latE3 = saved.getInt("lat"); draft.lngE3 = saved.getInt("lng"); }
            tab = "Report";
        }
        render();
        if (session != null && draft == null) refresh();
    }

    @Override protected void onSaveInstanceState(Bundle state) {
        super.onSaveInstanceState(state);
        if (draft == null || !tab.equals("Report")) return;
        readForm();
        Bundle saved = new Bundle();
        saved.putString("id", draft.id); saved.putString("state", draft.state); saved.putString("title", draft.title);
        saved.putString("details", draft.details); saved.putString("kind", draft.kind); saved.putString("category", draft.category);
        saved.putString("zone", draft.zone); saved.putString("tag", draft.tag); saved.putString("photo", draft.photo); saved.putLong("createdAt", draft.createdAt);
        if (draft.latE3 != null) { saved.putInt("lat", draft.latE3); saved.putInt("lng", draft.lngE3); }
        state.putBundle("draft", saved);
    }

    private void render() {
        shell = ui.column(); shell.setBackgroundColor(BG); shell.setFocusableInTouchMode(true);
        setContentView(shell);
        if (session != null) header();
        ScrollView scroll = new ScrollView(this); scroll.setFillViewport(true); scroll.setClipToPadding(false);
        scroll.setVerticalScrollBarEnabled(false);
        shell.addView(scroll, new LinearLayout.LayoutParams(-1, 0, 1f));
        body = ui.column(); ui.pad(body, 18, 16, 18, 25); scroll.addView(body);
        feedback = ui.text("", 13, ERROR, true); feedback.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);
        feedback.setVisibility(View.GONE);
        if (session == null) auth();
        else {
            if (detail != null) showDetail();
            else if (tab.equals("Browse")) browse();
            else if (tab.equals("Report")) form();
            else account();
            navigation();
        }
        shell.requestFocus();
    }

    private void header() {
        LinearLayout bar = ui.row(); ui.pad(bar, 18, 8, 18, 8); bar.setBackgroundColor(BG);
        bar.addView(logo(42), new LinearLayout.LayoutParams(ui.dp(44), ui.dp(44)));
        LinearLayout brand = ui.column(); ui.weight(bar, brand, 9);
        ui.add(brand, ui.text("CampusFind", 21, INK, true), 0);
        ui.add(brand, ui.text("UiTM Shah Alam", 12, MUTED, false), 2);
        if (BuildConfig.DEMO) bar.addView(pill("DEMO", DARK, LIME));
        ui.add(shell, bar, 0);
    }

    private ImageView logo(int size) {
        ImageView image = new ImageView(this); image.setImageResource(R.drawable.brand_foreground);
        image.setBackground(ui.shape(DARK, size / 4, 0)); image.setScaleType(ImageView.ScaleType.FIT_CENTER);
        return image;
    }

    private TextView pill(String label, int fg, int bg) {
        TextView badge = ui.text(label, 11, fg, true); badge.setBackground(ui.shape(bg, 9, 0)); ui.pad(badge, 9, 6, 9, 6); return badge;
    }

    private void navigation() {
        LinearLayout nav = ui.row(); nav.setBackgroundColor(WHITE); ui.pad(nav, 10, 7, 10, 7);
        for (String name : new String[]{"Browse", "Report", "Account"}) {
            boolean selected = tab.equals(name);
            TextView target = ui.button(name, selected ? DARK : MUTED, selected ? LILAC : WHITE, v -> navigate(name));
            target.setSelected(selected);
            ui.weight(nav, target, name.equals("Browse") ? 0 : 5);
        }
        ui.add(shell, nav, 0);
    }

    private void navigate(String name) {
        if (busy || (tab.equals(name) && detail == null)) return;
        if (tab.equals("Report")) readForm();
        hideKeyboard(); stopLocation(); detail = null; tab = name; render();
        if (name.equals("Browse")) refresh();
    }

    private void auth() {
        LinearLayout hero = ui.column(); hero.setBackground(ui.shape(DARK, 26, 0)); ui.pad(hero, 20, 22, 20, 23);
        hero.addView(logo(66), new LinearLayout.LayoutParams(ui.dp(68), ui.dp(68)));
        ui.snug(hero, ui.text("UiTM SHAH ALAM  /  LOST & FOUND", 11, LIME, true), 8);
        ui.add(hero, ui.text("CampusFind", 34, WHITE, true), 7);
        ui.add(hero, ui.text("Lost something on campus? Find it here.", 15, 0xffeee7ff, false), 8);
        ui.add(body, hero, 0);
        if (BuildConfig.DEMO) ui.snug(body, pill("COURSEWORK DEMO · SYNTHETIC ITEMS ONLY", DARK, LIME), 12);
        else if (!Firebase.configured()) ui.add(body, ui.text("Firebase is not configured for this build. See the project README.", 13, ERROR, true), 12);
        boolean signup = authMode.equals("signup"), resetting = authMode.equals("reset");
        LinearLayout card = ui.card();
        ui.add(card, ui.text(resetting ? "Reset password" : signup ? "Create account" : "Sign in", 23, INK, true), 0);
        ui.add(card, ui.text(resetting ? "Enter the email on your account." : "Sign in to view and post campus reports.", 14, MUTED, false), 7);
        EditText email = field(card, "Email", "you@example.com", InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_EMAIL_ADDRESS, 254, false);
        email.setText(emailDraft);
        if (Build.VERSION.SDK_INT >= 26) email.setAutofillHints(View.AUTOFILL_HINT_EMAIL_ADDRESS);
        EditText pass = resetting ? null : field(card, "Password", signup ? "At least 6 characters" : "Your password",
                InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_PASSWORD, 128, false);
        if (pass != null) {
            pass.setTransformationMethod(android.text.method.PasswordTransformationMethod.getInstance());
            if (Build.VERSION.SDK_INT >= 26) pass.setAutofillHints(signup ? "newPassword" : View.AUTOFILL_HINT_PASSWORD);
        }
        ui.add(card, feedback, 10);
        ui.add(card, ui.button(resetting ? "Send reset link" : signup ? "Create account" : "Sign in", WHITE, PURPLE, v -> {
            if (busy) return;
            emailDraft = email.getText().toString().trim();
            String address = emailDraft;
            String password = pass == null ? "" : pass.getText().toString();
            if (!Patterns.EMAIL_ADDRESS.matcher(address).matches()) { error("Enter a valid email address."); return; }
            if (!resetting && password.length() < 6) { error("Enter a password of at least 6 characters."); return; }
            hideKeyboard();
            if (resetting) task("Requesting reset…", () -> { api.reset(address); return null; }, ignored -> {
                authMode = "login"; render(); status(BuildConfig.DEMO ? "If the account exists, check the Auth Emulator for the reset link." : "If the account exists, check your inbox for a reset link.");
            });
            else task(signup ? "Creating account…" : "Signing in…", () -> api.authenticate(signup, address, password), signedIn -> {
                session = signedIn; store.save(signedIn); emailDraft = ""; tab = "Browse"; render(); refresh();
            });
        }), 11);
        LinearLayout links = ui.row();
        ui.weight(links, ui.button((signup || resetting) ? "Back to sign in" : "Create account", PURPLE, WHITE, v -> {
            if (!busy) { emailDraft = email.getText().toString().trim(); authMode = signup || resetting ? "login" : "signup"; hideKeyboard(); render(); }
        }), 0);
        if (!resetting && !signup) ui.weight(links, ui.button("Forgot password?", PURPLE, WHITE, v -> {
            if (!busy) { emailDraft = email.getText().toString().trim(); authMode = "reset"; hideKeyboard(); render(); }
        }), 5);
        ui.add(card, links, 4); ui.add(body, card, 14);
    }

    private EditText field(LinearLayout parent, String label, String hint, int type, int max, boolean multiline) {
        TextView caption = ui.text(label, 13, INK, true); ui.add(parent, caption, 13);
        EditText input = ui.input(hint, type, max, multiline);
        input.setId(View.generateViewId()); caption.setLabelFor(input.getId());
        ui.add(parent, input, 6); return input;
    }

    private void heading(String top, String large, String summary) {
        ui.add(body, ui.text(top, 11, PURPLE, true), 0);
        ui.add(body, ui.text(large, 30, INK, true), 5);
        ui.add(body, ui.text(summary, 14, MUTED, false), 8);
    }

    private void browse() {
        LinearLayout hero = ui.column(); hero.setBackground(ui.shape(DARK, 23, 0)); ui.pad(hero, 17, 16, 17, 17);
        ui.add(hero, ui.text("UiTM SHAH ALAM", 11, LIME, true), 0);
        ui.add(hero, ui.text("Campus board", 28, WHITE, true), 6);
        ui.add(hero, ui.text("Browse lost and found items reported by the campus community.", 13, 0xffece4ff, false), 7);
        ui.add(body, hero, 0);
        EditText search = ui.input("Search items, campus areas or tag codes", InputType.TYPE_CLASS_TEXT, 80, false);
        search.setText(query); ui.add(body, search, 13);
        search.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int start, int count, int after) { }
            @Override public void onTextChanged(CharSequence s, int start, int before, int count) { query = s.toString(); fillResults(); }
            @Override public void afterTextChanged(Editable s) { }
        });
        LinearLayout filters = ui.row();
        for (String name : new String[]{"All", "Lost", "Found", "Mine"}) {
            TextView button = ui.button(name, name.equals(filter) ? DARK : MUTED, name.equals(filter) ? LILAC : WHITE, v -> {
                if (!busy) {
                    filter = name; hideKeyboard();
                    for (int i = 0; i < filters.getChildCount(); i++) {
                        TextView item = (TextView) filters.getChildAt(i);
                        boolean selected = name.contentEquals(item.getText());
                        item.setTextColor(selected ? DARK : MUTED); item.setBackground(ui.ripple(selected ? LILAC : WHITE, 14, 0)); item.setSelected(selected);
                    }
                    fillResults();
                }
            });
            button.setSelected(name.equals(filter)); ui.weight(filters, button, name.equals("All") ? 0 : 5);
        }
        ui.add(body, filters, 8); ui.add(body, feedback, 10);
        LinearLayout bar = ui.row();
        ui.weight(bar, ui.text("Item reports", 18, INK, true), 0);
        bar.addView(ui.button("Refresh", PURPLE, BG, v -> refresh())); ui.add(body, bar, 6);
        results = ui.column(); ui.add(body, results, 0); fillResults();
    }

    private void fillResults() {
        if (results == null || session == null || !tab.equals("Browse") || detail != null) return;
        results.removeAllViews();
        int count = 0;
        for (Report item : reports) {
            if (!(filter.equals("All") || filter.equals(item.kind) || (filter.equals("Mine") && item.ownedBy(session.uid))) || !item.matches(query)) continue;
            count++;
            LinearLayout card = ui.card(); card.setBackground(ui.ripple(WHITE, 19, EDGE));
            card.setOnClickListener(v -> { if (!busy) { hideKeyboard(); detail = item; render(); } });
            card.setFocusable(true);
            LinearLayout badges = ui.row(); badges.addView(kindPill(item));
            if (item.ownedBy(session.uid)) { TextView mine = pill("YOURS", MUTED, BG); LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(-2, -2); p.leftMargin = ui.dp(6); badges.addView(mine, p); }
            ui.add(card, badges, 0);
            ui.add(card, ui.text(item.title, 19, INK, true), 8);
            ui.add(card, ui.text(item.zone + "  ·  " + item.category, 13, MUTED, false), 5);
            ui.add(results, card, 9);
        }
        if (count == 0) {
            LinearLayout card = ui.card();
            ui.add(card, ui.text(!boardError.isEmpty() ? "Board unavailable" : !loaded ? "Loading reports…" : reports.isEmpty() ? "No items reported yet" : "No matching reports", 18, INK, true), 0);
            ui.add(card, ui.text(!boardError.isEmpty() ? boardError : !loaded ? "Connecting to Firebase." : reports.isEmpty() ? "Use Report to post the first lost or found item." : "Try a different search or filter.", 13, MUTED, false), 7);
            ui.add(results, card, 9);
        }
    }

    private TextView kindPill(Report item) {
        if (item.state.equals("Returned")) return pill("RETURNED", 0xff24513d, 0xffdcf4e7);
        return item.kind.equals("Found") ? pill("FOUND", DARK, LIME) : pill("LOST", DARK, LILAC);
    }

    private void refresh() {
        if (busy || session == null) return;
        Firebase.Session active = session;
        boardError = "";
        task("Refreshing board…", () -> api.reports(active), data -> {
            reports = data; loaded = true; fillResults();
        }, err -> { boardError = Firebase.message(err); fillResults(); });
    }

    private void showDetail() {
        Report item = detail;
        ui.snug(body, ui.button("Back to board", PURPLE, LILAC, v -> { if (!busy) { detail = null; tab = "Browse"; render(); } }), 0);
        LinearLayout card = ui.card();
        ui.snug(card, kindPill(item), 0);
        ui.add(card, ui.text(item.title, 28, INK, true), 11);
        ui.add(card, ui.text(item.kind + "  ·  " + item.category, 13, MUTED, false), 6);
        if (!item.photo.isEmpty()) {
            ImageView image = new ImageView(this); image.setAdjustViewBounds(true); image.setMaxHeight(ui.dp(220)); image.setScaleType(ImageView.ScaleType.FIT_CENTER);
            image.setBackground(ui.shape(BG, 13, 0)); image.setContentDescription("Item photo");
            if (image(image, item.photo)) ui.add(card, image, 12);
        }
        ui.add(card, ui.text(item.details, 16, INK, false), 12);
        ui.add(card, ui.text("CAMPUS AREA", 11, PURPLE, true), 17);
        ui.add(card, ui.text(item.zone, 15, INK, true), 5);
        if (item.latE3 != null) ui.add(card, ui.text("Approx. coordinates · " + item.coordinates(), 13, MUTED, false), 6);
        if (!item.tag.isEmpty()) ui.add(card, ui.text("Item tag · " + item.tag, 13, MUTED, false), 9);
        ui.add(body, card, 12); ui.add(body, feedback, 9);
        if (!item.ownedBy(session.uid)) return;
        ui.add(body, ui.button("Edit report", DARK, LILAC, v -> {
            if (busy) return;
            try { draft = Report.from(item.id, item.json(false)); } catch (Exception e) { error("Could not open this report for editing."); return; }
            detail = null; tab = "Report"; render();
        }), 12);
        if (item.state.equals("Open")) ui.add(body, ui.button("Mark returned", WHITE, PURPLE, v -> {
            Firebase.Session active = session;
            task("Updating report…", () -> { api.markReturned(active, item); return null; }, ignored -> {
                item.state = "Returned"; render(); status("Marked as returned."); toast("Marked as returned");
            });
        }), 8);
        ui.add(body, ui.button("Delete report", ERROR, WHITE, v -> {
            if (busy) return;
            new AlertDialog.Builder(this).setTitle("Delete this report?").setMessage("This removes it from the shared campus board.")
                    .setNegativeButton("Cancel", null).setPositiveButton("Delete", (dialog, which) -> {
                        Firebase.Session active = session;
                        task("Deleting report…", () -> { api.delete(active, item); return null; }, ignored -> {
                            reports.remove(item); detail = null; tab = "Browse"; render(); toast("Report deleted"); refresh();
                        });
                    }).show();
        }), 8);
    }

    private void form() {
        if (draft == null) draft = new Report();
        boolean editing = !draft.id.isEmpty();
        heading("ITEM REPORT", editing ? "Edit report" : "Report an item", "Share item details only. Leave out names, addresses and contact information.");
        LinearLayout card = ui.card();
        kind = select(card, "Report type", Report.KINDS, draft.kind);
        title = field(card, "Item name", "e.g. Blue water bottle", TEXT, 70, false); title.setText(draft.title);
        category = select(card, "Category", Report.CATEGORIES, draft.category);
        zone = select(card, "Campus area", Report.ZONES, draft.zone);
        description = field(card, "Description", "Describe the item and a campus landmark", TEXT | InputType.TYPE_TEXT_FLAG_MULTI_LINE, 400, true);
        description.setText(draft.details); ui.add(body, card, 13);
        LinearLayout tools = ui.card();
        ui.add(tools, ui.text("Optional attachments", 18, INK, true), 0);
        ui.add(tools, ui.text("Photograph the item only. Avoid faces, IDs and labels with personal details. GPS is rounded before sharing.", 13, MUTED, false), 7);
        ui.add(tools, ui.button("Take photo", DARK, LILAC, v -> camera(true)), 10);
        photoStatus = ui.text("", 13, MUTED, false); ui.add(tools, photoStatus, 4);
        preview = new ImageView(this); preview.setAdjustViewBounds(true); preview.setMaxHeight(ui.dp(150)); preview.setContentDescription("Photo preview");
        ui.add(tools, preview, 6);
        ui.add(tools, ui.button("Scan QR tag", DARK, LILAC, v -> camera(false)), 10);
        tagStatus = ui.text("", 13, MUTED, false); ui.add(tools, tagStatus, 4);
        ui.add(tools, ui.button("Capture GPS", DARK, LILAC, v -> gps()), 10);
        gpsStatus = ui.text("", 13, MUTED, false); ui.add(tools, gpsStatus, 4);
        ui.add(tools, ui.button("Clear attachments", MUTED, WHITE, v -> {
            if (busy) return;
            stopLocation(); draft.photo = ""; draft.tag = ""; draft.latE3 = draft.lngE3 = null; attachments();
        }), 5);
        ui.add(body, tools, 11); attachments(); ui.add(body, feedback, 8);
        ui.add(body, ui.button(editing ? "Save changes" : "Publish report", WHITE, PURPLE, v -> publish()), 10);
        if (editing) ui.add(body, ui.button("Cancel edit", PURPLE, BG, v -> {
            if (!busy) { stopLocation(); draft = null; hideKeyboard(); tab = "Browse"; render(); refresh(); }
        }), 8);
    }

    private Spinner select(LinearLayout into, String label, String[] entries, String value) {
        TextView name = ui.text(label, 13, INK, true); ui.add(into, name, into.getChildCount() == 0 ? 0 : 13);
        Spinner select = new Spinner(this); select.setId(View.generateViewId()); name.setLabelFor(select.getId());
        ArrayAdapter<String> adapter = new ArrayAdapter<>(this, android.R.layout.simple_spinner_item, entries);
        adapter.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);
        select.setAdapter(adapter); select.setBackground(ui.ripple(WHITE, 13, EDGE)); ui.pad(select, 12, 0, 10, 0); select.setMinimumHeight(ui.dp(48));
        select.setContentDescription(label);
        for (int i = 0; i < entries.length; i++) if (entries[i].equals(value)) select.setSelection(i);
        LinearLayout line = ui.row(); ui.weight(line, select, 0);
        TextView drop = ui.text("⌄", 21, PURPLE, true); ui.pad(drop, 6, 0, 10, 2); drop.setOnClickListener(v -> select.performClick());
        drop.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO); line.addView(drop);
        ui.add(into, line, 6); return select;
    }

    private void readForm() {
        if (draft == null || title == null) return;
        draft.title = title.getText().toString().trim(); draft.details = description.getText().toString().trim();
        draft.kind = kind.getSelectedItem().toString(); draft.category = category.getSelectedItem().toString(); draft.zone = zone.getSelectedItem().toString();
    }

    private void publish() {
        if (busy || draft == null) return;
        readForm();
        if (draft.title.isEmpty()) { title.setError("Enter an item name"); title.requestFocus(); return; }
        if (draft.details.isEmpty()) { description.setError("Enter a description"); description.requestFocus(); return; }
        if (Report.hasContact(draft.title) || Report.hasContact(draft.details)) { error("Remove any email address, phone number or web link before posting."); return; }
        stopLocation(); hideKeyboard();
        Firebase.Session active = session;
        Report item = draft; item.owner = active.uid;
        boolean editing = !item.id.isEmpty();
        task(editing ? "Saving changes…" : "Publishing report…", () -> {
            if (editing) api.update(active, item); else api.create(active, item);
            return null;
        }, ignored -> {
            draft = null; title = null; detail = null; tab = "Browse"; filter = "All"; query = ""; render();
            toast(editing ? "Changes saved" : "Report published"); refresh();
        });
    }

    private void account() {
        heading("PERSONAL SETTINGS", "Your account", "Manage your sign-in and on-device reminders.");
        LinearLayout profile = ui.card();
        ui.add(profile, ui.text("Signed in as", 13, MUTED, true), 0);
        ui.add(profile, ui.text(session.email, 17, INK, true), 7);
        ui.add(body, profile, 13);
        LinearLayout reminders = ui.card();
        ui.add(reminders, ui.text("Report reminders", 19, INK, true), 0);
        ui.add(reminders, ui.text("A local alert reminds you to check the board and update any open reports.", 14, MUTED, false), 7);
        ui.add(reminders, ui.button("Remind me tomorrow", WHITE, PURPLE, v -> reminder(false)), 11);
        ui.add(reminders, ui.button("Test reminder in 5 seconds", DARK, LILAC, v -> reminder(true)), 7);
        ui.add(reminders, ui.button("Cancel reminder", MUTED, WHITE, v -> {
            ReminderReceiver.cancel(this); status("Reminder canceled.");
        }), 6);
        ui.add(body, reminders, 11); ui.add(body, feedback, 9);
        ui.add(body, ui.button("Sign out", ERROR, WHITE, v -> {
            if (!busy) new AlertDialog.Builder(this).setTitle("Sign out?").setMessage("Any unsaved report draft will be cleared.")
                    .setNegativeButton("Cancel", null).setPositiveButton("Sign out", (d, w) -> logout()).show();
        }), 11);
    }

    private void reminder(boolean quick) {
        quickReminder = quick;
        ReminderReceiver.channel(this);
        if (Build.VERSION.SDK_INT >= 33 && checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(new String[]{Manifest.permission.POST_NOTIFICATIONS}, NOTIFY);
        } else scheduleReminder(quick);
    }

    private void scheduleReminder(boolean quick) {
        if (!ReminderReceiver.enabled(this)) { error("Allow notifications for CampusFind in Android settings."); return; }
        ReminderReceiver.schedule(this, quick);
        status(quick ? "Test reminder scheduled for 5 seconds." : "Reminder scheduled for about 24 hours from now.");
    }

    private void camera(boolean photo) {
        if (busy) return;
        hideKeyboard(); wantsPhoto = photo;
        if (checkSelfPermission(Manifest.permission.CAMERA) != PackageManager.PERMISSION_GRANTED) requestPermissions(new String[]{Manifest.permission.CAMERA}, CAMERA);
        else openCamera(photo);
    }

    private void openCamera(boolean photo) {
        try {
            if (photo) startActivityForResult(new Intent(MediaStore.ACTION_IMAGE_CAPTURE), PHOTO);
            else new IntentIntegrator(this).setCaptureActivity(TagCaptureActivity.class).setDesiredBarcodeFormats(IntentIntegrator.QR_CODE)
                    .setPrompt("Scan a CampusFind item tag (CF-…)").setBeepEnabled(false).setBarcodeImageEnabled(false).initiateScan();
        } catch (RuntimeException e) { error("No camera is available on this device."); }
    }

    @Override protected void onActivityResult(int request, int result, Intent data) {
        super.onActivityResult(request, result, data);
        if (draft == null || !tab.equals("Report")) return;
        if (request == PHOTO) {
            if (result != RESULT_OK) return;
            Bundle extras = data == null ? null : data.getExtras();
            Object bitmap = extras == null ? null : extras.get("data");
            if (!(bitmap instanceof Bitmap)) { error("The camera did not return a photo. Try again."); return; }
            Bitmap raw = (Bitmap) bitmap;
            float scale = Math.min(1f, 320f / Math.max(raw.getWidth(), raw.getHeight()));
            Bitmap thumbnail = Bitmap.createScaledBitmap(raw, Math.max(1, Math.round(raw.getWidth() * scale)), Math.max(1, Math.round(raw.getHeight() * scale)), true);
            ByteArrayOutputStream out = new ByteArrayOutputStream(); thumbnail.compress(Bitmap.CompressFormat.JPEG, 75, out);
            String data64 = Base64.encodeToString(out.toByteArray(), Base64.NO_WRAP);
            if (data64.length() > 64000) { error("This photo is too large. Try again."); return; }
            draft.photo = data64; attachments(); toast("Photo attached");
        } else {
            IntentResult scan = IntentIntegrator.parseActivityResult(request, result, data);
            if (scan == null || scan.getContents() == null) return;
            String tag = Report.safeTag(scan.getContents());
            if (tag.isEmpty()) { error("Use a CampusFind item QR tag, for example CF-DEMO-001."); return; }
            draft.tag = tag; attachments(); toast("Item tag attached");
        }
    }

    private boolean image(ImageView view, String photo) {
        try {
            if (photo.length() > 64000) return false;
            byte[] bytes = Base64.decode(photo, Base64.NO_WRAP);
            BitmapFactory.Options options = new BitmapFactory.Options(); options.inJustDecodeBounds = true;
            BitmapFactory.decodeByteArray(bytes, 0, bytes.length, options);
            if (options.outWidth <= 0 || options.outHeight <= 0 || options.outWidth > 320 || options.outHeight > 320) return false;
            Bitmap bitmap = BitmapFactory.decodeByteArray(bytes, 0, bytes.length);
            if (bitmap == null) return false;
            view.setImageBitmap(bitmap); return true;
        } catch (RuntimeException error) { return false; }
    }

    private void attachments() {
        if (draft == null || photoStatus == null) return;
        photoStatus.setText(draft.photo.isEmpty() ? "No photo attached" : "Photo attached");
        preview.setVisibility(!draft.photo.isEmpty() && image(preview, draft.photo) ? View.VISIBLE : View.GONE);
        tagStatus.setText(draft.tag.isEmpty() ? "No item tag attached" : "Tag · " + draft.tag);
        gpsStatus.setText(draft.latE3 == null ? "No location attached" : "Approx. coordinates · " + draft.coordinates());
    }

    private void gps() {
        if (busy || draft == null) return;
        hideKeyboard();
        if (checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION) != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(new String[]{Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION}, LOCATION);
        } else requestGps();
    }

    @SuppressLint("MissingPermission") private void requestGps() {
        if (checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION) != PackageManager.PERMISSION_GRANTED || draft == null) return;
        stopLocation(); locationManager = getSystemService(LocationManager.class);
        try {
            if (!locationManager.isProviderEnabled(LocationManager.GPS_PROVIDER)) { error("Turn on device location and try again."); return; }
            Location last = locationManager.getLastKnownLocation(LocationManager.GPS_PROVIDER);
            if (last != null && SystemClock.elapsedRealtimeNanos() - last.getElapsedRealtimeNanos() < 60_000_000_000L) { acceptLocation(last); return; }
            gpsStatus.setText("Waiting for a GPS fix…"); toast("Waiting for GPS");
            locationListener = new LocationListener() {
                @Override public void onLocationChanged(Location value) { acceptLocation(value); }
                @Override public void onProviderDisabled(String provider) { stopLocation(); attachments(); error("Device location was turned off."); }
                @Override public void onProviderEnabled(String provider) { }
                @Override public void onStatusChanged(String provider, int value, Bundle extras) { }
            };
            locationManager.requestLocationUpdates(LocationManager.GPS_PROVIDER, 0L, 0f, locationListener, Looper.getMainLooper());
            locationTimeout = () -> { stopLocation(); attachments(); error("No GPS fix yet. Move into the open and try again."); };
            main.postDelayed(locationTimeout, 16000L);
        } catch (RuntimeException e) { stopLocation(); attachments(); error("Could not read GPS on this device."); }
    }

    private void acceptLocation(Location value) {
        stopLocation();
        if (draft == null || !tab.equals("Report") || isFinishing()) return;
        draft.latE3 = (int) Math.round(Report.coarse(value.getLatitude()) * 1000);
        draft.lngE3 = (int) Math.round(Report.coarse(value.getLongitude()) * 1000);
        attachments(); toast("Approximate location attached");
    }

    private void stopLocation() {
        if (locationListener != null && locationManager != null) locationManager.removeUpdates(locationListener);
        if (locationTimeout != null) main.removeCallbacks(locationTimeout);
        locationListener = null; locationTimeout = null;
    }

    @Override public void onRequestPermissionsResult(int code, String[] permissions, int[] grants) {
        super.onRequestPermissionsResult(code, permissions, grants);
        boolean granted = grants.length > 0 && grants[0] == PackageManager.PERMISSION_GRANTED;
        if (code == CAMERA) { if (granted) openCamera(wantsPhoto); else error("Camera permission is needed for photos and QR tags."); }
        if (code == LOCATION) { if (granted) requestGps(); else error("Allow precise location to capture GPS. Only rounded coordinates are shared."); }
        if (code == NOTIFY) { if (granted) scheduleReminder(quickReminder); else error("Notifications were not allowed."); }
    }

    private void logout() {
        stopLocation(); ReminderReceiver.cancel(this); store.clear(); session = null; draft = detail = null; title = null;
        reports = new ArrayList<>(); loaded = false; boardError = ""; query = ""; filter = "All"; authMode = "login"; render();
    }

    @Override public void onBackPressed() {
        if (busy) return;
        if (session == null && !authMode.equals("login")) { authMode = "login"; render(); }
        else if (session != null && (detail != null || !tab.equals("Browse"))) navigate("Browse");
        else super.onBackPressed();
    }

    @Override protected void onStop() { super.onStop(); if (locationListener != null) { stopLocation(); attachments(); } }
    @Override protected void onDestroy() { stopLocation(); io.shutdownNow(); super.onDestroy(); }

    private void hideKeyboard() {
        View focus = getCurrentFocus();
        if (focus != null) ((InputMethodManager) getSystemService(Context.INPUT_METHOD_SERVICE)).hideSoftInputFromWindow(focus.getWindowToken(), 0);
    }

    private void toast(String text) { Toast.makeText(this, text, Toast.LENGTH_SHORT).show(); }
    private void status(String text) { feedback.setText(text); feedback.setTextColor(MUTED); feedback.setVisibility(text.isEmpty() ? View.GONE : View.VISIBLE); }
    private void error(String text) { status(text); feedback.setTextColor(ERROR); toast(text); }
    interface Work<T> { T run() throws Exception; }
    private <T> void task(String waiting, Work<T> work, Consumer<T> success) { task(waiting, work, success, ignored -> { }); }
    private <T> void task(String waiting, Work<T> work, Consumer<T> success, Consumer<Exception> failure) {
        if (busy) return;
        Firebase.Session active = session;
        String oldRefresh = active == null ? "" : active.refresh;
        busy = true; status(waiting);
        io.execute(() -> {
            try {
                T output = work.run();
                main.post(() -> {
                    if (isFinishing() || isDestroyed()) return;
                    if (active != null && active == session && !oldRefresh.equals(active.refresh)) store.save(active);
                    busy = false; status(""); success.accept(output);
                });
            } catch (Exception err) {
                main.post(() -> {
                    if (isFinishing() || isDestroyed()) return;
                    if (active != null && active == session && !oldRefresh.equals(active.refresh)) store.save(active);
                    busy = false;
                    if (session != null && err instanceof Firebase.Failure && ((Firebase.Failure) err).sessionEnded()) logout();
                    else failure.accept(err);
                    error(Firebase.message(err));
                });
            }
        });
    }
}
