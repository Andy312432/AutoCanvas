package io.github.andy312432.autocanvas;

import android.appwidget.*;
import android.content.*;
import android.widget.RemoteViews;

public class Widget extends AppWidgetProvider {
  static void paint(Context c) {
    AppWidgetManager m = AppWidgetManager.getInstance(c);
    int[] ids = m.getAppWidgetIds(new ComponentName(c, Widget.class));
    if (ids.length == 0) return;
    RemoteViews r = new RemoteViews(c.getPackageName(), R.layout.dial);
    android.graphics.Bitmap b = Reader.current(true);
    r.setImageViewBitmap(R.id.dial, b);
    r.setViewVisibility(R.id.note, b == null ? 0 : 8);
    r.setTextViewText(R.id.note, Reader.status);
    m.updateAppWidget(ids, r);
  }

  public void onUpdate(Context c, AppWidgetManager m, int[] ids) {
    paint(c);
  }
}
