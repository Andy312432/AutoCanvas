package io.github.andy312432.autocanvas;

import android.app.*;
import android.content.*;
import android.graphics.*;
import android.graphics.drawable.GradientDrawable;
import android.os.*;
import android.text.*;
import android.view.*;
import android.widget.*;
import java.util.*;

public class Main extends Activity {
  static final int BG = 0xff081520,
      CARD = 0xff122736,
      INK = 0xfff2f7ff,
      SUB = 0xffa7becd,
      MINT = 0xff63e4cc;
  final Handler handler = new Handler(Looper.getMainLooper());
  TextView status, selected;
  ImageView preview;
  Switch touch, card;
  Button pin;
  boolean editing;
  String last = "";

  int dp(int n) {
    return Math.round(n * getResources().getDisplayMetrics().density);
  }

  GradientDrawable bg(int color) {
    GradientDrawable b = new GradientDrawable();
    b.setColor(color);
    b.setCornerRadius(dp(16));
    return b;
  }

  LinearLayout group(LinearLayout parent, boolean panel) {
    LinearLayout l = new LinearLayout(this);
    l.setOrientation(LinearLayout.VERTICAL);
    if (panel) {
      l.setBackground(bg(CARD));
      l.setPadding(dp(16), dp(10), dp(16), dp(12));
    }
    if (parent != null) {
      LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(-1, -2);
      p.topMargin = dp(12);
      parent.addView(l, p);
    }
    return l;
  }

  TextView text(LinearLayout parent, String label, int sp, int color) {
    TextView v = new TextView(this);
    v.setText(label);
    v.setTextSize(sp);
    v.setTextColor(color);
    v.setPadding(0, dp(5), 0, dp(5));
    parent.addView(v);
    return v;
  }

  Button button(LinearLayout parent, String label, View.OnClickListener action) {
    Button b = new Button(this);
    b.setAllCaps(false);
    b.setText(label);
    b.setTextColor(BG);
    b.setBackground(bg(MINT));
    b.setOnClickListener(action);
    LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(-1, dp(46));
    p.topMargin = dp(8);
    parent.addView(b, p);
    return b;
  }

  Switch toggle(LinearLayout parent, String label) {
    Switch b = new Switch(this);
    b.setTextColor(INK);
    b.setText(label);
    b.setTextSize(16);
    b.setMinimumHeight(dp(52));
    parent.addView(b);
    return b;
  }

  void refresh() {
    editing = true;
    last = Apps.selected(this);
    selected.setText(Apps.title(this));
    pin.setText(pins().contains(last) ? "從車機常用移除" : "加入車機常用");
    touch.setChecked(Apps.touch(this));
    card.setChecked(Apps.shared(this));
    editing = false;
  }

  Set<String> pins() {
    return new LinkedHashSet<>(Apps.prefs(this).getStringSet("pins", Collections.emptySet()));
  }

  void pick() {
    Map<String, String> apps = Apps.available(this);
    LinearLayout layout = group(null, false);
    layout.setPadding(dp(16), dp(12), dp(16), 0);
    EditText search = new EditText(this);
    search.setHint("搜尋名稱或套件");
    search.setSingleLine();
    layout.addView(search);
    ListView list = new ListView(this);
    layout.addView(list, new LinearLayout.LayoutParams(-1, dp(360)));
    AlertDialog dlg =
        new AlertDialog.Builder(this)
            .setTitle("選擇投影 App")
            .setView(layout)
            .setNegativeButton("取消", null)
            .create();
    ArrayList<String> keys = new ArrayList<>();
    Runnable filter =
        () -> {
          String term = search.getText().toString().toLowerCase(Locale.ROOT);
          keys.clear();
          for (String k : apps.keySet())
            if ((apps.get(k) + " " + k).toLowerCase(Locale.ROOT).contains(term)) keys.add(k);
          list.setAdapter(
              new ArrayAdapter<String>(
                  this, android.R.layout.simple_list_item_2, android.R.id.text1, keys) {
                public View getView(int position, View view, ViewGroup parent) {
                  View item = super.getView(position, view, parent);
                  String k = getItem(position);
                  ((TextView) item.findViewById(android.R.id.text1)).setText(apps.get(k));
                  ((TextView) item.findViewById(android.R.id.text2)).setText(k.split("/")[0]);
                  return item;
                }
              });
        };
    search.addTextChangedListener(
        new TextWatcher() {
          public void beforeTextChanged(CharSequence s, int start, int count, int after) {}

          public void onTextChanged(CharSequence s, int start, int before, int count) {}

          public void afterTextChanged(Editable s) {
            filter.run();
          }
        });
    list.setOnItemClickListener(
        (a, v, i, id) -> {
          String k = keys.get(i);
          Apps.select(this, k, apps.get(k));
          refresh();
          dlg.dismiss();
        });
    filter.run();
    dlg.show();
  }

  public void onCreate(Bundle b) {
    super.onCreate(b);
    getWindow().setStatusBarColor(BG);
    getWindow().setNavigationBarColor(BG);
    ScrollView scroll = new ScrollView(this);
    scroll.setBackgroundColor(BG);
    scroll.setFitsSystemWindows(true);
    LinearLayout root = group(null, false);
    root.setPadding(dp(20), dp(28), dp(20), dp(42));
    scroll.addView(root);
    text(root, "AutoCanvas", 30, INK).setTypeface(Typeface.DEFAULT_BOLD);
    status = text(root, "檢查連線…", 15, MINT);
    preview = new ImageView(this);
    preview.setAdjustViewBounds(true);
    preview.setMaxHeight(dp(220));
    root.addView(preview, -1, -2);
    LinearLayout target = group(root, true);
    text(target, "投影應用程式", 13, SUB);
    selected = text(target, "", 22, INK);
    button(target, "選擇其他 App", v -> pick());
    pin =
        button(
            target,
            "",
            v -> {
              Set<String> set = pins();
              if (!set.remove(last)) {
                if (set.size() >= 6) {
                  Toast.makeText(this, "最多 6 個常用 App", Toast.LENGTH_SHORT).show();
                  return;
                }
                set.add(last);
              }
              Apps.prefs(this).edit().putStringSet("pins", set).apply();
              refresh();
            });
    touch = toggle(target, "允許車機觸控");
    card = toggle(target, "分享到媒體封面與小工具");
    touch.setOnCheckedChangeListener(
        (v, c) -> {
          if (!editing) Apps.prefs(this).edit().putBoolean("touch:" + last, c).apply();
        });
    card.setOnCheckedChangeListener(
        (v, c) -> {
          if (!editing) {
            Apps.prefs(this).edit().putBoolean("card:" + last, c).apply();
            if (!c) {
              Reader.small = null;
              Art.clear();
              Reader.serial++;
              Widget.paint(this);
            }
          }
        });
    text(target, "僅限停妥時操作。開啟觸控後，車機可操作此 App，即使手機已鎖定。封面可能被車機快取。請勿選擇含敏感資料的 App。", 14, SUB);
    LinearLayout settings = group(root, true);
    Switch auto = toggle(settings, "連車時啟用虛擬螢幕");
    auto.setChecked(Apps.prefs(this).getBoolean("auto", true));
    auto.setOnCheckedChangeListener(
        (v, c) -> Apps.prefs(this).edit().putBoolean("auto", c).apply());
    Switch zoom = toggle(settings, "小工具放大中央區域");
    zoom.setChecked(Apps.prefs(this).getBoolean("zoom", false));
    zoom.setOnCheckedChangeListener(
        (v, c) -> Apps.prefs(this).edit().putBoolean("zoom", c).apply());
    text(settings, "需授予 Root 和無障礙服務權限。服務只監聽車機連線，未讀取視窗文字。", 14, SUB);
    button(
        settings,
        "無障礙設定",
        v -> startActivity(new Intent(android.provider.Settings.ACTION_ACCESSIBILITY_SETTINGS)));
    refresh();
    setContentView(scroll);
  }

  Runnable poll =
      new Runnable() {
        public void run() {
          if (!last.equals(Apps.selected(Main.this))) refresh();
          status.setText(Reader.instance == null ? "尚未啟用無障礙服務" : Reader.status);
          preview.setImageBitmap(Reader.current(false));
          handler.postDelayed(this, 600);
        }
      };

  protected void onResume() {
    super.onResume();
    handler.post(poll);
  }

  protected void onPause() {
    handler.removeCallbacks(poll);
    super.onPause();
  }
}
