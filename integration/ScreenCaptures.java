package app.devicedoctor.local;

import static org.junit.Assert.*;

import android.graphics.*;
import android.os.Looper;
import android.view.*;
import java.io.*;
import java.util.concurrent.TimeUnit;
import org.json.*;
import org.junit.*;
import org.junit.runner.RunWith;
import org.robolectric.*;
import org.robolectric.annotation.*;

@RunWith(RobolectricTestRunner.class)
@Config(sdk = 32, manifest = Config.NONE, qualifiers = "w390dp-h844dp-xxhdpi")
@LooperMode(LooperMode.Mode.PAUSED)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
public class ScreenCaptures {
  Main m;
  File output;

  void idle(int ms) {
    Shadows.shadowOf(Looper.getMainLooper()).idleFor(ms, TimeUnit.MILLISECONDS);
  }

  void capture(String name) throws Exception {
    View root = m.root;
    int w = 1170, h = 2532;
    root.measure(
        View.MeasureSpec.makeMeasureSpec(w, View.MeasureSpec.EXACTLY),
        View.MeasureSpec.makeMeasureSpec(h, View.MeasureSpec.EXACTLY));
    root.layout(0, 0, w, h);
    Bitmap b = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888);
    root.draw(new Canvas(b));
    try (FileOutputStream f = new FileOutputStream(new File(output, name + ".png"))) {
      assertTrue(b.compress(Bitmap.CompressFormat.PNG, 100, f));
    }
    b.recycle();
  }

  void runTest(String id) {
    m.clean();
    m.session =
        Main.obj(
            "mode",
            m.names.get(id),
            "plan",
            id,
            "results",
            new JSONArray(),
            "sessionId",
            "demo-" + id,
            "startedAt",
            Main.now(),
            "model",
            m.model(),
            "android",
            "12",
            "appVersion",
            "0.1.2");
    m.resumeSession();
    idle(150);
  }

  View enter(String id) {
    runTest(id);
    m.body.getChildAt(m.body.getChildCount() - 1).performClick();
    idle(80);
    assertTrue(m.immersive);
    return m.root.getChildAt(0);
  }

  @Test
  public void demo() throws Exception {
    output = new File(System.getProperty("captures", "captures"));
    output.mkdirs();
    org.robolectric.shadows.ShadowBuild.setManufacturer("Google");
    org.robolectric.shadows.ShadowBuild.setModel("Pixel 6");
    org.robolectric.android.controller.ActivityController<Main> ctl =
        Robolectric.buildActivity(Main.class).setup();
    m = ctl.get();
    try {
      capture("home");
      for (String id : new String[] {"DSP-01", "DSP-02"}) {
        View panel = enter(id);
        for (String name :
            id.equals("DSP-01")
                ? new String[] {"black", "white", "red", "green", "blue", "gray"}
                : new String[] {"charcoal", "silver"}) {
          capture("pixel-" + name);
          idle(750);
          panel.performClick();
        }
        capture("review-" + id);
      }
      View grid = enter("DSP-03");
      capture("touch-0");
      for (int i = 0; i < 96; i++) {
        int y = i / 8, x = y % 2 == 0 ? i % 8 : 7 - i % 8;
        MotionEvent ev =
            MotionEvent.obtain(
                0,
                0,
                i == 0 ? MotionEvent.ACTION_DOWN : MotionEvent.ACTION_MOVE,
                (x + .5f) * grid.getWidth() / 8,
                (y + .5f) * grid.getHeight() / 12,
                0);
        grid.onTouchEvent(ev);
        ev.recycle();
        if (i < 95 && (i % 4 == 3 || i == 94)) capture("touch-" + (i + 1));
      }
      assertEquals("PASS", m.results().optJSONObject(0).optString("status"));
      capture("report");
      View multi = enter("DSP-04");
      ctl.windowFocusChanged(true);
      MotionEvent.PointerProperties[] fingers = new MotionEvent.PointerProperties[2];
      MotionEvent.PointerCoords[] points = new MotionEvent.PointerCoords[2];
      for (int i = 0; i < 2; i++) {
        fingers[i] = new MotionEvent.PointerProperties();
        fingers[i].id = i;
        fingers[i].toolType = MotionEvent.TOOL_TYPE_FINGER;
        points[i] = new MotionEvent.PointerCoords();
        points[i].x = 300 + 570 * i;
        points[i].y = 670 + 1192 * i;
      }
      for (int j = 0; j <= 2; j++) {
        if (j > 0) {
          MotionEvent ev =
              MotionEvent.obtain(
                  0,
                  0,
                  j == 1 ? 0 : 261,
                  j,
                  fingers,
                  points,
                  0,
                  0,
                  1f,
                  1f,
                  0,
                  0,
                  InputDevice.SOURCE_TOUCHSCREEN,
                  0);
          multi.onTouchEvent(ev);
          ev.recycle();
        }
        capture("multi-" + j);
      }
      idle(510);
      assertEquals("PASS", m.results().optJSONObject(0).optString("status"));
      for (String key :
          new String[] {
            "CAB-01", "CHG-02", "STO-02", "PER-01", "BT-02", "LOC-01", "CAM-01", "AUD-04", "NFC-01",
            "USB-02", "DSP-06"
          }) {
        runTest(key);
        capture(key);
      }
      runTest("AUD-04");
      // Controlled 4-second PCM fixture exercises the app's playback view without microphone
      // access.
      short[] pcm = new short[64000];
      for (int i = 0; i < pcm.length; i++) {
        double t = i / 16000.;
        pcm[i] =
            (short)
                (7600
                    * Math.sin(1100 * t + 4 * Math.sin(42 * t))
                    * Math.pow(Math.sin(t * 9), 2)
                    * Math.cos(t * 3.5));
      }
      m.showVoiceSample(
          m.epoch,
          pcm,
          false,
          m.dbfs(pcm, 0, pcm.length),
          0,
          Main.fmt("Speech %.1f dBFS • 0.00%% clipped", m.dbfs(pcm, 0, pcm.length)));
      capture("waveform");
      m.clean();
      m.tests(8);
      capture("camera");
      m.tests(9);
      capture("motion");
      m.tests(6);
      capture("network");
      m.tests(2);
      capture("cables");
    } finally {
      ctl.pause().stop().destroy();
    }
  }
}
