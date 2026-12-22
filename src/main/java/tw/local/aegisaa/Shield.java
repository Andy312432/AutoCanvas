package tw.local.aegisaa;
import android.os.*;
import android.content.*;
import android.hardware.display.*;
import android.media.*;
import android.graphics.*;
import android.app.ActivityManager;
import java.util.*;
import java.io.*;
public class Shield {
 static final String PKG="tw.com.ainvest.outpack";
 static final File live=new File("/data/user/0/tw.local.aegisaa/files/aa.live");
 static boolean requested(){
 long age=System.currentTimeMillis()-live.lastModified();
 return age>=0&&age<16000;
 }
 static void move(int display)throws Exception{
 ProcessBuilder p=new ProcessBuilder("/system/bin/am","start","--display",""+display,"-a","android.intent.action.MAIN","-c","android.intent.category.LAUNCHER","-n",PKG+"/.ui.MainActivity");
 p.redirectOutput(new File("/dev/null")).redirectError(new File("/dev/null")).start().waitFor();
 }
 static boolean target(Context c,int display){
 try{
 for(ActivityManager.RunningTaskInfo task:c.getSystemService(ActivityManager.class).getRunningTasks(80)){
 if(task.getClass().getField("displayId").getInt(task)!=display)continue;
 return task.topActivity!=null&&PKG.equals(task.topActivity.getPackageName())&&task.topActivity.getClassName().equals(PKG+".ui.MainActivity");
 }
 }catch(Exception ex){android.util.Log.w("FrameCheck","task",ex);}
 return false;
 }
 static final File sizeFile=new File(live.getParentFile(),"aa.size");
 static volatile Viewport.Size size=Viewport.INITIAL;
 static int density(Viewport.Size s){return 180;}
 static ImageReader reader(Context c,Handler h,Viewport.Size s){
  ImageReader r=ImageReader.newInstance(s.w,s.h,PixelFormat.RGBA_8888,3);
  r.setOnImageAvailableListener(a->{if(a==sink)capture(a,c);},h);
  return r;
 }
 static synchronized void resize(Context shell,Handler h,Viewport.Size next){
  boolean resume=ready;ready=false;
  ImageReader prev=sink,newReader=null;
  try{
   newReader=reader(shell,h,next);
   active.resize(next.w,next.h,density(next));
   active.setSurface(newReader.getSurface());
   size=next;sink=newReader;h.post(prev::close);
   android.util.Log.i("AegisSurface","Resized display "+id+" to "+next);
  }catch(RuntimeException e){
   if(newReader!=null)newReader.close();
   active.resize(size.w,size.h,density(size));
   android.util.Log.w("AegisSurface","Resize failed",e);
  }finally{ready=resume;}
 }
 static volatile long last;
 static volatile boolean ready;
 static volatile int id;
 static volatile boolean busy;
 static final DataOutputStream out=new DataOutputStream(new BufferedOutputStream(System.out));
 static void capture(ImageReader reader,Context c){
 try(Image im=reader.acquireLatestImage()){
 if(im==null||!ready||busy||SystemClock.elapsedRealtime()-last<300)return;
 if(!target(c,id))return;
 last=SystemClock.elapsedRealtime();
 Image.Plane plane=im.getPlanes()[0];
 int W=im.getWidth(),H=im.getHeight(),stride=plane.getRowStride()/4;
 if(W!=size.w||H!=size.h||plane.getPixelStride()!=4||reader!=sink)return;
 Bitmap buf=Bitmap.createBitmap(stride,H,Bitmap.Config.ARGB_8888);
 java.nio.ByteBuffer pixels=plane.getBuffer();
 if(pixels.remaining()<buf.getByteCount()){
  java.nio.ByteBuffer padded=java.nio.ByteBuffer.allocate(buf.getByteCount());
  padded.put(pixels);padded.rewind();pixels=padded;
 }
 buf.copyPixelsFromBuffer(pixels);
 Bitmap frame=stride==W?buf:Bitmap.createBitmap(buf,0,0,W,H);
 if(frame!=buf)buf.recycle();
 busy=true;
 new Thread(()->{
 try{
 ByteArrayOutputStream bytes=new ByteArrayOutputStream();
 frame.compress(Bitmap.CompressFormat.JPEG,87,bytes);
 if(ready&&reader==sink&&target(c,id)){
 out.writeInt(0x41414735);out.writeInt(bytes.size());bytes.writeTo(out);out.flush();
 }
 }catch(IOException ignored){}finally{frame.recycle();busy=false;}
 },"Frame").start();
 }catch(Exception e){android.util.Log.e("FrameCheck","capture",e);}
 }
static volatile VirtualDisplay active;
 static volatile ImageReader sink;
 static void create(Context shell,Handler h){
 ImageReader r=reader(shell,h,size);
 VirtualDisplay d=shell.getSystemService(DisplayManager.class).createVirtualDisplay("AegisRead",size.w,size.h,density(size),r.getSurface(),8|1024|2048|4096|16384|65536);
 id=d.getDisplay().getDisplayId();sink=r;active=d;
 }
 static void swap(Context shell,Handler h)throws Exception{
 ready=false;
 VirtualDisplay old=active;ImageReader prev=sink;
 try {
  create(shell,h);Thread.sleep(450);
  if(requested()){move(id);Thread.sleep(800);}
 }finally{
  if(active!=old){
   if(target(shell,id)){old.release();prev.close();}
   else{active.release();sink.close();active=old;sink=prev;id=old.getDisplay().getDisplayId();}
  }
  ready=true;
 }
 }
 public static void main(String[] args)throws Exception{
 if(!requested())return;
 Looper.prepareMainLooper();
 Class<?> at=Class.forName("android.app.ActivityThread");
 Object t=at.getMethod("systemMain").invoke(null);
 Context ctx=(Context)at.getMethod("getSystemContext").invoke(t);
 Context shell=ctx.createPackageContext("com.android.shell",0);
 Handler h=new Handler(Looper.getMainLooper());
 size=Viewport.read(sizeFile,Viewport.INITIAL);
 create(shell,h);
 PowerManager.WakeLock lock=shell.getSystemService(PowerManager.class).newWakeLock(PowerManager.PARTIAL_WAKE_LOCK,"Aegis:Virtual");
 lock.setReferenceCounted(false);
 new Thread(()->{
 boolean moved=false;
 try{
 Thread.sleep(500);lock.acquire(90000);Thread.sleep(600);
 if(requested()){
 move(id);moved=true;Thread.sleep(950);ready=true;
 long retryAt=SystemClock.elapsedRealtime()+7500;
 long lastRescue=0,missingSince=0;
 int rescues=0;
 boolean wasOn=active.getDisplay().getState()==android.view.Display.STATE_ON;
 for(int tick=0;requested();tick++){
  if(tick%80==0)lock.acquire(90000);
  long now=SystemClock.elapsedRealtime();
  Viewport.Size next=Viewport.read(sizeFile,size);
  if(!size.matches(next)){
      resize(shell,h,next);
   Thread.sleep(850);
   if(requested()&&!target(shell,id)){
    android.util.Log.i("AegisSurface","Restoring Aegis after resize");
    move(id);
   }
   now=SystemClock.elapsedRealtime();missingSince=0;retryAt=now+4500;
  }
  
  if(now-last>3500){
   boolean present=target(shell,id);
   if(present)missingSince=0;
   else if(missingSince==0)missingSince=now;
   if(!present&&now-missingSince>=1500&&rescues<2&&now-lastRescue>=10000){
    rescues++;
    android.util.Log.i("AegisSurface","Source missing, starting Aegis again");
    move(id);
    lastRescue=now;missingSince=0;retryAt=now+7000;
   }
  }else {missingSince=0;if(now-lastRescue>12000)rescues=0;}
  boolean on=active.getDisplay().getState()==android.view.Display.STATE_ON;
  if(on!=wasOn){retryAt=now+1600;wasOn=on;}
  // A screen-off transition can stop the app's drawing even though its task remains visible.
  if(now>=retryAt&&now-last>=2400&&target(shell,id)){
   swap(shell,h);
   retryAt=SystemClock.elapsedRealtime()+20000;
   wasOn=active.getDisplay().getState()==android.view.Display.STATE_ON;
  }
  Thread.sleep(500);
 }
 }
 }catch(Exception e){e.printStackTrace();}
 finally{
 ready=false;try{if(moved&&target(shell,id)){move(0);Thread.sleep(2600);}}catch(Exception e){e.printStackTrace();}
 h.post(()->{if(lock.isHeld())lock.release();active.release();sink.close();System.exit(0);});
 }
 }).start();
 Looper.loop();
 }
}



