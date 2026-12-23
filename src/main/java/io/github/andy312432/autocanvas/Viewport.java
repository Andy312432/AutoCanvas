package io.github.andy312432.autocanvas;

import android.graphics.Rect;
import android.util.Log;
import java.io.*;

/** Only the most recently attached AA surface owns the active virtual display. */
final class Viewport {
  static final int SETTLE_MS = 1200;
  static final int MAX = 1920;
  static final int MIN = 240;
  static final int MAGIC = 0x41415337;

  static final class Size {
    final int w, h;

    Size(int w, int h) {
      this.w = w;
      this.h = h;
    }

    boolean matches(Size other) {
      return other != null && w == other.w && h == other.h;
    }

    public String toString() {
      return w + "x" + h;
    }
  }

  static boolean valid(int w, int h) {
    return w >= MIN && h >= MIN && w <= MAX && h <= MAX && (long) w * h <= 2073600;
  }

  static Size fit(int w, int h) {
    if (w < 1 || h < 1) return null;
    double scale = Math.min(MAX / (double) Math.max(w, h), Math.sqrt(2073600.0 / w / h));
    scale = Math.min(scale, Math.max(1.0, MIN / (double) Math.min(w, h)));
    int x = (int) Math.floor(w * scale), y = (int) Math.floor(h * scale);
    return valid(x, y) ? new Size(x, y) : null;
  }

  static final Size INITIAL = new Size(960, 540);
  static Size chosen = INITIAL, pending;
  static Car.Panel owner;
  static final Runnable commit =
      () -> {
        if (owner == null || pending == null) return;
        chosen = pending;
        pending = null;
        Log.i("AutoCanvas", "Settled " + chosen);
        if (Reader.instance != null && Reader.instance.want) write(Reader.instance);
      };

  static void attach(Car.Panel panel) {
    Reader.h.removeCallbacks(commit);
    pending = null;
    owner = panel;
  }

  static void detach(Car.Panel panel) {
    if (owner != panel) return;
    attach(null);
    for (Runnable p : Reader.panels) if (p instanceof Car.Panel) owner = (Car.Panel) p;
    if (owner != null) owner.changed();
  }

  static void offer(Car.Panel panel, Rect area) {
    if (panel != owner) return;
    Size next = fit(area.width(), area.height());
    if (next == null || next.matches(pending)) return;
    Reader.h.removeCallbacks(commit);
    pending = null;
    if (!next.matches(chosen)) {
      pending = next;
      Reader.h.postDelayed(commit, SETTLE_MS);
    }
  }

  // Commit both dimensions together. The root child only accepts two bounded integers.
  static void write(Reader app) {
    File dest = app.getFileStreamPath("aa.size"), tmp = app.getFileStreamPath("aa.size.new");
    try {
      try (DataOutputStream stream = new DataOutputStream(app.openFileOutput("aa.size.new", 0))) {
        stream.writeInt(MAGIC);
        stream.writeInt(chosen.w);
        stream.writeInt(chosen.h);
      }
      if (!tmp.renameTo(dest)) throw new IOException("rename");
    } catch (IOException e) {
      Log.w("AutoCanvas", "Size update failed", e);
    }
  }

  static Size read(File file, Size fallback) {
    try (DataInputStream in = new DataInputStream(new FileInputStream(file))) {
      if (in.readInt() != MAGIC) return fallback;
      int w = in.readInt(), h = in.readInt();
      return valid(w, h) ? new Size(w, h) : fallback;
    } catch (IOException e) {
      return fallback;
    }
  }
}
