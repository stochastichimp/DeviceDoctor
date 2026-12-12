package app.devicedoctor.local;

import static android.Manifest.permission.*;
import static android.os.BatteryManager.*;
import static app.devicedoctor.local.Catalog.*;

import android.app.*;
import android.bluetooth.*;
import android.bluetooth.le.*;
import android.content.*;
import android.content.pm.*;
import android.database.*;
import android.database.sqlite.*;
import android.graphics.*;
import android.graphics.drawable.*;
import android.hardware.*;
import android.hardware.biometrics.BiometricPrompt;
import android.hardware.usb.*;
import android.location.*;
import android.media.*;
import android.net.*;
import android.nfc.*;
import android.os.*;
import android.provider.DocumentsContract;
import android.view.*;
import android.widget.*;
import java.io.*;
import java.time.Instant;
import java.util.*;
import java.util.concurrent.*;
import java.util.function.Consumer;
import org.json.*;

public class Main extends Activity {
  boolean immersive;
  final Map<String, String> names = new LinkedHashMap<>();
  final Handler handler = new Handler(Looper.getMainLooper());
  final ExecutorService worker = Executors.newSingleThreadExecutor();
  final ArrayList<Runnable> releases = new ArrayList<>();
  SQLiteDatabase db;
  SharedPreferences prefs;
  LinearLayout root, body;
  ScrollView scroll;
  JSONObject metrics;
  JSONObject session;
  String id = "", plan = "", mode = "", started, source;
  int index, tab, group = -1;
  volatile int epoch;
  boolean active, external;
  long begin;
  int pending;
  Runnable permissionAction, back;
  Consumer<Uri> picked;
  static final int ink = 0xff12383e,
      muted = 0xff52696e,
      accent = 0xff006c59,
      mint = 0xffcbf7e8,
      base = 0xfff2f6f6,
      white = Color.WHITE;

  static JSONObject obj(Object... xs) {
    JSONObject o = new JSONObject();
    try {
      for (int i = 0; i < xs.length; i += 2) o.put((String) xs[i], xs[i + 1]);
    } catch (Exception e) {
      throw new IllegalArgumentException(e);
    }
    return o;
  }

  static String now() {
    return Instant.now().toString();
  }

  static String fmt(String s, Object... x) {
    return String.format(Locale.US, s, x);
  }

  String model() {
    return Build.MANUFACTURER + " " + Build.MODEL;
  }

  public void onCreate(Bundle b) {
    super.onCreate(b);
    prefs = getSharedPreferences("options", 0);
    db = openOrCreateDatabase("history.db", 0, null);
    db.execSQL("CREATE TABLE IF NOT EXISTS sessions (id TEXT PRIMARY KEY, data TEXT NOT NULL)");
    db.setVersion(1);
    for (String c : catalog) for (String x : c.split("[|]")) names.put(key(x), name(x));
    worker.execute(
        () -> {
          File[] files = getCacheDir().listFiles();
          if (files != null)
            for (File f : files)
              if (f.getName().startsWith("dd-probe-")
                  || f.getName().startsWith("DeviceDoctor-")
                      && System.currentTimeMillis() - f.lastModified() > 86400000) f.delete();
        });
    root = new LinearLayout(this);
    root.setOrientation(1);
    root.setBackgroundColor(base);
    getWindow().setStatusBarColor(base);
    getWindow().setNavigationBarColor(white);
    getWindow().getDecorView().setSystemUiVisibility(8208);
    if (Build.VERSION.SDK_INT >= 35)
      root.setOnApplyWindowInsetsListener(
          (v, w) -> {
            Insets i =
                w.getInsets(WindowInsets.Type.systemBars() | WindowInsets.Type.displayCutout());
            if (!immersive) v.setPadding(i.left, i.top, i.right, i.bottom);
            return w;
          });
    setContentView(root);
    home();
  }

  int dp(int n) {
    return Math.round(getResources().getDisplayMetrics().density * n);
  }

  GradientDrawable shape(int c, int r) {
    GradientDrawable d = new GradientDrawable();
    d.setCornerRadius(dp(r));
    d.setColor(c);
    return d;
  }

  LinearLayout box(LinearLayout parent, int color, boolean row) {
    LinearLayout l = new LinearLayout(this);
    l.setOrientation(row ? 0 : 1);
    l.setGravity(Gravity.CENTER_VERTICAL);
    if (color != 0) {
      l.setBackground(shape(color, 20));
      l.setPadding(dp(16), dp(12), dp(16), dp(12));
    }
    LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(-1, -2);
    p.bottomMargin = dp(10);
    parent.addView(l, p);
    return l;
  }

  TextView label(LinearLayout l, String text, int size, int color, boolean bold) {
    TextView t = new TextView(this);
    t.setTextSize(size);
    t.setTextColor(color);
    t.setText(text);
    t.setPadding(0, dp(4), 0, dp(5));
    t.setTypeface(Typeface.create(bold ? "sans-serif-medium" : "sans-serif", 0));
    l.addView(t, new LinearLayout.LayoutParams(-1, -2));
    return t;
  }

  void title(String s) {
    label(body, s, 29, ink, true);
  }

  TextView note(String s) {
    return label(body, s, 16, muted, false);
  }

  void section(String s) {
    TextView t = label(body, s, 14, accent, true);
    t.setPadding(0, dp(16), 0, dp(10));
  }

  void click(View v, Runnable r) {
    v.setOnClickListener(
        x -> {
          if (v.isAttachedToWindow()) guard(r);
        });
  }

  void guard(Runnable r) {
    try {
      r.run();
    } catch (Exception e) {
      if (active)
        end(
            "INCONCLUSIVE",
            "API_ERROR",
            "Could not complete this step. Retry after checking access and closing other apps.");
      else toast("Action unavailable. Check device settings.");
    }
  }

  TextView button(LinearLayout parent, String s, int bg, int fg, Runnable run, boolean half) {
    TextView t = label(parent, s, 16, fg, true);
    t.setBackground(shape(bg, 14));
    t.setMinHeight(dp(52));
    t.setGravity(Gravity.CENTER);
    t.setPadding(dp(6), dp(10), dp(6), dp(10));
    t.setFocusable(true);
    LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(half ? 0 : -1, -2, half ? 1 : 0);
    p.setMargins(dp(3), dp(4), dp(3), dp(4));
    t.setLayoutParams(p);
    click(t, run);
    return t;
  }

  void action(String text, Runnable run) {
    button(body, text, accent, white, run, false);
  }

  void alt(String text, Runnable run) {
    button(body, text, white, accent, run, false);
  }

  void item(String a, String b, Runnable r) {
    LinearLayout l = box(body, white, false);
    label(l, a, 18, ink, true);
    if (!b.isEmpty()) label(l, b, 14, muted, false);
    if (r != null) {
      click(l, r);
      l.setFocusable(true);
    }
  }

  void page(String heading, Runnable onBack, boolean nav) {
    back = onBack;
    root.removeAllViews();
    scroll = new ScrollView(this);
    root.addView(scroll, new LinearLayout.LayoutParams(-1, 0, 1));
    body = new LinearLayout(this);
    body.setOrientation(1);
    scroll.addView(body);
    int pad = Math.max(dp(18), (getResources().getDisplayMetrics().widthPixels - dp(680)) / 2);
    body.setPadding(pad, dp(14), pad, dp(20));
    if (onBack != null && !active) button(body, "‹   Back", base, accent, onBack, false);
    if (!heading.isEmpty()) title(heading);
    if (nav) {
      LinearLayout bar = box(root, 0, true);
      bar.setBackgroundColor(white);
      String[] tabs = {"Home", "Tests", "History", "Settings"};
      for (int j = 0; j < 4; j++) {
        int i = j;
        button(
                bar,
                tabs[j],
                tab == j ? mint : white,
                tab == j ? accent : muted,
                () -> navigate(i),
                true)
            .setTextSize(14);
      }
    }
  }

  void navigate(int n) {
    if (n == 0) home();
    if (n == 1) tests(-1);
    if (n == 2) history(null);
    if (n == 3) settings();
  }

  void toast(String x) {
    Toast.makeText(this, x, Toast.LENGTH_SHORT).show();
  }

  List<JSONObject> records() {
    List<JSONObject> data = new ArrayList<>();
    try (Cursor c = db.rawQuery("SELECT data FROM sessions ORDER BY rowid DESC", null)) {
      while (c.moveToNext())
        try {
          data.add(new JSONObject(c.getString(0)));
        } catch (Exception ignored) {
        }
    }
    return data;
  }

  void save() {
    ContentValues cv = new ContentValues();
    cv.put("id", session.optString("sessionId"));
    cv.put("data", session.toString());
    db.insertWithOnConflict("sessions", null, cv, SQLiteDatabase.CONFLICT_REPLACE);
  }

  JSONArray results() {
    return session.optJSONArray("results");
  }

  void home() {
    tab = 0;
    page("", null, true);
    LinearLayout brand = box(body, 0, true);
    ImageView logo = new ImageView(this);
    logo.setImageResource(getApplicationInfo().icon);
    brand.addView(logo, new LinearLayout.LayoutParams(dp(36), dp(36)));
    label(brand, "  DeviceDoctor", 21, ink, true);
    LinearLayout hero = box(body, ink, false);
    label(hero, "THIS DEVICE    /    ANDROID " + Build.VERSION.RELEASE, 12, mint, true);
    label(hero, model(), 25, white, true);
    Intent b = battery();
    int soc = level(b);
    label(
        hero,
        (soc < 0 ? "Battery unavailable" : soc + "% battery")
            + "    •    "
            + fmt("%.1f GB free", getFilesDir().getUsableSpace() / 1e9),
        15,
        white,
        false);
    button(hero, "Run quick check    →", mint, ink, () -> intro("Quick check", quick), false);
    button(hero, "Run full check", 0xff255259, white, () -> intro("Full check", full), false);
    List<JSONObject> all = records();
    section("Latest inspection");
    if (all.isEmpty())
      item("No inspections yet", "Start a quick check. Your results stay on this device.", null);
    else summaryItem(all.get(0), null);
    section("Troubleshoot");
    int[] ids = {1, 3, 4, 6, 5, -1};
    for (int i = 0; i < 6; i += 2) {
      LinearLayout row = box(body, 0, true);
      for (int k = i; k < i + 2; k++) {
        int g = ids[k];
        button(row, g < 0 ? "All tests  →" : groups[g], white, ink, () -> tests(g), true);
      }
    }
  }

  void tests(int g) {
    tab = 1;
    group = g;
    page(g < 0 ? "Tests" : groups[g], g < 0 ? this::home : () -> tests(-1), true);
    if (g < 0) {
      for (int i = 0; i < groups.length; i++) {
        int n = i;
        item(
            groups[i],
            catalog[i].split("[|]").length
                + " checks"
                + (i == 1 || i == 2 ? "  •  Accessories required" : ""),
            () -> tests(n));
      }
      return;
    }
    List<JSONObject> all = records();
    for (String x : catalog[g].split("[|]")) {
      String key = key(x), last = "";
      search:
      for (JSONObject rec : all) {
        JSONObject t = lookup(rec, key);
        if (t != null) {
          last = "   •   Last " + t.optString("status");
          break search;
        }
      }
      item(
          names.get(key),
          key + "   •   " + requirement(key) + last,
          () -> intro(names.get(key), key));
    }
  }

  String requirement(String k) {
    if (k.matches("NET-0[345]")) return "Disabled • no endpoint";
    if (k.startsWith("SEN")
        && getSystemService(SensorManager.class).getDefaultSensor(sensorType(k)) == null)
      return "Sensor absent";
    if (k.equals("BIO-01") && Build.VERSION.SDK_INT < 28) return "Requires Android 9";
    if (k.matches("(CAB|USB|CHG|NFC).*|BT-0[23]|AUD-06")) return "Accessory";
    if (k.matches("CAM.*|LOC.*|BT.*|AUD-0[45]")) return "Permission";
    return k.matches("DSP.*|CTL.*|AUD.*|BIO.*") ? "Guided" : "Device reading";
  }

  void settings() {
    tab = 3;
    page("Settings", this::home, true);
    item(
        "Private by default",
        "No account, tracking or internet permission. Results stay in app storage. Only share"
            + " reports with people you trust. Shared copies persist outside the app.",
        null);
    item(
        "Temporary data",
        "Voice and camera checks use memory. Storage tests create disposable files. Export cache is"
            + " cleared on deletion or next launch after 24 hours.",
        null);
    item(
        "Accessibility",
        "Uses Android text size and labeled outcomes. Tap individual touch cells if tracing is"
            + " difficult. Skip any uncomfortable test.",
        null);
    alt(
        "Storage limit  ·  " + prefs.getInt("size", 32) + " MiB",
        () -> {
          prefs.edit().putInt("size", prefs.getInt("size", 32) == 32 ? 8 : 32).apply();
          settings();
        });
    alt(
        "Temperature  ·  " + (prefs.getBoolean("f", false) ? "°F" : "°C"),
        () -> {
          prefs.edit().putBoolean("f", !prefs.getBoolean("f", false)).apply();
          settings();
        });
    alt(
        "Report model  ·  " + (prefs.getBoolean("hide", false) ? "Hidden" : "Included"),
        () -> {
          prefs.edit().putBoolean("hide", !prefs.getBoolean("hide", false)).apply();
          settings();
        });
    note("DeviceDoctor 0.1.2  /  Android test build\n" + footer);
  }

  JSONObject lookup(JSONObject rec, String key) {
    JSONArray list = rec.optJSONArray("results");
    for (int i = 0; i < list.length(); i++)
      if (list.optJSONObject(i).optString("testId").equals(key)) return list.optJSONObject(i);
    return null;
  }

  String summary(JSONObject rec) {
    return Summary.describe(rec);
  }

  void summaryItem(JSONObject rec, JSONObject other) {
    item(
        (rec.has("endedAt") ? "" : "Unfinished  ·  ") + rec.optString("mode"),
        rec.optString("startedAt").substring(0, 16).replace("T", " ") + " UTC\n" + summary(rec),
        () -> {
          if (other == null) report(rec);
          else compare(other, rec);
        });
  }

  void history(JSONObject other) {
    tab = 2;
    page(
        other == null ? "History" : "Compare with",
        other == null ? this::home : () -> report(other),
        true);
    List<JSONObject> all = records();
    if (all.isEmpty()) note("Your saved inspections will appear here.");
    for (JSONObject rec : all)
      if (other == null || !other.optString("sessionId").equals(rec.optString("sessionId")))
        summaryItem(rec, other);
  }

  void compare(JSONObject a, JSONObject b) {
    page("Compare", () -> report(a), true);
    note(
        "A   "
            + a.optString("startedAt")
            + "\nB   "
            + b.optString("startedAt")
            + "\nConditions may differ. Only shared checks appear below.");
    int n = 0;
    for (String key : names.keySet()) {
      JSONObject x = lookup(a, key), y = lookup(b, key);
      if (x != null && y != null) {
        n++;
        item(names.get(key), "A   " + detail(x) + "\nB   " + detail(y), null);
      }
    }
    if (n == 0) note("No shared checks.");
  }

  String detail(JSONObject r) {
    return r.optString("status")
        + "  ·  "
        + r.optString("method")
        + "\n"
        + r.optString("evidence")
        + "\n"
        + r.optString("reasonCode");
  }

  void report(JSONObject rec) {
    tab = 2;
    page(rec.optString("mode"), () -> history(null), true);
    note(
        rec.optString("startedAt")
            + "\n"
            + rec.optString("model")
            + "  •  Android "
            + rec.optString("android"));
    LinearLayout stats = box(body, ink, false);
    label(stats, "INSPECTION COVERAGE", 13, mint, true);
    label(stats, summary(rec), 16, white, true);
    int concerns = 0;
    for (String key : rec.optString("plan").split(" ")) {
      JSONObject r = lookup(rec, key);
      if (r != null
          && ("REVIEW".equals(r.optString("status")) || "FAIL".equals(r.optString("status")))) {
        if (concerns++ == 0) section("Needs attention");
        item(names.get(key), r.optString("evidence"), () -> intro(names.get(key), key));
      }
    }

    if (rec.has("inProgress"))
      note("Interrupted • " + names.get(rec.optString("inProgress")) + " has no completed result.");
    if (!rec.has("endedAt"))
      action(
          "Resume inspection",
          () ->
              new AlertDialog.Builder(this)
                  .setMessage(
                      "Stop if the phone is hot, swollen or damaged. Resume from the first"
                          + " unfinished step?")
                  .setNegativeButton("Cancel", null)
                  .setPositiveButton(
                      "Safe to resume",
                      (d, w) -> {
                        session = rec;
                        resumeSession();
                      })
                  .show());
    if (!rec.has("endedAt"))
      alt(
          "End inspection early",
          () -> {
            rec.remove("inProgress");
            try {
              rec.put("endedAt", now()).put("cancelled", true);
            } catch (Exception ignored) {
            }
            session = rec;
            save();
            report(rec);
          });
    LinearLayout row = box(body, 0, true);
    for (String format : new String[] {"HTML", "JSON"})
      button(row, "Share " + format, mint, accent, () -> share(rec, format), true);
    if (records().size() > 1) alt("Compare sessions", () -> history(rec));
    section("Evidence   /   Tap a result to retest");
    for (String key : rec.optString("plan").split(" ")) {
      JSONObject r = lookup(rec, key);
      item(
          names.get(key),
          r == null
              ? (key.equals(rec.optString("inProgress"))
                  ? "Interrupted • restart required"
                  : rec.optBoolean("cancelled") ? "Not run" : "Pending")
              : detail(r),
          () -> intro(names.get(key), key));
    }
    note(footer);
    alt(
        "Delete inspection",
        () ->
            new AlertDialog.Builder(this)
                .setMessage("Delete this inspection and its cached reports?")
                .setNegativeButton("Keep", null)
                .setPositiveButton(
                    "Delete",
                    (d, w) -> {
                      String uuid = rec.optString("sessionId");
                      db.delete("sessions", "id=?", new String[] {uuid});
                      for (File f : getCacheDir().listFiles())
                        if (f.getName().startsWith("DeviceDoctor-" + uuid)) f.delete();
                      history(null);
                    })
                .show());
  }

  void share(JSONObject rec, String format) {
    try {
      JSONObject copy = new JSONObject(rec.toString());
      if (prefs.getBoolean("hide", false)) {
        copy.remove("model");
        JSONObject sys = lookup(copy, "SYS-01");
        if (sys != null)
          sys.put("evidence", sys.optString("evidence").replace(model(), "[hidden]"));
      }
      copy.put("coverage", summary(rec));
      copy.put("exportedAt", now());
      boolean json = format.equals("JSON");
      String file =
          "DeviceDoctor-"
              + rec.optString("sessionId")
              + "-"
              + UUID.randomUUID()
              + (json ? ".json" : ".html");
      String html =
          "<!doctype html><meta charset=utf-8><meta name=viewport"
              + " content='width=device-width,initial-scale=1'><title>DeviceDoctor</title><style>body{font:16px/1.5"
              + " sans-serif;color:#12383e;margin:5%}section{break-inside:avoid;border-top:1px"
              + " solid"
              + " #ccc}pre{white-space:pre-wrap;overflow-wrap:anywhere}</style><h1>DeviceDoctor</h1><h2>"
              + TextUtilsEncode(rec.optString("mode"))
              + "</h2><pre>"
              + TextUtilsEncode(
                  copy.optString("model")
                      + " Android "
                      + copy.optString("android")
                      + " • v"
                      + TextUtilsEncode(copy.optString("appVersion"))
                      + "\n"
                      + copy.optString("startedAt")
                      + " • Export "
                      + copy.optString("exportedAt")
                      + "\n"
                      + summary(rec))
              + "</pre>";
      for (String k : copy.optString("plan").split(" ")) {
        JSONObject r = lookup(copy, k);
        html +=
            "<section><h3>"
                + k
                + " "
                + TextUtilsEncode(names.get(k))
                + "</h3><pre>"
                + (r == null
                    ? (copy.optBoolean("cancelled")
                        ? "Not run"
                        : k.equals(copy.optString("inProgress")) ? "Interrupted" : "Pending")
                    : TextUtilsEncode(
                        detail(r)
                            + "\n"
                            + r.optString("source")
                            + " v"
                            + r.optString("algorithmVersion")
                            + " • "
                            + r.optLong("durationMs")
                            + " ms"))
                + "</pre></section>";
      }
      try (FileOutputStream os = new FileOutputStream(new File(getCacheDir(), file))) {
        os.write((json ? copy.toString(2) : html + "<p>" + footer + "</p>").getBytes("UTF-8"));
      }
      Uri uri = Uri.parse("content://app.devicedoctor.local.reports/" + file);
      Intent send =
          new Intent(Intent.ACTION_SEND)
              .setType(json ? "application/json" : "text/html")
              .putExtra(Intent.EXTRA_STREAM, uri)
              .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
      send.setClipData(ClipData.newRawUri("Report", uri));
      startActivity(Intent.createChooser(send, "Share report"));
    } catch (Exception e) {
      toast("Could not share report");
    }
  }

  String TextUtilsEncode(String s) {
    return android.text.TextUtils.htmlEncode(s);
  }

  void intro(String m, String p) {
    page(m, this::home, false);
    note(
        p.equals(full)
            ? "Allow about 5–8 minutes plus optional accessories."
            : p.equals(quick) ? "Allow about 1–2 minutes." : "Targeted inspection");
    note(
        "Offline • Local history only. Permissions are requested at each relevant step. Skip any"
            + " check. Pause before leaving the app.");
    section("Safety");
    note(
        "If the battery is swollen, damaged, unusually hot, smells or sparks, stop using the"
            + " device. Disconnect power only if safe. Seek professional service.");
    action(
        "Device appears safe  ·  Start",
        () -> {
          session =
              obj(
                  "sessionId",
                  UUID.randomUUID().toString(),
                  "startedAt",
                  now(),
                  "model",
                  model(),
                  "android",
                  Build.VERSION.RELEASE,
                  "schemaVersion",
                  1,
                  "appVersion",
                  "0.1.2",
                  "mode",
                  m,
                  "plan",
                  p,
                  "results",
                  new JSONArray(),
                  "notice",
                  footer);
          save();
          resumeSession();
        });
    alt("Cancel", this::home);
    section("Included checks");
    for (String key : p.split(" ")) note(names.get(key) + "   ·   " + requirement(key));
  }

  void resumeSession() {
    plan = session.optString("plan");
    mode = session.optString("mode");
    index = results().length();
    if (session.has("inProgress")) {
      session.remove("inProgress");
      toast("Previous attempt interrupted. Restart this check.");
    }
    next();
  }

  void clean() {
    epoch++;
    active = false;
    external = false;
    permissionAction = null;
    picked = null;
    handler.removeCallbacksAndMessages(null);
    Collections.reverse(releases);
    for (Runnable r : releases)
      try {
        r.run();
      } catch (Exception ignored) {
      }
    releases.clear();
    getWindow().clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
  }

  void pause() {
    if (active) {
      clean();
      try {
        session.put("interrupted", id);
      } catch (Exception ignored) {
      }
      save();
    }
    report(session);
  }

  void next() {
    clean();
    String[] keys = plan.split(" ");
    if (index >= keys.length) {
      try {
        session.put("endedAt", now());
      } catch (Exception ignored) {
      }
      save();
      report(session);
      return;
    }
    id = keys[index];
    started = now();
    begin = SystemClock.elapsedRealtime();
    active = true;
    source = "Android public API";
    metrics = new JSONObject();
    try {
      session.put("inProgress", id);
    } catch (Exception ignored) {
    }
    save();
    page("", this::pause, false);
    section(mode + "   /   " + (index + 1) + " of " + keys.length);
    title(names.get(id));
    LinearLayout controls = box(root, white, true);
    button(controls, "Pause", base, ink, this::pause, true);
    button(controls, "Retry", base, accent, this::next, true);
    button(
        controls, "Skip", base, ink, () -> end("SKIPPED", "USER_SKIP", "Skipped by user."), true);
    getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
    int e = epoch;
    later(180000, () -> end("INCONCLUSIVE", "TIMEOUT", "Time limit reached. Retry when ready."));
    later(100, () -> runCheck(e));
  }

  void later(long ms, Runnable run) {
    int e = epoch;
    handler.postDelayed(
        () -> {
          if (e == epoch && active) guard(run);
        },
        ms);
  }

  void deliver(int e, Runnable r) {
    handler.post(
        () -> {
          if (active && e == epoch) guard(r);
        });
  }

  void end(String status, String reason, String evidence) {
    if (!active) return;
    String method =
        reason.startsWith("USER_")
            ? "user_reported"
            : reason.equals("OBSERVED") ? "guided" : "measured";
    JSONObject result =
        obj(
            "testId",
            id,
            "name",
            names.get(id),
            "algorithmVersion",
            "0.1.2",
            "startedAt",
            started,
            "endedAt",
            now(),
            "durationMs",
            SystemClock.elapsedRealtime() - begin,
            "source",
            source,
            "method",
            method,
            "metrics",
            metrics,
            "status",
            status,
            "reasonCode",
            reason,
            "evidence",
            evidence);
    clean();
    session.remove("inProgress");
    results().put(result);
    index++;
    save();
    if (index == plan.split(" ").length) {
      next();
      return;
    }
    if (status.equals("INFO") || status.equals("SKIPPED") || status.equals("PASS")) {
      next();
      return;
    }
    page(names.get(id), () -> report(session), false);
    item(status, evidence, null);
    action("Continue", this::next);
    alt(
        "Retry",
        () -> {
          results().remove(--index);
          next();
        });
    alt("Save & exit", () -> report(session));
  }

  void info(String s) {
    end("INFO", "READING", s);
  }

  void absent() {
    end("UNSUPPORTED", "HARDWARE_ABSENT", "Required hardware was not exposed on this device.");
  }

  void blocked(String s) {
    end("BLOCKED", "PREREQUISITE", s);
  }

  void guided(String s) {
    note(s);
    action("Yes, as expected", () -> end("PASS", "OBSERVED", s + " • Confirmed by user."));
    alt(
        "No, needs review",
        () ->
            end(
                "REVIEW",
                "USER_CONCERN",
                s + " • User reported a problem. Check settings and obstructions, then retest."));
    alt(
        "Unsure",
        () -> end("INCONCLUSIVE", "USER_UNSURE", "User could not confirm the observation."));
  }

  void permit(Runnable r, String... p) {
    for (String k : p)
      if (checkSelfPermission(k) != 0) {
        permissionAction = r;
        pending = (epoch % 60000) + 1;
        requestPermissions(p, pending);
        return;
      }
    guard(r);
  }

  public void onRequestPermissionsResult(int request, String[] p, int[] grants) {
    if (!active || request != pending || permissionAction == null) return;
    Runnable r = permissionAction;
    permissionAction = null;
    for (int g : grants)
      if (g != 0) {
        end(
            "BLOCKED",
            "PERMISSION_DENIED",
            "Permission denied. You can enable access in Android app settings and retry.");
        return;
      }
    if (grants.length == 0) blocked("Permission prompt closed.");
    else guard(r);
  }

  public void onBackPressed() {
    if (back != null) guard(back);
    else super.onBackPressed();
  }

  protected void onPause() {
    super.onPause();
    if (active && !external && permissionAction == null && !id.equals("BIO-01")) pause();
  }

  protected void onStop() {
    super.onStop();
    if (active && !external && permissionAction == null) pause();
  }

  public void onConfigurationChanged(android.content.res.Configuration c) {
    super.onConfigurationChanged(c);
    if (active && (id.startsWith("CAM") || id.startsWith("DSP"))) pause();
  }

  protected void onDestroy() {
    clean();
    worker.shutdownNow();
    db.close();
    super.onDestroy();
  }

  Intent battery() {
    Intent b = registerReceiver(null, new IntentFilter(Intent.ACTION_BATTERY_CHANGED));
    return b == null ? new Intent() : b;
  }

  int level(Intent b) {
    int n = b.getIntExtra(EXTRA_LEVEL, -1), scale = b.getIntExtra(EXTRA_SCALE, 0);
    return n < 0 || n > scale || scale <= 0 ? -1 : Math.round(100f * n / scale);
  }

  int current() {
    return getSystemService(BatteryManager.class).getIntProperty(BATTERY_PROPERTY_CURRENT_NOW);
  }

  int route(Intent b) {
    return b.getIntExtra(EXTRA_PLUGGED, -1);
  }

  int state(Intent b) {
    return b.getIntExtra(EXTRA_STATUS, -1);
  }

  Double temp(Intent b) {
    int t = b.getIntExtra(EXTRA_TEMPERATURE, -999);
    return t < -400 || t > 1200 ? null : t / 10.;
  }

  String thermal() {
    return Build.VERSION.SDK_INT < 29
        ? "Unavailable"
        : "" + getSystemService(PowerManager.class).getCurrentThermalStatus();
  }

  boolean hot() {
    Intent b = battery();
    Double t = temp(b);
    return b.getIntExtra(EXTRA_HEALTH, 0) == 3
        || t != null && t >= 45
        || Build.VERSION.SDK_INT >= 29
            && getSystemService(PowerManager.class).getCurrentThermalStatus() >= 3;
  }

  boolean safety() {
    if (hot()) {
      end(
          "BLOCKED",
          "THERMAL_ABORT",
          "Stop testing. Let the device cool away from power. Seek service if overheating"
              + " persists.");
      return false;
    }
    return true;
  }

  void runCheck(int e) {
    Intent b = battery();
    int n = level(b), mv = b.getIntExtra(EXTRA_VOLTAGE, -1);
    Double t = temp(b);
    if (id.startsWith("BAT")) source = "BatteryManager / PowerManager";
    switch (id) {
      case "SYS-01":
        android.util.DisplayMetrics d = getResources().getDisplayMetrics();
        info(
            model()
                + " • Android "
                + Build.VERSION.RELEASE
                + " (API "
                + Build.VERSION.SDK_INT
                + ") • "
                + d.widthPixels
                + " × "
                + d.heightPixels
                + " px app display • "
                + Runtime.getRuntime().availableProcessors()
                + " logical cores • "
                + SystemClock.elapsedRealtime() / 60000
                + " min uptime");
        break;
      case "BAT-01":
        if (n >= 0) metrics = obj("chargePercent", n);
        if (n < 0) blocked("Battery level unavailable.");
        else
          info(
              n
                  + "% • "
                  + (state(b) == 2
                      ? "Charging"
                      : state(b) == 5
                          ? "Full"
                          : state(b) == 3
                              ? "Discharging"
                              : state(b) == 4 ? "Not charging" : "State unknown")
                  + " • "
                  + (route(b) < 0
                      ? "Unknown connection"
                      : route(b) > 0 ? "Attached" : "Unplugged"));
        break;
      case "BAT-02":
        int flag = b.getIntExtra(EXTRA_HEALTH, 1);
        boolean f = prefs.getBoolean("f", false);
        String reading =
            (mv > 0 && mv < 20000 ? mv + " mV" : "Voltage unavailable")
                + " • "
                + (t == null
                    ? "Temperature unavailable"
                    : fmt("%.1f", f ? t * 1.8 + 32 : t) + (f ? " °F" : " °C"))
                + " • OS health flag "
                + (flag <= 1 ? "unknown" : flag + "")
                + " (not capacity)";
        if (flag >= 3) end("REVIEW", "OS_WARNING", reading + ". Check system battery warnings.");
        else if (t == null && mv <= 0 && flag <= 1) blocked(reading);
        else info(reading);
        break;
      case "BAT-03":
        int ua = current(),
            counter =
                getSystemService(BatteryManager.class)
                    .getIntProperty(BATTERY_PROPERTY_CHARGE_COUNTER);
        String data =
            (Rules.watts(4000, ua) == null ? "Current unavailable" : ua + " µA")
                + " • "
                + (counter <= 0 || counter == Integer.MAX_VALUE
                    ? "Charge unavailable"
                    : counter + " µAh stored, not rated capacity");
        if (data.equals("Current unavailable • Charge unavailable")) blocked(data);
        else info(data);
        break;
      case "BAT-04":
        String power =
            "Power saver "
                + (getSystemService(PowerManager.class).isPowerSaveMode() ? "on" : "off")
                + " • OS thermal status "
                + thermal();
        if (hot()) end("REVIEW", "THERMAL_WARNING", power + ". Let device cool.");
        else info(power);
        break;
      case "STO-01":
        metrics =
            obj(
                "availableBytes",
                getFilesDir().getUsableSpace(),
                "capacityBytes",
                getFilesDir().getTotalSpace());
        info(
            fmt(
                "%.2f GB free of %.2f GB app-visible",
                getFilesDir().getUsableSpace() / 1e9, getFilesDir().getTotalSpace() / 1e9));
        break;
      case "PER-02":
        ActivityManager.MemoryInfo m = new ActivityManager.MemoryInfo();
        getSystemService(ActivityManager.class).getMemoryInfo(m);
        info(fmt("%.2f GB available of %.2f GB RAM", m.availMem / 1e9, m.totalMem / 1e9));
        break;
      case "USB-01":
        if (!getPackageManager().hasSystemFeature("android.hardware.usb.host")) {
          absent();
          break;
        }
        note("Attach a known working USB device. Enable OTG if required.");
        action(
            "Check connected devices",
            () -> {
              int count = getSystemService(UsbManager.class).getDeviceList().size();
              end(
                  count > 0 ? "PASS" : "REVIEW",
                  "USB_ENUMERATION",
                  count + " USB devices discovered. Check adapter and OTG settings if missing.");
            });
        break;
      case "USB-02":
        note(
            "Choose a trusted external folder. A unique 8 KiB file will be written, verified and"
                + " removed. Some providers may sync files remotely.");
        action(
            "Choose folder",
            () -> {
              external = true;
              pending = e % 60000 + 1;
              picked = u -> externalFile(u, e);
              startActivityForResult(new Intent(Intent.ACTION_OPEN_DOCUMENT_TREE), pending);
            });
        break;
      case "USB-03":
        guided(
            "Did your computer detect the phone and transfer a harmless file? Check USB file"
                + " transfer mode, trust prompts and cable support.");
        break;
      case "CTL-01":
        note(
            "Try both volume keys. Confirm mute and lock behavior from recent use. Locking pauses"
                + " this step.");
        volumeLabel = note("Volume keys not yet observed");
        up = down = false;
        guided("Did the buttons respond as expected?");
        break;
      case "CTL-02":
        Vibrator v = getSystemService(Vibrator.class);
        if (v == null || !v.hasVibrator()) {
          absent();
          break;
        }
        releases.add(v::cancel);
        action(
            "Play vibration",
            () -> {
              v.vibrate(VibrationEffect.createOneShot(320, -1));
              guided("Did you feel the vibration?");
            });
        break;
      case "LOC-01":
        note("Android will request a foreground location fix. Only age and accuracy are saved.");
        action(
            "Request fix",
            () -> permit(() -> location(e), ACCESS_COARSE_LOCATION, ACCESS_FINE_LOCATION));
        break;
      case "BIO-01":
        if (Build.VERSION.SDK_INT < 28)
          end("UNSUPPORTED", "OS_RESTRICTED", "Requires Android 9 or later.");
        else action("Authenticate with Android", () -> bio(e));
        break;
      case "NFC-01":
        nfc(e);
        break;
      default:
        switch (id.substring(0, 2)) {
          case "CH":
          case "CA":
            if (id.startsWith("CAM")) {
              note("Camera access is limited to this check. No photos are saved.");
              action("Enable camera", () -> permit(() -> camera(e), CAMERA));
            } else charging(e);
            break;
          case "DS":
            display(e);
            break;
          case "AU":
            audio(e);
            break;
          case "ST":
          case "PE":
            load(e);
            break;
          case "NE":
            network(e);
            break;
          case "BT":
            bluetooth(e);
            break;
          case "SE":
            sensor(e);
            break;
          default:
            blocked("Unavailable in this build.");
        }
    }
  }

  TextView volumeLabel;
  boolean up, down;

  public boolean onKeyDown(int k, KeyEvent event) {
    if (active && id.equals("CTL-01") && volumeLabel != null) {
      up |= k == 24;
      down |= k == 25;
      volumeLabel.setText("Observed: " + (up ? "volume up " : "") + (down ? "volume down" : ""));
    }
    return super.onKeyDown(k, event);
  }

  void charging(int e) {
    source = "BatteryManager";
    if (!safety()) return;
    note(
        "Stop immediately for heat, swelling, odor, sparks or damage. Never stress the connector."
            + " Use Pause to stop.");
    if (id.startsWith("CAB")) {
      note(
          "Use 20–70% charge. Keep outlet, brightness, workload and room conditions constant."
              + " Change only the "
              + (id.endsWith("1") ? "cable" : "charger")
              + ". Each run settles for 15 s and samples for 60 s.");
      comparison(e, new ArrayList<>());
      return;
    }
    boolean first = id.endsWith("1");
    note(
        first
            ? "Unplug first. After starting, attach a known good charger within 15 seconds."
            : "Connect power, then leave it attached for 60 seconds. Full charge may pause"
                + " charging.");
    action(
        "Start observation",
        () -> {
          int r = route(battery());
          if (r < 0 || first && r != 0 || !first && r == 0) {
            blocked(first ? "Start disconnected." : "Power connection required.");
            return;
          }
          body.removeAllViews();
          title(names.get(id));
          TextView progress = note("");
          observe(
              e,
              progress,
              first ? 15 : 60,
              new Rules.Run(),
              0,
              -1,
              -1,
              x -> {
                if (first) {
                  end(
                      x.changes > 0 ? "PASS" : "REVIEW",
                      "ATTACH",
                      x.changes > 0
                          ? "Power connection observed."
                          : "No connection observed. Check outlet and cable and retry.");
                  return;
                }
                if (id.endsWith("2")) {
                  end(
                      x.changes > 0 ? "REVIEW" : "PASS",
                      "STABILITY",
                      "60 seconds • "
                          + x.changes
                          + " connection or state changes. Full charge or a manual disconnect may"
                          + " explain changes.");
                  return;
                }
                if (x.samples.isEmpty())
                  end("INCONCLUSIVE", "NO_DATA", "No valid battery power samples.");
                else {
                  metrics = powerMetrics(x);
                  info(stats(x));
                }
              });
        });
  }

  JSONObject powerMetrics(Rules.Run r) {
    JSONObject data =
        obj(
            "validSamples",
            r.samples.size(),
            "chargePercent",
            r.soc < 0 ? JSONObject.NULL : r.soc,
            "temperatureC",
            r.temp == null ? JSONObject.NULL : r.temp,
            "changes",
            r.changes,
            "route",
            r.route);
    if (!r.samples.isEmpty())
      try {
        data.put("medianNetBatteryPowerW", r.median())
            .put("p10W", Rules.percentile(r.samples, .1))
            .put("p90W", Rules.percentile(r.samples, .9));
      } catch (Exception ignored) {
      }
    return data;
  }

  String stats(Rules.Run r) {
    return "Level "
        + (r.soc < 0 ? "unknown" : r.soc + "%")
        + " • "
        + (r.temp == null ? "Temperature missing, weaker evidence" : r.temp + " °C")
        + " • route "
        + r.route
        + " • "
        + r.changes
        + " changes • "
        + r.samples.size()
        + " valid"
        + (r.samples.isEmpty()
            ? ""
            : fmt(
                " • median %.2f W, p10–p90 %.2f to %.2f W net battery power, not adapter output",
                r.median(), Rules.percentile(r.samples, .1), Rules.percentile(r.samples, .9)));
  }

  void observe(
      int e,
      TextView progress,
      int duration,
      Rules.Run run,
      int i,
      int previous,
      int status,
      Consumer<Rules.Run> finish) {
    if (!safety()) return;
    Intent b = battery();
    int r = route(b);
    if (r < 0) {
      blocked("Connection state unavailable.");
      return;
    }
    if (i == 0 && duration == 60 && r == 0) {
      blocked("Power disconnected before sampling. Reconnect and retry.");
      return;
    }
    if (i == 0) {
      run.route = r;
      run.soc = level(b);
      run.temp = temp(b);
    }
    if (i > 0
        && (previous != r || status != state(b) && !id.equals("CHG-01") && !id.equals("CHG-02")))
      run.changes++;
    if (i == duration || duration == 15 && r > 0) {
      finish.accept(run);
      return;
    }
    Double w = Rules.watts(b.getIntExtra(EXTRA_VOLTAGE, -1), current());
    if (w != null && r != 0) run.samples.add(w);
    progress.setText(
        (duration - i) + " seconds left  •  " + (r > 0 ? "Connected" : "Disconnected"));
    later(1000, () -> observe(e, progress, duration, run, i + 1, r, state(b), finish));
  }

  void comparison(int e, List<Rules.Run> runs) {
    String label = runs.size() == 1 ? "B" : "A";
    action(
        "Attached " + label + "  ·  Start",
        () -> {
          if (!safety()) return;
          if (route(battery()) <= 0) {
            blocked("Attach power first.");
            return;
          }
          handler.removeCallbacksAndMessages(null);
          later(180000, () -> end("INCONCLUSIVE", "TIMEOUT", "Comparison expired."));
          body.removeAllViews();
          title("Run " + label);
          TextView p = note("Settling for 15 seconds…");
          Runnable settle =
              new Runnable() {
                int left = 15;

                public void run() {
                  if (!safety()) return;
                  if (--left > 0) {
                    p.setText("Settling • " + left + " s");
                    later(1000, this);
                    return;
                  }
                  observe(
                      e,
                      p,
                      60,
                      new Rules.Run(),
                      0,
                      -1,
                      -1,
                      r -> {
                        runs.add(r);
                        p.setText(stats(r));
                        if (runs.size() == 1) {
                          comparison(e, runs);
                          return;
                        }
                        String c = Rules.compare(runs.get(0), runs.get(1));
                        boolean diff = c.endsWith("LOWER");
                        if (diff && runs.size() == 2) {
                          note("Repeat A to check the difference.");
                          comparison(e, runs);
                          return;
                        }
                        metrics =
                            obj(
                                "A",
                                powerMetrics(runs.get(0)),
                                "B",
                                powerMetrics(runs.get(1)),
                                "repeatA",
                                diff ? powerMetrics(r) : JSONObject.NULL);
                        String detail = "A: " + stats(runs.get(0)) + "\nB: " + stats(runs.get(1));
                        if (diff) {
                          detail += "\nRepeat A: " + stats(r);
                          if (!Rules.compare(r, runs.get(1)).equals(c)
                              || !Rules.compare(runs.get(0), r).equals("WITHIN_20_PERCENT"))
                            c = "INCONSISTENT";
                        }
                        end(
                            c.endsWith("LOWER")
                                ? "REVIEW"
                                : c.startsWith("WITHIN") ? "INFO" : "INCONCLUSIVE",
                            c,
                            detail
                                + "\n"
                                + c
                                + ". Compare a known-good combination. These readings cannot"
                                + " isolate a defective part.");
                      });
                }
              };
          later(1000, settle);
        });
  }

  void display(int e) {
    switch (id) {
      case "DSP-01":
      case "DSP-02":
      case "DSP-03":
      case "DSP-04":
        new DisplayChecks(this).instructions();
        break;
      case "DSP-05":
        float hz = getWindowManager().getDefaultDisplay().getRefreshRate();
        note("Measuring in-app frame callbacks…");
        Choreographer.FrameCallback cb =
            new Choreographer.FrameCallback() {
              long first;
              int frames;

              public void doFrame(long stamp) {
                if (e != epoch) return;
                if (first == 0) first = stamp;
                else frames++;
                if (stamp - first >= 1500000000L)
                  info(
                      fmt(
                          "OS %.1f Hz • %.1f callbacks/s • adaptive limits may apply",
                          hz, frames * 1e9 / (stamp - first)));
                else Choreographer.getInstance().postFrameCallback(this);
              }
            };
        Choreographer.getInstance().postFrameCallback(cb);
        break;
      case "DSP-06":
        float old = getWindow().getAttributes().screenBrightness;
        releases.add(() -> brightness(old));
        action(
            "Dim screen",
            () -> {
              brightness(.2f);
              later(
                  800,
                  () ->
                      action(
                          "Raise brightness",
                          () -> {
                            brightness(.75f);
                            guided("Did the brightness change?");
                          }));
            });
        break;
    }
  }

  void brightness(float b) {
    WindowManager.LayoutParams p = getWindow().getAttributes();
    p.screenBrightness = b;
    getWindow().setAttributes(p);
  }

  int sensorType(String key) {
    return new int[] {1, 4, 2, 8, 5}[key.charAt(5) - '1'];
  }

  void sensor(int e) {
    SensorManager manager = getSystemService(SensorManager.class);
    Sensor s = manager.getDefaultSensor(sensorType(id));
    if (s == null) {
      absent();
      return;
    }
    source = "SensorManager";
    boolean prox = id.endsWith("4"), light = id.endsWith("5");
    TextView instruction =
        note(
            prox
                ? "Cover then uncover the sensor at the top of the phone."
                : light ? "Shade and uncover the light sensor." : "Hold still for 3 seconds…");
    TextView live = note("");
    double[] range = {Double.MAX_VALUE, -Double.MAX_VALUE, 0};
    int[] count = {0};
    boolean[] nearFar = new boolean[2];
    SensorEventListener listener =
        new SensorEventListener() {
          long last;
          float[] first;

          public void onAccuracyChanged(Sensor s, int a) {}

          public void onSensorChanged(SensorEvent event) {
            if (epoch != e || event.timestamp <= last) return;
            last = event.timestamp;
            float[] v = event.values;
            double norm = 0, diff = 0;
            for (int i = 0; i < (prox || light ? 1 : 3); i++) {
              if (!Float.isFinite(v[i])) return;
              norm += v[i] * v[i];
              if (first != null) diff += Math.pow(v[i] - first[i], 2);
            }
            if (first == null) first = v.clone();
            norm = Math.sqrt(norm);
            range[0] = Math.min(range[0], norm);
            range[1] = Math.max(range[1], norm);
            range[2] = Math.max(range[2], Math.sqrt(diff));
            count[0]++;
            if (prox) nearFar[v[0] < Math.min(5, s.getMaximumRange()) ? 0 : 1] = true;
            if (count[0] % 5 == 1 || prox || light)
              live.setText(fmt("%d samples • %.2f", count[0], norm));
          }
        };
    releases.add(() -> manager.unregisterListener(listener));
    if (!manager.registerListener(listener, s, 40000)) {
      blocked("Sensor busy.");
      return;
    }
    if (!prox && !light)
      later(3000, () -> instruction.setText("Gently rotate and tilt, away from magnets."));
    later(
        8500,
        () -> {
          if (count[0] == 0) {
            end("INCONCLUSIVE", "TIMEOUT", "No sensor events received.");
            return;
          }
          String value =
              fmt("%d samples • magnitude %.2f–%.2f ", count[0], range[0], range[1])
                  + new String[] {"m/s²", "rad/s", "µT", "cm", "lux"}[id.charAt(5) - '1'];
          metrics = obj("samples", count[0], "minMagnitude", range[0], "maxMagnitude", range[1]);
          boolean changed =
              prox
                  ? nearFar[0] && nearFar[1]
                  : range[2] > (id.endsWith("2") ? .05 : .5)
                      && (!id.endsWith("1") || range[0] < 12 && range[1] > 7);
          end(
              light ? "INFO" : changed ? "PASS" : "INCONCLUSIVE",
              changed ? "CHANGE" : "LIMITED_CHANGE",
              value
                  + (changed
                      ? " • response observed"
                      : " • retry with more movement or cover/uncover"));
        });
  }

  void location(int e) {
    LocationManager m = getSystemService(LocationManager.class);
    TextView t = note("Waiting up to 20 seconds…");
    LocationListener l =
        new LocationListener() {
          public void onLocationChanged(Location v) {
            if (epoch == e && v.hasAccuracy())
              info(
                  fmt(
                      "Horizontal accuracy %.1f m • age %.1f s • may be network-assisted",
                      v.getAccuracy(),
                      (SystemClock.elapsedRealtimeNanos() - v.getElapsedRealtimeNanos()) / 1e9));
          }

          public void onStatusChanged(String p, int s, Bundle b) {}

          public void onProviderEnabled(String s) {}

          public void onProviderDisabled(String s) {}
        };
    releases.add(() -> m.removeUpdates(l));
    int n = 0;
    for (String provider : m.getProviders(true))
      if (provider.equals("gps") || provider.equals("network")) {
        m.requestLocationUpdates(provider, 1000, 0, l);
        n++;
      }
    if (n == 0) {
      blocked("Turn on location and retry.");
      return;
    }
    later(20000, () -> end("INCONCLUSIVE", "TIMEOUT", "No fix. Retry outdoors."));
  }

  void bio(int e) {
    CancellationSignal signal = new CancellationSignal();
    releases.add(signal::cancel);
    new BiometricPrompt.Builder(this)
        .setTitle("DeviceDoctor authentication")
        .setNegativeButton(
            "Cancel", getMainExecutor(), (d, w) -> deliver(e, () -> blocked("Prompt cancelled.")))
        .build()
        .authenticate(
            signal,
            getMainExecutor(),
            new BiometricPrompt.AuthenticationCallback() {
              public void onAuthenticationSucceeded(BiometricPrompt.AuthenticationResult r) {
                deliver(
                    e,
                    () ->
                        end("PASS", "SYSTEM_AUTH", "Android confirmed biometric authentication."));
              }

              public void onAuthenticationError(int code, CharSequence message) {
                deliver(
                    e,
                    () ->
                        end(
                            code == 12 ? "UNSUPPORTED" : "BLOCKED",
                            "AUTH_" + code,
                            message.toString()));
              }
            });
  }

  void nfc(int e) {
    NfcAdapter adapter = NfcAdapter.getDefaultAdapter(this);
    if (adapter == null) {
      absent();
      return;
    }
    if (!adapter.isEnabled()) {
      blocked("Enable NFC first.");
      return;
    }
    note(
        "Use only a known benign NDEF test tag. Never use bank, transport or identity cards. No"
            + " content is retained.");
    action(
        "Start reading",
        () -> {
          note("Hold the test tag near the phone.");
          releases.add(() -> adapter.disableReaderMode(this));
          adapter.enableReaderMode(
              this,
              tag -> {
                android.nfc.tech.Ndef n = android.nfc.tech.Ndef.get(tag);
                boolean read = n != null && n.getCachedNdefMessage() != null;
                deliver(
                    e,
                    () ->
                        end(
                            read ? "PASS" : "INCONCLUSIVE",
                            "NDEF",
                            read ? "NDEF message detected." : "No NDEF message found."));
              },
              15,
              null);
          later(15000, () -> end("BLOCKED", "ACCESSORY_REQUIRED", "No tag observed."));
        });
  }

  void network(int e) {
    ConnectivityManager cm = getSystemService(ConnectivityManager.class);
    NetworkCapabilities cap = cm.getNetworkCapabilities(cm.getActiveNetwork());
    String path =
        cap == null
            ? "Offline"
            : cap.hasTransport(4)
                ? "VPN"
                : cap.hasTransport(1) ? "Wi-Fi" : cap.hasTransport(0) ? "Cellular" : "Other";
    if (id.endsWith("1")) {
      info(path + " • active path only, internet access untested.");
      return;
    }
    if (id.endsWith("2")) {
      if (!path.equals("Wi-Fi")) {
        blocked("Connect directly to Wi-Fi.");
        return;
      }
      android.net.wifi.WifiInfo w =
          getApplicationContext()
              .getSystemService(android.net.wifi.WifiManager.class)
              .getConnectionInfo();
      if (w == null || w.getRssi() <= -127) {
        blocked("Wi-Fi metrics unavailable.");
        return;
      }
      info(
          w.getRssi()
              + " dBm"
              + (w.getFrequency() > 0 ? " • " + w.getFrequency() + " MHz" : "")
              + (w.getLinkSpeed() > 0
                  ? " • " + w.getLinkSpeed() + " Mbps link, not internet speed"
                  : ""));
      return;
    }
    if (id.endsWith("6")) {
      note(
          "Current path: "
              + path
              + ". Switch using Quick Settings. No internet probes are sent. Other apps may use"
              + " mobile data.");
      action(
          "I consent  ·  Verify switch",
          () -> {
            NetworkCapabilities c = cm.getNetworkCapabilities(cm.getActiveNetwork());
            if (c != null
                && ((path.equals("Cellular") && c.hasTransport(1))
                    || (path.equals("Wi-Fi") && c.hasTransport(0))))
              info(
                  "Observed switch from "
                      + path
                      + " to "
                      + (path.equals("Cellular") ? "Wi-Fi" : "cellular"));
            else blocked("No Wi-Fi / cellular switch verified.");
          });
      return;
    }
    end("BLOCKED", "NO_ENDPOINT", "No authorized endpoint configured. No data sent.");
  }

  void bluetooth(int e) {
    BluetoothAdapter a = BluetoothAdapter.getDefaultAdapter();
    if (a == null) {
      absent();
      return;
    }
    if (id.endsWith("3")) {
      audio(e);
      return;
    }
    boolean scan = id.endsWith("2");
    note(
        scan
            ? "Activate a known BLE advertiser. No identifiers saved. Older Android versions"
                + " require location permission for scanning."
            : "Check Bluetooth radio state.");
    action(
        scan ? "Scan for 10 seconds" : "Check state",
        () ->
            permit(
                () -> {
                  if (!scan) {
                    info(a.isEnabled() ? "Bluetooth on" : "Bluetooth off");
                    return;
                  }
                  BluetoothLeScanner s = a.getBluetoothLeScanner();
                  if (s == null) {
                    blocked("Enable Bluetooth or check BLE support.");
                    return;
                  }
                  int[] hits = {0};
                  TextView status = note("Scanning…");
                  ScanCallback cb =
                      new ScanCallback() {
                        public void onScanResult(int type, ScanResult result) {
                          if (epoch == e) status.setText(++hits[0] + " advertisements");
                        }

                        public void onScanFailed(int code) {
                          deliver(e, () -> end("INCONCLUSIVE", "SCAN_ERROR", "Scan error " + code));
                        }
                      };
                  releases.add(() -> s.stopScan(cb));
                  s.startScan(cb);
                  later(
                      10000,
                      () ->
                          end(
                              hits[0] > 0 ? "INFO" : "INCONCLUSIVE",
                              "BLE_SCAN",
                              hits[0]
                                  + " advertisements in 10 seconds. Target identity unverified."));
                },
                Build.VERSION.SDK_INT >= 31
                    ? (scan
                        ? new String[] {BLUETOOTH_SCAN, BLUETOOTH_CONNECT}
                        : new String[] {BLUETOOTH_CONNECT})
                    : scan ? new String[] {ACCESS_FINE_LOCATION} : new String[0]));
  }

  void camera(int e) {
    if (id.endsWith("4")) {
      android.hardware.camera2.CameraManager m =
          getSystemService(android.hardware.camera2.CameraManager.class);
      try {
        for (String key : m.getCameraIdList())
          if (Boolean.TRUE.equals(
              m.getCameraCharacteristics(key)
                  .get(android.hardware.camera2.CameraCharacteristics.FLASH_INFO_AVAILABLE))) {
            note("Point away from eyes. The light will stay on for two seconds.");
            action(
                "Turn on briefly",
                () -> {
                  try {
                    Runnable off =
                        () -> {
                          try {
                            m.setTorchMode(key, false);
                          } catch (Exception ignored) {
                          }
                        };
                    releases.add(off);
                    m.setTorchMode(key, true);
                    later(
                        2000,
                        () -> {
                          off.run();
                          guided("Did the light turn on and back off?");
                        });
                  } catch (Exception x) {
                    blocked("Flashlight busy.");
                  }
                });
            return;
          }
      } catch (Exception x) {
        blocked("Flash unavailable.");
        return;
      }
      absent();
      return;
    }
    ArrayList<Integer> ids = new ArrayList<>();
    Set<Integer> facing = new HashSet<>();
    for (int i = 0; i < android.hardware.Camera.getNumberOfCameras(); i++) {
      android.hardware.Camera.CameraInfo c = new android.hardware.Camera.CameraInfo();
      android.hardware.Camera.getCameraInfo(i, c);
      boolean extra = !facing.add(c.facing);
      if (id.endsWith("2") == extra) ids.add(i);
    }
    if (ids.isEmpty()) {
      absent();
      return;
    }
    cameraStep(ids, 0, e);
  }

  void cameraStep(List<Integer> ids, int pos, int e) {
    int key = ids.get(pos);
    android.hardware.Camera.CameraInfo c = new android.hardware.Camera.CameraInfo();
    android.hardware.Camera.getCameraInfo(key, c);
    boolean front = c.facing == 1;
    source = "android.hardware.Camera";
    body.removeAllViews();
    title((front ? "Front" : "Rear") + " camera " + key);
    TextureView preview = new TextureView(this);
    body.addView(preview, -1, dp(280));
    TextView prompt = note("Opening preview…");
    preview.setSurfaceTextureListener(
        new TextureView.SurfaceTextureListener() {
          public void onSurfaceTextureAvailable(SurfaceTexture surface, int w, int h) {
            if (epoch != e) return;
            guard(
                () -> {
                  android.hardware.Camera cam = android.hardware.Camera.open(key);
                  Runnable close =
                      new Runnable() {
                        boolean closed;

                        public void run() {
                          if (!closed) {
                            closed = true;
                            cam.release();
                          }
                        }
                      };
                  releases.add(close);
                  int angle = getWindowManager().getDefaultDisplay().getRotation() * 90;
                  cam.setDisplayOrientation(
                      front
                          ? (360 - (c.orientation + angle) % 360) % 360
                          : (c.orientation - angle + 360) % 360);
                  try {
                    cam.setPreviewTexture(surface);
                  } catch (Exception x) {
                    blocked("Camera preview unavailable.");
                    return;
                  }
                  android.hardware.Camera.Parameters p = cam.getParameters();
                  for (android.hardware.Camera.Size size : p.getSupportedPictureSizes())
                    if (size.width <= 1600) {
                      p.setPictureSize(size.width, size.height);
                      break;
                    }
                  if (id.endsWith("3")) {
                    if (!p.getSupportedFocusModes().contains("auto")) {
                      end("UNSUPPORTED", "FIXED_FOCUS", "Autofocus unavailable.");
                      return;
                    }
                    p.setFocusMode("auto");
                  }
                  cam.setParameters(p);
                  cam.startPreview();
                  if (id.endsWith("3")) {
                    prompt.setText(
                        "Aim at a nearby object, then a distant object. Tap preview to refocus.");
                    click(
                        preview,
                        () ->
                            cam.autoFocus(
                                (success, device) ->
                                    deliver(
                                        e,
                                        () -> {
                                          prompt.setText(
                                              success
                                                  ? "Focus reported. Tap again to refocus."
                                                  : "Focus not confirmed. Retry in good light.");
                                          if (body.getChildCount() == 3)
                                            guided("Did focus adjust visibly?");
                                        })));
                    return;
                  }
                  prompt.setText("Capture a non-personal scene. The image stays in memory.");
                  action(
                      "Capture",
                      () ->
                          cam.takePicture(
                              null,
                              null,
                              (bytes, device) ->
                                  deliver(
                                      e,
                                      () -> {
                                        BitmapFactory.Options opt = new BitmapFactory.Options();
                                        opt.inJustDecodeBounds = true;
                                        if (bytes != null)
                                          BitmapFactory.decodeByteArray(
                                              bytes, 0, bytes.length, opt);
                                        if (opt.outWidth <= 0) {
                                          end(
                                              "INCONCLUSIVE",
                                              "EMPTY_CAPTURE",
                                              "No readable photo.");
                                          return;
                                        }
                                        int width = opt.outWidth, height = opt.outHeight;
                                        opt.inJustDecodeBounds = false;
                                        opt.inSampleSize = 4;
                                        Bitmap bmp =
                                            BitmapFactory.decodeByteArray(
                                                bytes, 0, bytes.length, opt);
                                        if (bmp == null) {
                                          blocked("Photo decode failed.");
                                          return;
                                        }
                                        close.run();
                                        body.removeAllViews();
                                        title("Review capture");
                                        ImageView img = new ImageView(Main.this);
                                        img.setImageBitmap(bmp);
                                        img.setContentDescription("Captured photo");
                                        body.addView(img, -1, dp(260));
                                        note(
                                            width
                                                + " × "
                                                + height
                                                + " px • preview may be rotated");
                                        action(
                                            "Image is visible",
                                            () -> {
                                              if (pos + 1 < ids.size()) cameraStep(ids, pos + 1, e);
                                              else
                                                end(
                                                    "PASS",
                                                    "OBSERVED",
                                                    "Valid capture and user confirmation for"
                                                        + " exposed camera indices "
                                                        + ids
                                                        + ".");
                                            });
                                        alt(
                                            "Image looks wrong",
                                            () ->
                                                end(
                                                    "REVIEW",
                                                    "USER_CONCERN",
                                                    "Camera "
                                                        + key
                                                        + " image issue. Clean lens and retry in"
                                                        + " good light."));
                                      })));
                });
          }

          public void onSurfaceTextureSizeChanged(SurfaceTexture s, int w, int h) {}

          public boolean onSurfaceTextureDestroyed(SurfaceTexture s) {
            return true;
          }

          public void onSurfaceTextureUpdated(SurfaceTexture s) {}
        });
  }

  void audio(int e) {
    AudioManager am = getSystemService(AudioManager.class);
    source = "AudioTrack / AudioRecord";
    if (id.equals("AUD-04") || id.equals("AUD-05")) {
      note(
          "Use a quiet room. Audio is kept in memory for this step only. "
              + (id.endsWith("5")
                  ? "Stay quiet for two seconds, then speak for three."
                  : "Speak for four seconds."));
      action("Record voice", () -> permit(() -> record(e), RECORD_AUDIO));
      return;
    }
    boolean ear = id.equals("AUD-02"), stereo = id.equals("AUD-03");
    note(
        "Set a comfortable low volume. "
            + (ear
                ? "Keep the phone away from your ear until routing is confirmed."
                : stereo
                    ? "Left tone, then right. Mono mixing may be intentional."
                    : "Listen for a clear, quiet tone."));
    action(
        "Play tone",
        () -> {
          if (ear) {
            if (Build.VERSION.SDK_INT < 31) {
              end(
                  "UNSUPPORTED",
                  "OS_RESTRICTED",
                  "Verified receiver selection requires Android 12 in this build.");
              return;
            }
            AudioDeviceInfo receiver = null;
            for (AudioDeviceInfo a : am.getAvailableCommunicationDevices())
              if (a.getType() == 1) receiver = a;
            if (receiver == null) {
              absent();
              return;
            }
            int old = am.getMode();
            releases.add(
                () -> {
                  am.clearCommunicationDevice();
                  am.setMode(old);
                });
            am.setMode(AudioManager.MODE_IN_COMMUNICATION);
            if (!am.setCommunicationDevice(receiver)) {
              blocked("Receiver route unavailable.");
              return;
            }
          }
          int len = 32000;
          short[] tone = new short[len * 2];
          for (int i = 0; i < len; i++) {
            short v =
                (short)
                    (2400
                        * Math.sin(2 * Math.PI * 440 * i / 16000)
                        * Math.min(1, Math.min(i % 16000, 15999 - i % 16000) / 600.));
            if (!stereo || i < len / 2) tone[2 * i] = v;
            if (!stereo || i >= len / 2) tone[2 * i + 1] = v;
          }
          play(e, tone, true, ear, "");
        });
  }

  Runnable watchRoute(AudioRouting a, int e) {
    AudioRouting.OnRoutingChangedListener l =
        new AudioRouting.OnRoutingChangedListener() {
          int last = -1;

          public void onRoutingChanged(AudioRouting r) {
            AudioDeviceInfo device = r.getRoutedDevice();
            int key = device == null ? -1 : device.getId();
            if (epoch == e
                && last != -1
                && last != key
                && !(r instanceof AudioRecord && ((AudioRecord) r).getRecordingState() != 3))
              end(
                  "INCONCLUSIVE",
                  "ROUTE_CHANGED",
                  "Audio device changed. Retry with a stable route.");
            last = key;
          }
        };
    a.addOnRoutingChangedListener(l, handler);
    Runnable detach =
        new Runnable() {
          boolean detached;

          public void run() {
            if (!detached) {
              detached = true;
              a.removeOnRoutingChangedListener(l);
            }
          }
        };
    releases.add(detach);
    later(200, () -> l.onRoutingChanged(a));
    return detach;
  }

  void play(int e, short[] pcm, boolean stereo, boolean ear, String stats) {
    AudioManager am = getSystemService(AudioManager.class);
    int stream = ear ? 0 : 3;
    AudioManager.OnAudioFocusChangeListener focus =
        change -> {
          if (change < 0)
            deliver(
                e,
                () ->
                    end(
                        "INCONCLUSIVE",
                        "AUDIO_INTERRUPTED",
                        "Audio focus lost. Retry after the interruption."));
        };
    if (am.requestAudioFocus(focus, stream, AudioManager.AUDIOFOCUS_GAIN_TRANSIENT) != 1) {
      blocked("Audio focus unavailable.");
      return;
    }
    releases.add(() -> am.abandonAudioFocus(focus));
    if (am.getStreamVolume(stream) == 0) {
      blocked("Volume muted. Set a low audible volume and retry.");
      return;
    }
    body.removeAllViews();
    title(names.get(id));
    note("Playing…");
    AudioTrack track =
        new AudioTrack(stream, 16000, stereo ? 12 : 4, 2, pcm.length * 2, AudioTrack.MODE_STATIC);
    releases.add(
        () -> {
          try {
            track.stop();
          } finally {
            track.release();
          }
        });
    if (track.write(pcm, 0, pcm.length) != pcm.length) {
      blocked("Playback buffer unavailable.");
      return;
    }
    track.setVolume(stereo ? .65f : .45f);
    track.play();
    watchRoute(track, e);
    later(
        450,
        () -> {
          AudioDeviceInfo r = track.getRoutedDevice();
          if (r == null) {
            blocked("Cannot verify audio route.");
            return;
          }
          int type = r.getType();
          boolean bt = type == 8 || type == 7 || type == 26 || type == 27;
          if (ear && type != 1
              || id.equals("AUD-01") && type != 2 && type != 24
              || id.equals("BT-03") && !bt
              || id.equals("AUD-06") && !bt && type != 3 && type != 4 && type != 22) {
            blocked("Select the requested audio output first. Active Android route type " + type);
            return;
          }
          later(
              (stereo ? 2000 : 4000) - 450,
              () -> {
                body.removeAllViews();
                title("Playback");
                String evidence = stats + " • Android route " + type;
                note(evidence);
                action(
                    id.equals("AUD-03") ? "Heard left then right" : "Clear sound",
                    () -> end("PASS", "OBSERVED", "User confirmed playback. " + evidence));
                for (String result : new String[] {"Distorted or mixed", "Silent"})
                  alt(
                      result,
                      () ->
                          end(
                              "REVIEW",
                              "USER_CONCERN",
                              result
                                  + ". Check volume, routing, case obstruction and mono settings. "
                                  + evidence));
              });
        });
  }

  double dbfs(short[] data, int start, int stop) {
    double total = 0;
    for (int i = start; i < stop; i++) total += Math.pow(data[i] / 32768., 2);
    return 20 * Math.log10(Math.max(1e-9, Math.sqrt(total / (stop - start))));
  }

  void record(int e) {
    body.removeAllViews();
    boolean room = id.endsWith("5");
    TextView t = note(room ? "Stay silent…" : "Speak now…");
    AudioRecord recorder =
        new AudioRecord(
            1, 16000, 16, 2, Math.max(16384, AudioRecord.getMinBufferSize(16000, 16, 2)));
    Runnable finish =
        new Runnable() {
          boolean done;

          public synchronized void run() {
            if (!done) {
              done = true;
              try {
                recorder.stop();
              } finally {
                recorder.release();
              }
            }
          }
        };
    releases.add(finish);
    recorder.startRecording();
    Runnable detach = watchRoute(recorder, e);
    if (room) later(2000, () -> t.setText("Speak now…"));
    Runnable timeout =
        () -> {
          if (e == epoch) end("INCONCLUSIVE", "TIMEOUT", "Recording stalled.");
        };
    handler.postDelayed(timeout, 7500);
    worker.execute(
        () -> {
          try {
            short[] pcm = new short[room ? 80000 : 64000];
            int off = 0;
            while (off < pcm.length && epoch == e) {
              int k = recorder.read(pcm, off, Math.min(1024, pcm.length - off));
              if (k <= 0) throw new IOException();
              off += k;
            }
            if (epoch != e) return;
            int clip = 0;
            for (short val : pcm) if (Math.abs((int) val) >= 32440) clip++;
            double db = dbfs(pcm, room ? 32000 : 0, pcm.length), ratio = 100. * clip / pcm.length;
            String metrics =
                fmt("Speech %.1f dBFS • %.2f%% clipped", db, ratio)
                    + (room
                        ? fmt(
                            " • Speech minus room %.1f dB. Automatic gain affects results.",
                            db - dbfs(pcm, 0, 32000))
                        : "");
            deliver(
                e,
                () -> {
                  handler.removeCallbacks(timeout);
                  detach.run();
                  finish.run();
                  showVoiceSample(e, pcm, room, db, ratio, metrics);
                });
          } catch (Exception x) {
            deliver(e, () -> blocked("Microphone busy or access revoked."));
          }
        });
  }

  void showVoiceSample(int e, short[] pcm, boolean room, double db, double ratio, String metrics) {
    body.removeAllViews();
    title("Voice sample");
    note(metrics);
    if (db < -65 || ratio > 5) {
      end("REVIEW", "SIGNAL", metrics + ". Check input, Bluetooth and room noise. Retry.");
      return;
    }
    if (room) {
      info(metrics);
      return;
    }
    View wave =
        new View(this) {
          protected void onDraw(Canvas c) {
            Paint p = new Paint();
            p.setColor(accent);
            for (int x = 0; x < getWidth(); x++) {
              int peak = 0;
              for (int j = x * pcm.length / getWidth(); j < (x + 1) * pcm.length / getWidth(); j++)
                peak = Math.max(peak, Math.abs((int) pcm[j]));
              float y = Math.min(1, peak / 9000f) * getHeight() / 2;
              c.drawLine(x, getHeight() / 2 - y, x, getHeight() / 2 + y + 1, p);
            }
          }
        };
    wave.setContentDescription("Recorded voice waveform");
    body.addView(wave, -1, dp(112));
    action("Replay recording", () -> play(e, pcm, false, false, metrics));
  }

  void load(int e) {
    for (int i = 0; i < index; i++)
      if (results().optJSONObject(i).optString("status").equals("FAIL")) {
        blocked("Previous file verification failed. Stop load testing and back up your files.");
        return;
      }
    if (!safety()) return;
    boolean cpu = id.startsWith("PER");
    if (id.equals("PER-03") && Build.VERSION.SDK_INT < 29) {
      end("UNSUPPORTED", "OS_RESTRICTED", "Thermal API requires Android 10.");
      return;
    }
    if (id.equals("STO-04")) {
      worker.execute(
          () -> {
            File[] left = getCacheDir().listFiles(f -> f.getName().startsWith("dd-probe-"));
            deliver(
                e,
                () ->
                    end(
                        left != null && left.length == 0 ? "PASS" : "REVIEW",
                        "CACHE_SCAN",
                        "Remaining app test files: " + (left == null ? "unknown" : left.length)));
          });
      return;
    }
    int size = Rules.size(getCacheDir().getUsableSpace(), prefs.getInt("size", 32));
    if (!cpu && size == 0) {
      blocked("At least 256 MiB free is required.");
      return;
    }
    note(
        cpu
            ? "Up to 3 seconds of SHA-256 hashing. Stop if the phone becomes hot."
            : "Write, sync, read, verify and remove "
                + size
                + " MiB in private cache. Stop if the phone becomes hot.");
    action(
        "Start bounded test",
        () -> {
          if (!safety()) return;
          body.removeAllViews();
          title("Testing…");
          note("Use Pause to stop.");
          source = "SHA-256 / Android";
          later(30000, () -> end("INCONCLUSIVE", "TIMEOUT", "Time limit reached."));
          Runnable monitor =
              new Runnable() {
                public void run() {
                  if (safety()) later(250, this);
                }
              };
          later(250, monitor);
          String key = id;
          worker.execute(
              () -> {
                try {
                  java.security.MessageDigest md =
                      java.security.MessageDigest.getInstance("SHA-256");
                  if (cpu) {
                    byte[] data = new byte[262144];
                    new Random(1).nextBytes(data);
                    String before = thermal();
                    long start = System.nanoTime();
                    int count = 0;
                    while (epoch == e && System.nanoTime() - start < 3000000000L) {
                      md.update(data);
                      count++;
                    }
                    double rate = count * 262144. * 1000 / (System.nanoTime() - start);
                    String after = thermal();
                    deliver(
                        e,
                        () -> {
                          if (safety())
                            info(
                                fmt(
                                    "SHA-256 v1 • %.2f MB/s • OS thermal status %s → %s",
                                    rate, before, after));
                        });
                    return;
                  }
                  for (int attempt = 0; attempt < 2; attempt++) {
                    File file = File.createTempFile("dd-probe-", ".bin", getCacheDir());
                    byte[] data = new byte[65536];
                    Random rnd = new Random(42);
                    boolean match;
                    String stats;
                    boolean removed;
                    try {
                      long start = System.nanoTime();
                      try (FileOutputStream out = new FileOutputStream(file)) {
                        for (int i = 0; i < size * 16; i++) {
                          if (epoch != e) return;
                          rnd.nextBytes(data);
                          md.update(data);
                          out.write(data);
                        }
                        out.getFD().sync();
                      }
                      long mid = System.nanoTime();
                      byte[] expected = md.digest();
                      try (FileInputStream in = new FileInputStream(file)) {
                        int n;
                        while ((n = in.read(data)) != -1) {
                          if (epoch != e) return;
                          md.update(data, 0, n);
                        }
                      }
                      long stop = System.nanoTime();
                      match = Arrays.equals(expected, md.digest());
                      stats =
                          fmt(
                              "%d MiB • write incl. generation, hash & fsync %.2f MB/s • read &"
                                  + " hash %.2f MB/s • cache affects rates",
                              size,
                              size * 1048576000. / (mid - start),
                              size * 1048576000. / (stop - mid));
                    } finally {
                      removed = file.delete() && !file.exists();
                    }
                    if (!removed) {
                      deliver(
                          e,
                          () ->
                              end(
                                  "REVIEW",
                                  "CLEANUP",
                                  "Temporary file deletion not confirmed. Retry on next launch."));
                      return;
                    }
                    if (match) {
                      int tries = attempt;
                      deliver(
                          e,
                          () -> {
                            if (safety())
                              end(
                                  tries > 0 ? "REVIEW" : key.endsWith("2") ? "INFO" : "PASS",
                                  "SHA256",
                                  stats
                                      + " • SHA-256 matched"
                                      + (tries > 0 ? " only after retry" : "")
                                      + " • removed");
                          });
                      return;
                    }
                  }
                  deliver(
                      e,
                      () ->
                          end(
                              "FAIL",
                              "REPEATED_MISMATCH",
                              "Private file hash mismatch twice. Back up important files and seek"
                                  + " service. Stop further load tests."));
                } catch (Exception x) {
                  deliver(
                      e,
                      () ->
                          end(
                              "INCONCLUSIVE",
                              "IO_ERROR",
                              "Operation interrupted or space unavailable. Check storage and"
                                  + " retry."));
                }
              });
        });
  }

  protected void onActivityResult(int request, int result, Intent data) {
    if (!active || request != pending || picked == null) return;
    external = false;
    if (result != RESULT_OK
        || data == null
        || data.getData() == null
        || (data.getFlags() & Intent.FLAG_GRANT_WRITE_URI_PERMISSION) == 0) {
      blocked("Writable folder was not selected.");
      return;
    }
    guard(() -> picked.accept(data.getData()));
  }

  void externalFile(Uri tree, int e) {
    body.removeAllViews();
    title("Checking folder…");
    later(
        15000,
        () ->
            end(
                "INCONCLUSIVE",
                "TIMEOUT",
                "Provider timed out. Check for a leftover DeviceDoctor test file."));
    worker.execute(
        () -> {
          ContentResolver cr = getContentResolver();
          Uri file = null;
          boolean ok = false, removed = false;
          try {
            Uri parent =
                DocumentsContract.buildDocumentUriUsingTree(
                    tree, DocumentsContract.getTreeDocumentId(tree));
            if (epoch != e) return;
            file =
                DocumentsContract.createDocument(
                    cr,
                    parent,
                    "application/octet-stream",
                    "DeviceDoctor-" + UUID.randomUUID() + ".bin");
            if (file == null || file.equals(parent)) {
              file = null;
              throw new IOException();
            }
            byte[] bytes = new byte[8192];
            new Random().nextBytes(bytes);
            if (epoch != e) return;
            try (OutputStream out = cr.openOutputStream(file, "w")) {
              out.write(bytes);
            }
            if (epoch != e) return;
            try (DataInputStream in = new DataInputStream(cr.openInputStream(file))) {
              byte[] copy = new byte[8192];
              in.readFully(copy);
              ok = Arrays.equals(bytes, copy) && in.read() == -1;
            }
          } catch (Exception ignored) {
          } finally {
            if (file != null)
              try {
                removed = DocumentsContract.deleteDocument(cr, file);
              } catch (Exception ignored) {
              }
          }
          boolean valid = ok, cleaned = removed, created = file != null;
          deliver(
              e,
              () ->
                  end(
                      valid && cleaned ? "PASS" : created ? "INCONCLUSIVE" : "BLOCKED",
                      "DOCUMENT_PROVIDER",
                      !created
                          ? "Could not create test file."
                          : (valid ? "8 KiB matched." : "Read/write unverified.")
                              + (cleaned
                                  ? " Removed."
                                  : " Check selected folder for leftover DeviceDoctor test"
                                      + " file.")));
        });
  }
}
