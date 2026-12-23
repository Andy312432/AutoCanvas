package io.github.andy312432.autocanvas;

import android.accessibilityservice.AccessibilityService;
import android.content.*;
import android.graphics.*;
import android.os.*;
import android.view.accessibility.AccessibilityEvent;
import androidx.car.app.connection.CarConnection;
import java.io.*;

public class Reader extends AccessibilityService {
  static Reader instance;
  static boolean connected;
  static String status = "等待 Android Auto";
  static Bitmap full, small;
  static long stamp, serial;
  static final java.util.Set<Runnable> panels = new java.util.concurrent.CopyOnWriteArraySet<>();
  static final Handler h = new Handler(Looper.getMainLooper());
  static volatile boolean running;
  static volatile long retry;
  volatile boolean want;
  static volatile DataOutputStream commands;
  static volatile int epoch;
  static final java.util.concurrent.ExecutorService queue =
      java.util.concurrent.Executors.newSingleThreadExecutor();

  static void gesture(int type, float a, float b, float factor) {
    Reader app = instance;
    DataOutputStream stream = commands;
    if (stream == null || app == null || !app.want || !Apps.touch(app) || current(false) == null)
      return;
    int version = epoch;
    long time = SystemClock.elapsedRealtime();
    queue.execute(
        () -> {
          if (!app.want || commands != stream || version != epoch || !Apps.touch(app)) return;
          try {
            stream.writeInt(type);
            stream.writeLong(time);
            stream.writeInt(version);
            stream.writeFloat(a);
            stream.writeFloat(b);
            stream.writeFloat(factor);
            stream.flush();
          } catch (IOException ignored) {
          }
        });
  }

  void changed() {
    stopLink();
    if (connected) status = "正在切換應用程式";
  }

  androidx.lifecycle.LiveData<Integer> state;
  final androidx.lifecycle.Observer<Integer> observer = v -> link(v != null && v == 2);

  void link(boolean yes) {
    connected = yes;
    h.removeCallbacks(tick);
    if (yes) h.post(tick);
    else {
      stopLink();
      if (Viewport.owner == null) Viewport.chosen = Viewport.INITIAL;
    }
  }

  void stopLink() {
    want = false;
    commands = null;
    deleteFile("aa.live");
    retry = 0;
    clear(connected ? "投影已暫停" : "等待 Android Auto");
  }

  void clear(String text) {
    status = text;
    stamp = 0;
    full = small = null;
    Art.clear();
    serial++;
    Widget.paint(this);
    for (Runnable panel : panels) panel.run();
  }

  static Bitmap current(boolean card) {
    if (!connected || SystemClock.elapsedRealtime() - stamp > 5000) return null;
    return card ? small : full;
  }

  final Runnable tick =
      new Runnable() {
        public void run() {
          if (!connected || instance != Reader.this) return;
          boolean enabled = getSharedPreferences("prefs", 0).getBoolean("auto", true);
          if (enabled) {
            if (!want && running) {
              h.postDelayed(this, 400);
              return;
            }
            want = true;
            try (FileOutputStream out = openFileOutput("aa.live", 0)) {
              out.write(1);
            } catch (IOException ignored) {
            }
            if (full != null && current(false) == null) clear("等待新畫面");
            if (!running && SystemClock.elapsedRealtime() >= retry) startRoot();
          } else if (want || !"投影已暫停".equals(status)) stopLink();
          h.postDelayed(this, 1500);
        }
      };

  void startRoot() {
    Viewport.write(this);
    String path = getApplicationInfo().sourceDir;
    if (!path.matches("/[a-zA-Z0-9_./=~+-]+")) return;
    String key = Apps.selected(this);
    if (!Apps.available(this).containsKey(key)) {
      status = "請先選擇要投影的應用程式";
      retry = SystemClock.elapsedRealtime() + 5000;
      return;
    }
    running = true;
    status = "正在啟動 " + Apps.title(this);
    retry = SystemClock.elapsedRealtime() + 30000;
    new Thread(
            () -> {
              try {
                java.lang.Process child =
                    new ProcessBuilder(
                            "su",
                            "-c",
                            "CLASSPATH="
                                + path
                                + " /system/bin/app_process /"
                                + " io.github.andy312432.autocanvas.Projector")
                        .redirectError(ProcessBuilder.Redirect.to(new File("/dev/null")))
                        .start();
                DataOutputStream stream = new DataOutputStream(child.getOutputStream());
                stream.writeUTF(key);
                stream.flush();
                commands = stream;
                try (DataInputStream in =
                    new DataInputStream(new BufferedInputStream(child.getInputStream()))) {
                  while (in.readInt() == 0x41414738) {
                    int version = in.readInt();
                    int size = in.readInt();
                    if (size == 0) {
                      h.post(
                          () -> {
                            if (want && commands == stream && epoch == version && full != null)
                              stamp = SystemClock.elapsedRealtime();
                          });
                      continue;
                    }
                    if (size < 32 || size > 5000000) break;
                    byte[] jpeg = new byte[size];
                    in.readFully(jpeg);
                    if (!want) continue;
                    Bitmap image = BitmapFactory.decodeByteArray(jpeg, 0, size);
                    if (image == null || !Viewport.valid(image.getWidth(), image.getHeight()))
                      continue;
                    long ts = SystemClock.elapsedRealtime();
                    h.post(
                        () -> {
                          if (commands == stream && want) {
                            epoch = version;
                            publish(image, ts);
                          }
                        });
                  }
                } catch (EOFException done) {
                }
                child.waitFor();
              } catch (Exception ignored) {
              } finally {
                h.post(
                    () -> {
                      commands = null;
                      running = false;
                      if (want && instance == this) clear("投影中斷，請確認 Root 權限");
                    });
              }
            },
            "CanvasFrames")
        .start();
  }

  long cardAt;

  void publish(Bitmap image, long ts) {
    if (!want || instance != this || !connected || SystemClock.elapsedRealtime() - ts > 2500)
      return;
    full = image;
    stamp = ts;
    status = Apps.title(this);
    for (Runnable panel : panels) panel.run();
    if (!Apps.shared(this)) {
      if (small != null) {
        small = null;
        Art.clear();
        serial++;
        Widget.paint(this);
      }
      return;
    }
    if (small != null && ts - cardAt < 900) return;
    cardAt = ts;
    boolean zoom = getSharedPreferences("prefs", 0).getBoolean("zoom", false);
    int w = image.getWidth(), height = image.getHeight(), side = Math.min(w, height);
    Bitmap src =
        zoom ? Bitmap.createBitmap(image, (w - side) / 2, (height - side) / 2, side, side) : image;
    float k = Math.min(1f, 512f / Math.max(w, height));
    small =
        Bitmap.createScaledBitmap(
            src, zoom ? 320 : Math.round(w * k), zoom ? 320 : Math.round(height * k), true);
    Art.update(small);
    serial++;
    Widget.paint(this);
  }

  public void onServiceConnected() {
    instance = this;
    state = new CarConnection(this).getType();
    state.observeForever(observer);
  }

  public void onDestroy() {
    if (state != null) state.removeObserver(observer);
    h.removeCallbacks(tick);
    connected = false;
    stopLink();
    instance = null;
    super.onDestroy();
  }

  public void onInterrupt() {}

  public void onAccessibilityEvent(AccessibilityEvent event) {}
}
