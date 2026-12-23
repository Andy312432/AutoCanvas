package io.github.andy312432.autocanvas;

import android.content.*;
import android.content.pm.*;
import java.util.*;

final class Apps {
  static SharedPreferences prefs(Context c) {
    return c.getSharedPreferences("prefs", 0);
  }

  static String selected(Context c) {
    return prefs(c)
        .getString("selected", "tw.com.ainvest.outpack/tw.com.ainvest.outpack.ui.MainActivity");
  }

  static String title(Context c) {
    return prefs(c).getString("appTitle", "神盾測速照相");
  }

  static boolean shared(Context c) {
    return prefs(c)
        .getBoolean("card:" + selected(c), selected(c).startsWith("tw.com.ainvest.outpack/"));
  }

  static boolean touch(Context c) {
    return prefs(c).getBoolean("touch:" + selected(c), false);
  }

  static Map<String, String> available(Context c) {
    PackageManager pm = c.getPackageManager();
    Intent i = new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER);
    List<ResolveInfo> entries = new ArrayList<>(pm.queryIntentActivities(i, 0));
    entries.sort(new ResolveInfo.DisplayNameComparator(pm));
    Map<String, String> result = new LinkedHashMap<>();
    for (ResolveInfo r : entries) {
      ActivityInfo a = r.activityInfo;
      if (!a.exported
          || !a.enabled
          || a.packageName.equals(c.getPackageName())
          || a.permission != null) continue;
      result.put(
          new ComponentName(a.packageName, a.name).flattenToString(), r.loadLabel(pm).toString());
    }
    return result;
  }

  static void select(Context c, String key, String title) {
    if (!available(c).containsKey(key)) return;
    prefs(c).edit().putString("selected", key).putString("appTitle", title).apply();
    if (Reader.instance != null) Reader.instance.changed();
  }
}
