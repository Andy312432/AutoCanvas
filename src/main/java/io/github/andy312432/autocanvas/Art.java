package io.github.andy312432.autocanvas;

import android.content.*;
import android.graphics.*;
import android.net.Uri;
import android.os.*;
import java.io.*;

public class Art extends ContentProvider {
  static volatile byte[] png;
  static Bitmap dial;
  static volatile Uri uri;

  static void clear() {
    png = null;
    dial = null;
    uri = null;
  }

  static Uri update(Bitmap next) {

    if (next == null) return null;
    if (next != dial) {
      ByteArrayOutputStream out = new ByteArrayOutputStream();
      next.compress(Bitmap.CompressFormat.PNG, 100, out);
      png = out.toByteArray();
      dial = next;
      uri = Uri.parse("content://tw.local.aegisaa.art/dial/" + SystemClock.elapsedRealtimeNanos());
    }
    return uri;
  }

  public boolean onCreate() {
    return true;
  }

  public ParcelFileDescriptor openFile(Uri u, String mode) throws FileNotFoundException {
    String p = getCallingPackage();
    if (!"r".equals(mode)
        || !u.equals(uri)
        || !(Binder.getCallingUid() == android.os.Process.myUid()
            || Binder.getCallingUid() == 1000
            || "com.google.android.projection.gearhead".equals(p)
            || "com.google.android.gms".equals(p)
            || "com.android.systemui".equals(p))) throw new FileNotFoundException();
    byte[] data = png;
    if (data == null || Reader.current(true) == null) throw new FileNotFoundException();
    return openPipeHelper(
        u,
        "image/png",
        null,
        data,
        (fd, path, type, opts, bytes) -> {
          try (OutputStream o = new ParcelFileDescriptor.AutoCloseOutputStream(fd)) {
            o.write(bytes);
          } catch (IOException ignored) {
          }
        });
  }

  public String getType(Uri u) {
    return "image/png";
  }

  public android.database.Cursor query(Uri u, String[] p, String s, String[] a, String o) {
    return null;
  }

  public Uri insert(Uri u, ContentValues v) {
    return null;
  }

  public int update(Uri u, ContentValues v, String s, String[] a) {
    return 0;
  }

  public int delete(Uri u, String s, String[] a) {
    return 0;
  }
}
