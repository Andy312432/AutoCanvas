package io.github.andy312432.autocanvas;

import android.graphics.*;
import android.os.*;
import android.view.Surface;
import androidx.car.app.*;
import androidx.car.app.model.*;
import androidx.car.app.navigation.model.NavigationTemplate;
import androidx.car.app.validation.HostValidator;
import java.util.*;

public class Car extends CarAppService {
  public HostValidator createHostValidator() {
    return new HostValidator.Builder(this)
        .addAllowedHosts(androidx.car.app.R.array.hosts_allowlist_sample)
        .build();
  }

  public Session onCreateSession() {
    return new Session() {
      public Screen onCreateScreen(android.content.Intent i) {
        Panel panel = new Panel();
        getCarContext().getCarService(AppManager.class).setSurfaceCallback(panel);
        getLifecycle()
            .addObserver(
                new androidx.lifecycle.DefaultLifecycleObserver() {
                  public void onDestroy(androidx.lifecycle.LifecycleOwner owner) {
                    panel.release();
                  }
                });
        return new Screen(getCarContext()) {
          public Template onGetTemplate() {
            Action back =
                new Action.Builder()
                    .setTitle("上一步")
                    .setOnClickListener(
                        ParkedOnlyOnClickListener.create(
                            () -> Reader.gesture(Mapping.BACK, 0, 0, 1)))
                    .build();
            Action apps =
                new Action.Builder()
                    .setTitle("常用")
                    .setOnClickListener(
                        ParkedOnlyOnClickListener.create(
                            () -> getScreenManager().push(new Favorites(getCarContext()))))
                    .build();
            Action exit =
                new Action.Builder()
                    .setTitle("離開")
                    .setOnClickListener(() -> getCarContext().finishCarApp())
                    .build();
            return new NavigationTemplate.Builder()
                .setMapActionStrip(new ActionStrip.Builder().addAction(Action.PAN).build())
                .setActionStrip(
                    new ActionStrip.Builder()
                        .addAction(apps)
                        .addAction(back)
                        .addAction(exit)
                        .build())
                .build();
          }
        };
      }
    };
  }

  static final class Favorites extends Screen {
    Favorites(CarContext c) {
      super(c);
    }

    public Template onGetTemplate() {
      ItemList.Builder list = new ItemList.Builder().setNoItemsMessage("請先在手機將應用程式加入常用");
      Set<String> pins = Apps.prefs(getCarContext()).getStringSet("pins", Collections.emptySet());
      for (Map.Entry<String, String> entry : Apps.available(getCarContext()).entrySet()) {
        if (!pins.contains(entry.getKey())) continue;
        list.addItem(
            new Row.Builder()
                .setTitle(entry.getValue())
                .setOnClickListener(
                    ParkedOnlyOnClickListener.create(
                        () -> {
                          Apps.select(getCarContext(), entry.getKey(), entry.getValue());
                          getScreenManager().pop();
                        }))
                .build());
      }
      return new ListTemplate.Builder()
          .setTitle("常用應用程式")
          .setHeaderAction(Action.BACK)
          .setSingleList(list.build())
          .build();
    }
  }

  static class Panel implements SurfaceCallback, Runnable {
    Surface out;
    int w, h;
    final Rect visible = new Rect(), stable = new Rect();
    Mapping map;
    final Handler handler = new Handler(Looper.getMainLooper());
    float dx, dy, zoom = 1, fx, fy;

    public void onSurfaceAvailable(SurfaceContainer c) {
      if (out != null && out != c.getSurface()) out.release();
      out = c.getSurface();
      w = c.getWidth();
      h = c.getHeight();
      Reader.panels.add(this);
      Viewport.attach(this);
      changed();
      run();
    }

    public void onVisibleAreaChanged(Rect r) {
      visible.set(r);
      changed();
      run();
    }

    public void onStableAreaChanged(Rect r) {
      stable.set(r);
      changed();
      run();
    }

    Rect area(int width, int height) {
      Rect region = new Rect(0, 0, width, height);
      Rect host = visible.isEmpty() ? stable : visible;
      if (!host.isEmpty() && !region.intersect(host)) region.setEmpty();
      return region;
    }

    void changed() {
      handler.removeCallbacksAndMessages(null);
      map = null;
      dx = dy = 0;
      zoom = 1;
      Rect r = area(w, h);
      if (!r.isEmpty()) Viewport.offer(this, r);
    }

    void release() {
      handler.removeCallbacksAndMessages(null);
      map = null;
      Reader.panels.remove(this);
      Viewport.detach(this);
      if (out != null) out.release();
      out = null;
      visible.setEmpty();
      stable.setEmpty();
    }

    public void onSurfaceDestroyed(SurfaceContainer c) {
      release();
    }

    boolean usable() {
      Bitmap frame = Reader.current(false);
      return Viewport.owner == this
          && map != null
          && frame != null
          && frame.getWidth() == map.width
          && frame.getHeight() == map.height
          && Viewport.pending == null
          && Viewport.chosen.w == map.width
          && Viewport.chosen.h == map.height;
    }

    public void onClick(float x, float y) {
      if (usable() && map.contains(x, y)) Reader.gesture(Mapping.TAP, map.x(x), map.y(y), 1);
    }

    // AA reports deltas without a finger-down position. Coalesce them into a centred swipe.
    final Runnable swipe =
        () -> {
          if (usable() && Math.hypot(dx, dy) > 3)
            Reader.gesture(
                Mapping.SWIPE,
                Math.max(-map.width, Math.min(map.width, dx)),
                Math.max(-map.height, Math.min(map.height, dy)),
                1);
          dx = dy = 0;
        };

    public void onScroll(float x, float y) {
      if (!usable()) return;
      dx -= x / map.scale;
      dy -= y / map.scale;
      handler.removeCallbacks(swipe);
      handler.postDelayed(swipe, 90);
    }

    public void onFling(float vx, float vy) {
      if (!usable()) return;
      handler.removeCallbacks(swipe);
      dx += vx * .11f / map.scale;
      dy += vy * .11f / map.scale;
      swipe.run();
    }

    final Runnable pinch =
        () -> {
          if (usable()) Reader.gesture(Mapping.ZOOM, fx, fy, Math.max(.5f, Math.min(2f, zoom)));
          zoom = 1;
        };

    public void onScale(float x, float y, float factor) {
      if (!usable() || factor <= 0 || !Float.isFinite(factor)) return;
      if (x < 0 || y < 0) {
        fx = map.width / 2f;
        fy = map.height / 2f;
      } else if (map.contains(x, y)) {
        fx = map.x(x);
        fy = map.y(y);
      } else return;
      zoom *= factor;
      handler.removeCallbacks(pinch);
      handler.postDelayed(pinch, 90);
    }

    public void run() {
      if (out == null || !out.isValid()) return;
      try {
        Canvas canvas = out.lockCanvas(null);
        try {
          canvas.drawColor(Color.BLACK);
          Rect b = area(canvas.getWidth(), canvas.getHeight());
          if (b.isEmpty()) {
            map = null;
            return;
          }
          Paint p = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
          Bitmap frame = Reader.current(false);
          if (frame == null) {
            map = null;
            p.setColor(Color.WHITE);
            p.setTextAlign(Paint.Align.CENTER);
            p.setTextSize(Math.max(16, Math.min(b.width() / 15, b.height() / 20)));
            canvas.drawText(Reader.status, b.exactCenterX(), b.exactCenterY(), p);
            return;
          }
          map =
              new Mapping(
                  b.left, b.top, b.width(), b.height(), frame.getWidth(), frame.getHeight());
          canvas.drawBitmap(frame, null, new RectF(map.left, map.top, map.right, map.bottom), p);
        } finally {
          out.unlockCanvasAndPost(canvas);
        }
      } catch (RuntimeException e) {
        map = null;
        android.util.Log.w("AutoCanvas", "Surface changed");
      }
    }
  }
}
