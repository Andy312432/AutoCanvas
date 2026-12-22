package tw.local.aegisaa;
import android.graphics.*;
import android.view.Surface;
import androidx.car.app.*;
import androidx.car.app.model.*;
import androidx.car.app.navigation.model.NavigationTemplate;
import androidx.car.app.validation.HostValidator;
public class Car extends CarAppService {
 public HostValidator createHostValidator(){return new HostValidator.Builder(this).addAllowedHosts(androidx.car.app.R.array.hosts_allowlist_sample).build();}
 public Session onCreateSession(){return new Session(){
 public Screen onCreateScreen(android.content.Intent i){
 Panel panel=new Panel();
 getCarContext().getCarService(AppManager.class).setSurfaceCallback(panel);
 getLifecycle().addObserver(new androidx.lifecycle.DefaultLifecycleObserver(){
  public void onDestroy(androidx.lifecycle.LifecycleOwner owner){panel.release();}
 });
 return new Screen(getCarContext()){
 public Template onGetTemplate(){
 Action exit=new Action.Builder().setTitle("返回").setOnClickListener(()->getCarContext().finishCarApp()).build();
 
 return new NavigationTemplate.Builder().setActionStrip(new ActionStrip.Builder().addAction(exit).build()).build();
 }
 };
 }
 };}
 static class Panel implements SurfaceCallback,Runnable {
 Surface out; int w,h;
 final Rect visible=new Rect(),stable=new Rect();
 public void onSurfaceAvailable(SurfaceContainer c){
 if(out!=null&&out!=c.getSurface())out.release();
 out=c.getSurface();w=c.getWidth();h=c.getHeight();Reader.panels.add(this);
 Viewport.attach(this);changed();run();
 }
 public void onVisibleAreaChanged(Rect r){visible.set(r);changed();run();}
 public void onStableAreaChanged(Rect r){stable.set(r);changed();run();}
 void changed(){
 Rect area=new Rect(0,0,w,h);
 Rect host=visible.isEmpty()?stable:visible;
 if(!host.isEmpty()&&!area.intersect(host))return;
 if(area.width()>0&&area.height()>0)Viewport.offer(this,area);
 }
 void release(){
 Reader.panels.remove(this);Viewport.detach(this);
 if(out!=null)out.release();out=null;visible.setEmpty();stable.setEmpty();
 }
 public void onSurfaceDestroyed(SurfaceContainer c){release();}
 public void run(){
 if(out==null||!out.isValid())return;
 try{
 Canvas canvas=out.lockCanvas(null);
 try{render(canvas,Reader.current(false),visible.isEmpty()?stable:visible);}finally{out.unlockCanvasAndPost(canvas);}
 }catch(RuntimeException e){android.util.Log.w("AegisSurface","Surface changed");}
 }
 }
 static void render(Canvas canvas,Bitmap frame,Rect area){
 canvas.drawColor(Color.BLACK);
 Rect bounds=new Rect(0,0,canvas.getWidth(),canvas.getHeight());
 if(!area.isEmpty()&&!bounds.intersect(area))return;
 Paint p=new Paint(Paint.ANTI_ALIAS_FLAG|Paint.FILTER_BITMAP_FLAG);
 float cx=bounds.exactCenterX(),cy=bounds.exactCenterY();
 if(frame==null){
 p.setColor(Color.WHITE);p.setTextAlign(Paint.Align.CENTER);p.setTextSize(Math.max(16,Math.min(bounds.width()/14,bounds.height()/20)));
 canvas.drawText(Reader.status,cx,cy,p);return;
 }
 float scale=Math.min(bounds.width()/(float)frame.getWidth(),bounds.height()/(float)frame.getHeight());
 float x=frame.getWidth()*scale/2,y=frame.getHeight()*scale/2;
 canvas.drawBitmap(frame,null,new RectF(cx-x,cy-y,cx+x,cy+y),p);
 }
}

