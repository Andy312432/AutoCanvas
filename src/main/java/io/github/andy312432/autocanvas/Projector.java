package io.github.andy312432.autocanvas;

import android.app.ActivityManager;
import android.content.*;
import android.graphics.*;
import android.hardware.display.*;
import android.media.*;
import android.os.*;
import java.io.*;
import java.util.*;

public class Projector {
  static String PKG, component;
  static volatile int epoch = 1;
  static volatile boolean ending;
  static final File live = new File("/data/user/0/tw.local.aegisaa/files/aa.live");

  static boolean requested() {
    long age = System.currentTimeMillis() - live.lastModified();
    return !ending && age >= 0 && age < 16000;
  }

  static void move(int display) throws Exception {
    ProcessBuilder p =
        new ProcessBuilder(
            "/system/bin/am",
            "start",
            "--display",
            "" + display,
            "-a",
            "android.intent.action.MAIN",
            "-c",
            "android.intent.category.LAUNCHER",
            "-n",
            component);
    p.redirectOutput(new File("/dev/null")).redirectError(new File("/dev/null")).start().waitFor();
  }

  static boolean target(Context c, int display) {
    try {
      for (ActivityManager.RunningTaskInfo task :
          c.getSystemService(ActivityManager.class).getRunningTasks(80)) {
        if (task.getClass().getField("displayId").getInt(task) != display) continue;
        return task.topActivity != null && PKG.equals(task.topActivity.getPackageName());
      }
    } catch (Exception ex) {
      android.util.Log.w("FrameCheck", "task", ex);
    }
    return false;
  }

  static final File sizeFile = new File(live.getParentFile(), "aa.size");
  static volatile Viewport.Size size = Viewport.INITIAL;
  static final int DENSITY = 180;
  // Android 14+ platform flags. Private display with touch, isolated focus and no phone mirroring.
  static final int FLAGS =
      DisplayManager.VIRTUAL_DISPLAY_FLAG_OWN_CONTENT_ONLY
          | (1 << 6) // SUPPORTS_TOUCH
          | (1 << 10) // TRUSTED
          | (1 << 11) // OWN_DISPLAY_GROUP
          | (1 << 12) // ALWAYS_UNLOCKED
          | (1 << 14) // OWN_FOCUS
          | (1 << 16); // STEAL_TOP_FOCUS_DISABLED

  static ImageReader reader(Context c, Handler h, Viewport.Size s) {
    ImageReader r = ImageReader.newInstance(s.w, s.h, PixelFormat.RGBA_8888, 3);
    // Keep the last frame of a short interaction even if the app then goes idle.
    Runnable drain =
        new Runnable() {
          public void run() {
            if (r != sink) return;
            long wait = 75 - (SystemClock.elapsedRealtime() - last);
            if (busy || wait > 0) {
              h.postDelayed(this, Math.max(12, wait));
              return;
            }
            capture(r, c);
          }
        };
    r.setOnImageAvailableListener(
        a -> {
          if (a == sink && !h.hasCallbacks(drain)) drain.run();
        },
        h);
    return r;
  }

  static synchronized void resize(Context shell, Handler h, Viewport.Size next) {
    boolean resume = ready;
    ready = false;
    epoch++;
    ImageReader prev = sink, newReader = null;
    try {
      newReader = reader(shell, h, next);
      active.resize(next.w, next.h, DENSITY);
      active.setSurface(newReader.getSurface());
      size = next;
      sink = newReader;
      h.post(prev::close);
      android.util.Log.i("AutoCanvas", "Resized display " + id + " to " + next);
    } catch (RuntimeException e) {
      if (newReader != null) newReader.close();
      active.resize(size.w, size.h, DENSITY);
      android.util.Log.w("AutoCanvas", "Resize failed", e);
    } finally {
      ready = resume;
    }
  }

  static volatile long last;
  static volatile boolean ready;
  static volatile int id;
  static volatile boolean busy;
  static final DataOutputStream out = new DataOutputStream(new BufferedOutputStream(System.out));

  static void capture(ImageReader reader, Context c) {
    try (Image im = reader.acquireLatestImage()) {
      if (im == null || !ready || busy || SystemClock.elapsedRealtime() - last < 75) return;
      if (!target(c, id)) return;
      last = SystemClock.elapsedRealtime();
      Image.Plane plane = im.getPlanes()[0];
      int W = im.getWidth(), H = im.getHeight(), stride = plane.getRowStride() / 4;
      if (W != size.w || H != size.h || plane.getPixelStride() != 4 || reader != sink) return;
      Bitmap buf = Bitmap.createBitmap(stride, H, Bitmap.Config.ARGB_8888);
      java.nio.ByteBuffer pixels = plane.getBuffer();
      if (pixels.remaining() < buf.getByteCount()) {
        java.nio.ByteBuffer padded = java.nio.ByteBuffer.allocate(buf.getByteCount());
        padded.put(pixels);
        padded.rewind();
        pixels = padded;
      }
      buf.copyPixelsFromBuffer(pixels);
      Bitmap frame = stride == W ? buf : Bitmap.createBitmap(buf, 0, 0, W, H);
      if (frame != buf) buf.recycle();
      int frameEpoch = epoch;
      busy = true;
      new Thread(
              () -> {
                try {
                  ByteArrayOutputStream bytes = new ByteArrayOutputStream();
                  frame.compress(Bitmap.CompressFormat.JPEG, 82, bytes);
                  if (ready && reader == sink && target(c, id)) {
                    synchronized (out) {
                      out.writeInt(0x41414738);
                      out.writeInt(frameEpoch);
                      out.writeInt(bytes.size());
                      bytes.writeTo(out);
                      out.flush();
                    }
                  }
                } catch (IOException ignored) {
                  ending = true;
                } finally {
                  frame.recycle();
                  busy = false;
                }
              },
              "Frame")
          .start();
    } catch (Exception e) {
      android.util.Log.e("FrameCheck", "capture", e);
    }
  }

  static volatile VirtualDisplay active;
  static volatile ImageReader sink;

  static void create(Context shell, Handler h) {
    ImageReader r = reader(shell, h, size);
    VirtualDisplay d =
        shell
            .getSystemService(DisplayManager.class)
            .createVirtualDisplay("AutoCanvas", size.w, size.h, DENSITY, r.getSurface(), FLAGS);
    id = d.getDisplay().getDisplayId();
    sink = r;
    active = d;
  }

  static void swap(Context shell, Handler h) throws Exception {
    ready = false;
    epoch++;
    VirtualDisplay old = active;
    ImageReader prev = sink;
    try {
      create(shell, h);
      Thread.sleep(450);
      if (requested()) {
        ready = true;
        move(id);
        Thread.sleep(800);
      }
    } finally {
      if (active != old) {
        if (target(shell, id)) {
          old.release();
          prev.close();
        } else {
          active.release();
          sink.close();
          active = old;
          sink = prev;
          id = old.getDisplay().getDisplayId();
        }
      }
      ready = true;
    }
  }

  public static void main(String[] args) throws Exception {
    if (!requested()) return;
    Looper.prepareMainLooper();
    Class<?> at = Class.forName("android.app.ActivityThread");
    Object t = at.getMethod("systemMain").invoke(null);
    Context ctx = (Context) at.getMethod("getSystemContext").invoke(t);
    Context shell = ctx.createPackageContext("com.android.shell", 0);
    DataInputStream input = new DataInputStream(new BufferedInputStream(System.in));
    component = input.readUTF();
    ComponentName chosen = ComponentName.unflattenFromString(component);
    if (chosen == null || component.length() > 600) return;
    PKG = chosen.getPackageName();
    if (!PKG.matches("[a-zA-Z][a-zA-Z0-9_.]*") || !chosen.getClassName().matches("[a-zA-Z0-9_.$]+"))
      return;
    // Resolve on the privileged side too. Only ordinary exported launcher activities are eligible.
    Intent launcher =
        new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER).setPackage(PKG);
    boolean allowed = false;
    for (android.content.pm.ResolveInfo result :
        shell.getPackageManager().queryIntentActivities(launcher, 0)) {
      android.content.pm.ActivityInfo ai = result.activityInfo;
      if (ai.exported
          && ai.permission == null
          && ai.name.equals(chosen.getClassName())
          && ai.packageName.equals(PKG)) allowed = true;
    }
    if (!allowed) return;
    Handler h = new Handler(Looper.getMainLooper());
    new Thread(() -> Touch.listen(shell, input), "DisplayInput").start();
    size = Viewport.read(sizeFile, Viewport.INITIAL);
    create(shell, h);
    PowerManager.WakeLock lock =
        shell
            .getSystemService(PowerManager.class)
            .newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "AutoCanvas:Virtual");
    lock.setReferenceCounted(false);
    new Thread(
            () -> {
              boolean moved = false;
              try {
                Thread.sleep(500);
                lock.acquire(90000);
                Thread.sleep(600);
                if (requested()) {
                  ready = true;
                  move(id);
                  moved = true;
                  Thread.sleep(950);
                  long retryAt = SystemClock.elapsedRealtime() + 7500;
                  long lastRescue = 0, missingSince = 0;
                  int rescues = 0;
                  boolean checkSleep = false;
                  boolean wasOn = active.getDisplay().getState() == android.view.Display.STATE_ON;
                  for (int tick = 0; requested(); tick++) {
                    if (tick % 80 == 0) lock.acquire(90000);
                    long now = SystemClock.elapsedRealtime();
                    Viewport.Size next = Viewport.read(sizeFile, size);
                    if (!size.matches(next)) {
                      resize(shell, h, next);
                      Thread.sleep(850);
                      if (PKG.equals("tw.com.ainvest.outpack")
                          && requested()
                          && !target(shell, id)) {
                        android.util.Log.i("AutoCanvas", "Restoring app after resize");
                        move(id);
                      }
                      now = SystemClock.elapsedRealtime();
                      missingSince = 0;
                      retryAt = now + 4500;
                    }

                    // A static app can go minutes without posting a new buffer. Refresh its
                    // liveness, not its task.
                    if (now - last > 900
                        && ready
                        && last > 0
                        && target(shell, id)
                        && (!PKG.equals("tw.com.ainvest.outpack") || now - last < 2500)) {
                      synchronized (out) {
                        out.writeInt(0x41414738);
                        out.writeInt(epoch);
                        out.writeInt(0);
                        out.flush();
                      }
                    }
                    if (now - last > 3500) {
                      boolean present = target(shell, id);
                      if (present) missingSince = 0;
                      else if (missingSince == 0) missingSince = now;
                      if (PKG.equals("tw.com.ainvest.outpack")
                          && !present
                          && now - missingSince >= 1500
                          && rescues < 2
                          && now - lastRescue >= 10000) {
                        rescues++;
                        android.util.Log.i("AutoCanvas", "Source missing, starting app again");
                        move(id);
                        lastRescue = now;
                        missingSince = 0;
                        retryAt = now + 7000;
                      }
                    } else {
                      missingSince = 0;
                      if (now - lastRescue > 12000) rescues = 0;
                    }
                    boolean on = active.getDisplay().getState() == android.view.Display.STATE_ON;
                    if (on != wasOn) {
                      checkSleep = !on;
                      retryAt = now + 1600;
                      wasOn = on;
                    }
                    // A screen-off transition can stop the app's drawing even though its task
                    // remains visible.
                    if ((checkSleep || PKG.equals("tw.com.ainvest.outpack"))
                        && now >= retryAt
                        && now - last >= 2400
                        && target(shell, id)) {
                      checkSleep = false;
                      swap(shell, h);
                      retryAt = SystemClock.elapsedRealtime() + 20000;
                      wasOn = active.getDisplay().getState() == android.view.Display.STATE_ON;
                    }
                    Thread.sleep(500);
                  }
                }
              } catch (Exception e) {
                e.printStackTrace();
              } finally {
                ready = false;
                try {
                  if (moved && target(shell, id)) {
                    move(0);
                    Thread.sleep(2600);
                  }
                } catch (Exception e) {
                  e.printStackTrace();
                }
                h.post(
                    () -> {
                      if (lock.isHeld()) lock.release();
                      active.release();
                      sink.close();
                      System.exit(0);
                    });
              }
            })
        .start();
    Looper.loop();
  }
}
