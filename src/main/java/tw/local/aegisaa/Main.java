package tw.local.aegisaa;
import android.widget.*;
import android.os.*;
public class Main extends android.app.Activity {
 Handler h=new Handler(Looper.getMainLooper());
 TextView status;ImageView image;
 Runnable tick=new Runnable(){public void run(){
 image.setImageBitmap(Reader.current(false));
 status.setText(Reader.instance==null?"請開啟神盾助手的無障礙服務":Reader.status);
 h.postDelayed(this,600);
 }};
 void toggle(LinearLayout box,String label,String name,boolean initial){
 Switch sw=new Switch(this);sw.setText(label);sw.setMinHeight(132);
 sw.setChecked(getSharedPreferences("prefs",0).getBoolean(name,initial));
 sw.setOnCheckedChangeListener((v,c)->getSharedPreferences("prefs",0).edit().putBoolean(name,c).apply());box.addView(sw);
 }
 public void onCreate(Bundle b){
 super.onCreate(b);LinearLayout box=new LinearLayout(this);box.setOrientation(1);box.setPadding(48,120,48,70);
 status=new TextView(this);status.setTextSize(22);box.addView(status);
 image=new ImageView(this);image.setAdjustViewBounds(true);box.addView(image,-1,-2);
 toggle(box,"連車時啟動 Root 虛擬螢幕","auto",true);
 toggle(box,"右側卡片只放大中央儀表","zoom",false);
 TextView t=new TextView(this);t.setTextSize(17);
 t.setText("車機可見範圍穩定 1.2 秒後，神盾會按新比例重繪。放大會裁去兩側的提醒。\n\n助手只顯示畫面，無法從車機操作神盾。媒體卡可能快取舊圖或被音樂取代。請以道路標誌、車上儀表和神盾語音為準。\n\n斷線後神盾會移回手機，請自行關閉。無障礙服務只用來維持連線監聽，不讀取視窗文字。");
 box.addView(t);ScrollView scroll=new ScrollView(this);scroll.addView(box);setContentView(scroll);
 }
 protected void onResume(){super.onResume();h.post(tick);}
 protected void onPause(){h.removeCallbacks(tick);super.onPause();}
}


