package app.devicedoctor.local;

import android.app.AlertDialog;
import android.graphics.*;
import android.os.Build;
import android.view.*;
import java.util.BitSet;

/** One run owns the whole app window until completion, interruption or retry. */
final class DisplayChecks {
  private final Main app;
  private final boolean touch, multi;
  private final int epoch;
  private boolean open;
  private Runnable restore;
  private AlertDialog menu;
  private final BitSet visited = new BitSet(96);
  private int peak;

  DisplayChecks(Main app) {
    this.app = app;
    epoch = app.epoch;
    multi = app.id.equals("DSP-04");
    touch = multi || app.id.equals("DSP-03");
  }

  void instructions() {
    app.note(
        multi
            ? "Place two fingers on the screen. Hold both rings steady for half a second."
            : touch
                ? "Trace or tap all 96 cells. Each touched cell turns green and gains a dot. The"
                    + " check finishes automatically when all cells are marked."
                : "Look for dots, lines, tint or persistent images. Tap to advance through each"
                    + " full-screen pattern.");
    app.note(
        "Hold one finger still for a second or use Back to open the controls. Swipe from an edge if"
            + " you need to reveal Android’s navigation bar.");
    app.action(
        touch ? "Start full-screen test" : "Show full-screen patterns",
        () -> {
          if (open || app.epoch != epoch) return;
          app.source = touch ? "MotionEvent" : "Full-screen visual inspection";
          enter(touch ? new Grid() : patterns());
        });
  }

  private void enter(View content) {
    Window window = app.getWindow();
    View decor = window.getDecorView();
    int flags = decor.getSystemUiVisibility();
    int cutout = Build.VERSION.SDK_INT >= 28 ? window.getAttributes().layoutInDisplayCutoutMode : 0;
    int left = app.root.getPaddingLeft(),
        top = app.root.getPaddingTop(),
        right = app.root.getPaddingRight(),
        bottom = app.root.getPaddingBottom();
    WindowInsetsController controller =
        Build.VERSION.SDK_INT >= 30 ? window.getInsetsController() : null;
    int behavior = controller == null ? 0 : controller.getSystemBarsBehavior();
    open = app.immersive = true;
    restore =
        () -> {
          if (!open) return;
          open = app.immersive = false;
          if (menu != null) menu.dismiss();
          if (Build.VERSION.SDK_INT >= 28) cutoutMode(window, cutout);
          if (controller != null) {
            controller.setSystemBarsBehavior(behavior);
            controller.show(WindowInsets.Type.systemBars());
            if (Build.VERSION.SDK_INT < 35) window.setDecorFitsSystemWindows(true);
          }
          decor.setSystemUiVisibility(flags);
          app.root.setPadding(left, top, right, bottom);
          app.root.requestApplyInsets();
        };
    app.releases.add(restore);
    if (Build.VERSION.SDK_INT >= 28)
      cutoutMode(
          window,
          Build.VERSION.SDK_INT >= 30
              ? WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS
              : WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES);
    if (controller != null) {
      window.setDecorFitsSystemWindows(false);
      controller.setSystemBarsBehavior(
          WindowInsetsController.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE);
      controller.hide(WindowInsets.Type.systemBars());
    } else {
      decor.setSystemUiVisibility(
          View.SYSTEM_UI_FLAG_FULLSCREEN
              | View.SYSTEM_UI_FLAG_HIDE_NAVIGATION
              | View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY
              | View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN
              | View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION
              | View.SYSTEM_UI_FLAG_LAYOUT_STABLE);
    }
    app.back = this::options;
    app.root.setPadding(0, 0, 0, 0);
    app.root.removeAllViews();
    app.root.addView(content, -1, -1);
    app.root.requestApplyInsets();
  }

  private static void cutoutMode(Window window, int mode) {
    WindowManager.LayoutParams attrs = window.getAttributes();
    attrs.layoutInDisplayCutoutMode = mode;
    window.setAttributes(attrs);
  }

  private void options() {
    if (!open || app.epoch != epoch || menu != null) return;
    boolean partial = touch && !multi;
    String title =
        partial
            ? visited.cardinality() + " / 96 cells touched"
            : multi ? "Peak contacts: " + peak : app.names.get(app.id);
    String[] items =
        partial
            ? new String[] {"Continue", "Retry", "Pause", "Skip", "Finish with current coverage"}
            : new String[] {"Continue", "Retry", "Pause", "Skip"};
    menu =
        new AlertDialog.Builder(app)
            .setTitle(title)
            .setItems(
                items,
                (d, i) -> {
                  if (!open || epoch != app.epoch) return;
                  switch (i) {
                    case 1:
                      app.next();
                      break;
                    case 2:
                      app.pause();
                      break;
                    case 3:
                      app.end("SKIPPED", "USER_SKIP", "Skipped by user.");
                      break;
                    case 4:
                      app.end(
                          "INCONCLUSIVE",
                          "PARTIAL_COVERAGE",
                          visited.cardinality()
                              + "/96 visited • zero-based cells "
                              + visited
                              + ". Clean the screen and retest. Hinges or system gestures may"
                              + " obscure cells.");
                      break;
                    default:
                      break;
                  }
                })
            .create();
    menu.setOnDismissListener(d -> menu = null);
    menu.show();
  }

  private View patterns() {
    int[] colors =
        app.id.equals("DSP-01")
            ? new int[] {Color.BLACK, Color.WHITE, Color.RED, Color.GREEN, Color.BLUE, Color.GRAY}
            : new int[] {0xff303030, 0xffcccccc};
    String[] names =
        colors.length == 2
            ? new String[] {"Dark gray", "Light gray"}
            : new String[] {"Black", "White", "Red", "Green", "Blue", "Gray"};
    View panel = new View(app);
    Runnable advance =
        new Runnable() {
          int index;

          public void run() {
            if (index == colors.length) {
              restore.run();
              app.page(app.names.get(app.id), app::pause, false);
              app.guided("Were the patterns uniform and free of visible defects?");
              app.alt("Retry", app::next);
              app.alt("Skip", () -> app.end("SKIPPED", "USER_SKIP", "Skipped"));
              return;
            }
            panel.setContentDescription(
                names[index] + ". Tap for next pattern. Hold for controls.");
            panel.setBackgroundColor(colors[index++]);
            app.metrics =
                Main.obj(
                    "patternsShown",
                    new org.json.JSONArray(java.util.Arrays.asList(names).subList(0, index)));
            panel.setClickable(false);
            app.later(700, () -> panel.setClickable(true));
          }
        };
    app.click(
        panel,
        () -> {
          if (open && panel.isClickable() && menu == null) advance.run();
        });
    panel.setOnLongClickListener(
        v -> {
          options();
          return true;
        });
    advance.run();
    return panel;
  }

  private final class Grid extends View {
    final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    int holdSerial, pairSerial;
    // Contact coordinates live only in this view and are never saved in reports.
    final float[] cx = new float[32], cy = new float[32];
    int contacts;

    private void drawContacts(Canvas canvas) {
      canvas.drawColor(Main.ink);
      paint.setTextAlign(Paint.Align.CENTER);
      paint.setTypeface(Typeface.DEFAULT_BOLD);
      float size = Math.min(getWidth(), getHeight());
      paint.setTextSize(size * .19f);
      paint.setColor(Main.mint);
      canvas.drawText(Integer.toString(contacts), getWidth() / 2f, getHeight() / 2f, paint);
      paint.setTextSize(size * .047f);
      paint.setColor(Main.white);
      canvas.drawText(
          contacts == 1 ? "CONTACT" : "CONTACTS",
          getWidth() / 2f,
          getHeight() / 2f + size * .08f,
          paint);
      for (int j = 0; j < contacts; j++) {
        paint.setColor(0x4058f4b4);
        canvas.drawCircle(cx[j], cy[j], size * .132f, paint);
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeWidth(size * .009f);
        paint.setColor(Main.mint);
        canvas.drawCircle(cx[j], cy[j], size * .131f, paint);
        paint.setStyle(Paint.Style.FILL);
        canvas.drawCircle(cx[j], cy[j], size * .029f, paint);
      }
    }

    int first = -1, second = -1;
    float x0, y0;
    final int slop = ViewConfiguration.get(app).getScaledTouchSlop();

    Grid() {
      super(app);
      setContentDescription(
          multi ? "Hold two fingers for half a second" : "Full-screen 8 by 12 touch grid");
      setOnLongClickListener(
          v -> {
            options();
            return true;
          });
    }

    @Override
    protected void onDraw(Canvas canvas) {
      if (multi) {
        drawContacts(canvas);
        return;
      }
      float w = getWidth() / 8f, h = getHeight() / 12f;
      for (int i = 0; i < 96; i++) {
        float x = i % 8 * w, y = i / 8 * h;
        paint.setColor(visited.get(i) ? Main.accent : 0xffdce8e8);
        canvas.drawRoundRect(x + 2, y + 2, x + w - 2, y + h - 2, 7, 7, paint);
        if (visited.get(i)) {
          paint.setColor(Main.white);
          canvas.drawCircle(x + w / 2, y + h / 2, app.dp(2), paint);
        }
      }
    }

    @Override
    public boolean onTouchEvent(MotionEvent ev) {
      if (!open || epoch != app.epoch || menu != null) return true;
      int a = ev.getActionMasked(), count = ev.getPointerCount();
      if (a == MotionEvent.ACTION_DOWN) {
        int serial = ++holdSerial;
        x0 = ev.getX();
        y0 = ev.getY();
        app.later(
            1000,
            () -> {
              if (holdSerial == serial) performLongClick();
            });
      } else if (a != MotionEvent.ACTION_MOVE
          || Math.hypot(ev.getX() - x0, ev.getY() - y0) > slop) {
        holdSerial++;
      }
      if (a == MotionEvent.ACTION_CANCEL || a == MotionEvent.ACTION_UP) count = 0;
      if (a == MotionEvent.ACTION_POINTER_UP) count--;
      peak = Math.max(peak, count);
      if (multi) {
        contacts = 0;
        for (int j = 0; j < ev.getPointerCount() && contacts < count && contacts < cx.length; j++) {
          if (a == MotionEvent.ACTION_POINTER_UP && j == ev.getActionIndex()) continue;
          cx[contacts] = ev.getX(j);
          cy[contacts++] = ev.getY(j);
        }
        trackPair(ev, count);
        invalidate();
        return true;
      }
      if (a == MotionEvent.ACTION_CANCEL) return true;
      for (int t = 0; t < ev.getPointerCount(); t++)
        for (int j = -1; j < ev.getHistorySize(); j++) {
          int cell =
              Rules.cell(
                  j < 0 ? ev.getX(t) : ev.getHistoricalX(t, j),
                  j < 0 ? ev.getY(t) : ev.getHistoricalY(t, j),
                  getWidth(),
                  getHeight());
          if (cell >= 0) visited.set(cell);
        }
      app.metrics =
          Main.obj(
              "visited",
              visited.cardinality(),
              "grid",
              visited.toString(),
              "testable",
              96,
              "widthPx",
              getWidth(),
              "heightPx",
              getHeight());
      if (visited.cardinality() == 96)
        app.end(
            "PASS",
            "GRID",
            "96/96 full-screen grid cells visited. Cutouts and system-reserved areas cannot be"
                + " verified.");
      invalidate();
      return true;
    }

    void trackPair(MotionEvent event, int count) {
      int lifted =
          event.getActionMasked() == MotionEvent.ACTION_POINTER_UP ? event.getActionIndex() : -1;
      int a = first < 0 ? -1 : event.findPointerIndex(first),
          b = second < 0 ? -1 : event.findPointerIndex(second);
      if (count >= 2 && a >= 0 && b >= 0 && a != lifted && b != lifted) return;
      int serial = ++pairSerial;
      first = second = -1;
      if (count < 2) return;
      first = event.getPointerId(lifted == 0 ? 1 : 0);
      second = event.getPointerId(lifted == 0 || lifted == 1 ? 2 : 1);
      app.later(
          500,
          () -> {
            if (serial == pairSerial && menu == null && isAttachedToWindow() && hasWindowFocus()) {
              app.metrics = Main.obj("peakContacts", peak);
              app.end(
                  "PASS",
                  "CONTACTS",
                  "Two simultaneous touches held for 0.5 s. Observed peak " + peak);
            }
          });
    }

    @Override
    public void onWindowFocusChanged(boolean focus) {
      super.onWindowFocusChanged(focus);
      if (!focus) {
        contacts = 0;
        invalidate();
        holdSerial++;
        pairSerial++;
        first = second = -1;
      }
    }
  }
}
