package io.github.andy312432.autocanvas;

import android.content.Context;
import android.os.SystemClock;
import android.view.*;
import java.io.*;
import java.lang.reflect.*;

/** Runs only inside the private app_process process. The caller cannot supply a display ID. */
final class Touch {
  final Context context;
  final Object service;
  final Method inject, assign, display;

  Touch(Context c) throws Exception {
    context = c;
    Class<?> api = Class.forName("android.hardware.input.InputManagerGlobal");
    service = api.getMethod("getInstance").invoke(null);
    inject = api.getMethod("injectInputEvent", InputEvent.class, int.class);
    assign = InputEvent.class.getMethod("setDisplayId", int.class);
    display = InputEvent.class.getMethod("getDisplayId");
  }

  static void listen(Context c, DataInputStream in) {
    try {
      Touch driver = new Touch(c);
      while (Projector.requested()) {
        int kind = in.readInt();
        long when = in.readLong();
        int epoch = in.readInt();
        float a = in.readFloat(), b = in.readFloat(), f = in.readFloat();
        long age = SystemClock.elapsedRealtime() - when;
        if (age < 0 || age > 600) continue;
        try {
          driver.play(kind, a, b, f, epoch);
        } catch (Exception e) {
          android.util.Log.w("AutoCanvas", "Gesture cancelled: " + e.getClass().getSimpleName());
        }
      }
    } catch (EOFException ended) {
    } catch (Exception e) {
      android.util.Log.w("AutoCanvas", "Touch unavailable", e);
    }
  }

  int screen, generation;
  long start;

  boolean safe() {
    return screen > 0
        && Projector.id == screen
        && Projector.epoch == generation
        && Projector.ready
        && Projector.requested()
        && Projector.target(context, screen);
  }

  void send(InputEvent event) throws Exception {
    if (!safe()) throw new IOException("Inactive display");
    assign.invoke(event, screen);
    if (((Integer) display.invoke(event)) != screen
        || !Boolean.TRUE.equals(inject.invoke(service, event, 0)))
      throw new IOException("No input route");
  }

  void motion(int action, float x, float y, float radius) throws Exception {
    int n = radius > 0 ? 2 : 1;
    MotionEvent.PointerProperties[] pp = new MotionEvent.PointerProperties[n];
    MotionEvent.PointerCoords[] pc = new MotionEvent.PointerCoords[n];
    for (int i = 0; i < n; i++) {
      pp[i] = new MotionEvent.PointerProperties();
      pp[i].id = i;
      pp[i].toolType = MotionEvent.TOOL_TYPE_FINGER;
      pc[i] = new MotionEvent.PointerCoords();
      pc[i].x = x + (i == 0 ? -radius : radius);
      pc[i].y = y;
      pc[i].pressure = action == MotionEvent.ACTION_UP ? 0 : 1;
      pc[i].size = 0.1f;
    }
    MotionEvent event =
        MotionEvent.obtain(
            start,
            SystemClock.uptimeMillis(),
            action,
            n,
            pp,
            pc,
            0,
            0,
            1,
            1,
            0,
            0,
            InputDevice.SOURCE_TOUCHSCREEN,
            0);
    try {
      send(event);
    } finally {
      event.recycle();
    }
  }

  void play(int type, float x, float y, float factor, int epoch) throws Exception {
    screen = Projector.id;
    generation = epoch;
    Viewport.Size s = Projector.size;
    if (!safe() || !Mapping.valid(type, x, y, factor, s.w, s.h)) return;
    start = SystemClock.uptimeMillis();
    if (type == Mapping.BACK) {
      for (int action : new int[] {KeyEvent.ACTION_DOWN, KeyEvent.ACTION_UP}) {
        send(
            new KeyEvent(
                start,
                SystemClock.uptimeMillis(),
                action,
                KeyEvent.KEYCODE_BACK,
                0,
                0,
                KeyCharacterMap.VIRTUAL_KEYBOARD,
                0,
                0,
                InputDevice.SOURCE_KEYBOARD));
      }
      return;
    }
    if (type == Mapping.ZOOM) {
      float r = Math.min(s.w, s.h) * .12f;
      x = Math.max(r * 2 + 1, Math.min(s.w - 2 * r - 1, x));
      motion(0, x - r, y, 0);
      motion(MotionEvent.ACTION_POINTER_DOWN | (1 << 8), x, y, r);
      for (int i = 1; i <= 6; i++) {
        SystemClock.sleep(12);
        motion(2, x, y, r * (1 + (factor - 1) * i / 6));
      }
      motion(MotionEvent.ACTION_POINTER_UP | (1 << 8), x, y, r * factor);
      motion(1, x - r * factor, y, 0);
      return;
    }
    float dx = 0, dy = 0;
    if (type == Mapping.SWIPE) {
      dx = Math.max(-.85f * s.w, Math.min(.85f * s.w, x));
      dy = Math.max(-.85f * s.h, Math.min(.85f * s.h, y));
      x = (s.w - dx) / 2;
      y = (s.h - dy) / 2;
    }
    motion(0, x, y, 0);
    if (type == Mapping.SWIPE) {
      for (int i = 1; i <= 8; i++) {
        SystemClock.sleep(12);
        motion(2, x + dx * i / 8, y + dy * i / 8, 0);
      }
    } else SystemClock.sleep(40);
    motion(1, x + dx, y + dy, 0);
  }
}
