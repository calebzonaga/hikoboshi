package qa.hikoboshi.backup40;
import android.content.ContentProvider;
import android.content.ContentValues;
import android.database.Cursor;
import android.net.Uri;
import android.os.Bundle;
import android.os.ParcelFileDescriptor;
import java.io.FileNotFoundException;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
public final class Fixtures extends ContentProvider {
  private final CountDownLatch opened = new CountDownLatch(1);
  private final CountDownLatch send = new CountDownLatch(1);
  public boolean onCreate() { return true; }
  public Bundle call(String method, String arg, Bundle extras) {
    Bundle b = new Bundle();
    if ("release".equals(method)) send.countDown();
    b.putBoolean("opened", opened.getCount()==0);
    return b;
  }
  @Override public ParcelFileDescriptor openFile(Uri uri,String mode) throws FileNotFoundException {
    String id=uri.getLastPathSegment();
    if (!("slow".equals(id)||"fast".equals(id))||!"r".equals(mode)) throw new FileNotFoundException();
    try {
      ParcelFileDescriptor[] p=ParcelFileDescriptor.createPipe();
      new Thread(() -> {
        try(OutputStream out=new ParcelFileDescriptor.AutoCloseOutputStream(p[1])) {
          boolean slow="slow".equals(id);
          if(slow) {opened.countDown(); if(!send.await(25,TimeUnit.SECONDS)) return;}
          String d=slow ? "2001-01-02" : "2002-02-03";
          out.write(("{\"format\":\"kotoba-backup\",\"version\":1,\"created_at\":\""+d+
              "T03:04:05Z\",\"preferences\":{\"volume\":17}}").getBytes(StandardCharsets.UTF_8));
        } catch(Exception e) { android.util.Log.e("HikoBackupFixture","write",e); }
      },"backup-fixture").start();
      return p[0];
    } catch(java.io.IOException e) { throw new FileNotFoundException(e.toString()); }
  }
  public String getType(Uri uri){return "application/json";}
  public Cursor query(Uri x,String[] a,String b,String[] c,String d){return null;}
  public Uri insert(Uri x, ContentValues y){throw new UnsupportedOperationException();}
  public int delete(Uri x,String y,String[] z){throw new UnsupportedOperationException();}
  public int update(Uri x, ContentValues y,String z,String[] a){throw new UnsupportedOperationException();}
}
