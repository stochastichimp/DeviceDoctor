package app.devicedoctor.local;

import static org.junit.Assert.*;

import android.graphics.*;
import android.graphics.drawable.ColorDrawable;
import android.os.Looper;
import android.view.*;
import java.util.concurrent.TimeUnit;
import org.json.*;
import org.junit.*;
import org.junit.runner.RunWith;
import org.robolectric.*;
import org.robolectric.annotation.*;

@RunWith(RobolectricTestRunner.class)
@Config(
    sdk = {32, 35},
    manifest = Config.NONE,
    qualifiers = "w390dp-h844dp-xxhdpi")
@LooperMode(LooperMode.Mode.PAUSED)
public class DisplayTest {
  Main m;
  org.robolectric.android.controller.ActivityController<Main> controller;

  void idle(int ms) {
    Shadows.shadowOf(Looper.getMainLooper()).idleFor(ms, TimeUnit.MILLISECONDS);
  }

  View start(String id) {
    m.session =
        Main.obj(
            "mode",
            "Test",
            "plan",
            id,
            "results",
            new JSONArray(),
            "sessionId",
            "demo",
            "startedAt",
            Main.now(),
            "model",
            m.model(),
            "android",
            "12");
    m.resumeSession();
    idle(120);
    m.body.getChildAt(m.body.getChildCount() - 1).performClick();
    idle(50);
    assertTrue(m.immersive);
    assertEquals(1, m.root.getChildCount());
    assertEquals(0, m.root.getPaddingTop() + m.root.getPaddingBottom());
    View v = m.root.getChildAt(0);
    assertEquals(-1, v.getLayoutParams().height);
    assertEquals(-1, v.getLayoutParams().width);
    assertEquals(m.root.getHeight(), v.getHeight());
    assertEquals(m.root.getWidth(), v.getWidth());
    assertTrue(v.getWidth() > 0);
    return v;
  }

  @Before
  public void setup() {
    controller = Robolectric.buildActivity(Main.class).setup();
    m = controller.get();
  }

  @Test
  public void colors() {
    for (String id : new String[] {"DSP-01", "DSP-02"}) {
      View v = start(id);
      int[] colors =
          id.equals("DSP-01")
              ? new int[] {Color.BLACK, Color.WHITE, Color.RED, Color.GREEN, Color.BLUE, Color.GRAY}
              : new int[] {0xff303030, 0xffcccccc};
      for (int color : colors) {
        assertEquals(color, ((ColorDrawable) v.getBackground()).getColor());
        v.performClick();
        assertEquals(color, ((ColorDrawable) v.getBackground()).getColor());
        idle(740);
        v.performClick();
      }
      assertFalse(m.immersive);
      assertTrue(m.active);
      m.pause();
    }
  }

  @Test
  public void touch() {
    View v = start("DSP-03");
    for (int k = 0; k < 96; k++) {
      int x = k % 8, y = k / 8;
      float px = x == 0 ? 0 : x == 7 ? v.getWidth() - 1 : (x + .5f) * v.getWidth() / 8;
      float py = y == 0 ? 0 : y == 11 ? v.getHeight() - 1 : (y + .5f) * v.getHeight() / 12;
      v.onTouchEvent(MotionEvent.obtain(0, 0, MotionEvent.ACTION_DOWN, px, py, 0));
      if (k < 95) assertEquals(k + 1, m.metrics.optInt("visited"));
    }
    assertFalse(m.immersive);
    assertEquals("PASS", m.results().optJSONObject(0).optString("status"));
  }

  @Test
  public void interrupt() {
    for (String id : new String[] {"DSP-01", "DSP-02", "DSP-03", "DSP-04"}) {
      View v = start(id);
      if (id.equals("DSP-03")) {
        v.onTouchEvent(MotionEvent.obtain(0, 0, MotionEvent.ACTION_DOWN, 90, 90, 0));
        idle(1100);
      } else m.onBackPressed();
      assertTrue(org.robolectric.shadows.ShadowAlertDialog.getLatestAlertDialog().isShowing());
      m.pause();
      idle(500);
      assertFalse(m.immersive);
      assertEquals(0, m.results().length());
      assertFalse(v.isAttachedToWindow());
    }
  }

  @After
  public void stop() {
    controller.pause().stop().destroy();
  }

  @Test
  public void multitouch() {
    View v = start("DSP-04");
    controller.windowFocusChanged(true);
    assertTrue("Multitouch requires a focused test window", v.hasWindowFocus());
    MotionEvent.PointerProperties[] fingers = new MotionEvent.PointerProperties[2];
    MotionEvent.PointerCoords[] pts = new MotionEvent.PointerCoords[2];
    for (int i = 0; i < 2; i++) {
      fingers[i] = new MotionEvent.PointerProperties();
      fingers[i].id = i;
      fingers[i].toolType = MotionEvent.TOOL_TYPE_FINGER;
      pts[i] = new MotionEvent.PointerCoords();
      pts[i].x = 250 + 200 * i;
      pts[i].y = 500;
    }
    for (int act : new int[] {261, 262, 261}) {
      MotionEvent event =
          MotionEvent.obtain(
              0, 0, act, 2, fingers, pts, 0, 0, 1f, 1f, 0, 0, InputDevice.SOURCE_TOUCHSCREEN, 0);
      v.onTouchEvent(event);
      event.recycle();
      idle(300);
      assertTrue(m.immersive);
    }
    idle(250);
    assertFalse(m.immersive);
    assertEquals("PASS", m.results().optJSONObject(0).optString("status"));
  }
}
