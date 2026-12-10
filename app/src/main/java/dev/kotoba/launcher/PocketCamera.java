package dev.kotoba.launcher;

import android.Manifest;
import android.app.Activity;
import android.content.ContentValues;
import android.content.pm.PackageManager;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.ColorMatrix;
import android.graphics.ColorMatrixColorFilter;
import android.graphics.Paint;
import android.graphics.Matrix;
import android.graphics.Rect;
import android.graphics.SurfaceTexture;
import android.hardware.Camera;
import android.net.Uri;
import android.os.Bundle;
import android.os.Handler;
import android.os.HandlerThread;
import android.provider.MediaStore;
import android.view.Gravity;
import android.view.Surface;
import android.view.TextureView;
import android.widget.Button;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.TextView;
import java.io.IOException;
import java.io.OutputStream;

@SuppressWarnings("deprecation")
public final class PocketCamera extends Activity implements TextureView.SurfaceTextureListener {
  static final String ENABLED = "retroCameraBeta";
  private static final String[] LOOKS = {"Pocket 16", "B&W", "Clean"};
  private HandlerThread thread;
  private Handler io;
  private TextureView display;
  private FrameLayout finder;
  private TextView status;
  private Button shoot;
  private Camera rear; // Camera thread only.
  private volatile int epoch;
  private boolean resumed, ready, asked, opening;
  private int look;
  private int dp(int n) { return Math.round(n*getResources().getDisplayMetrics().density); }
  @Override public void onCreate(Bundle state) {
    super.onCreate(state);
    if (!getSharedPreferences("kotoba", MODE_PRIVATE).getBoolean(ENABLED,false)) { finish(); return; }
    thread = new HandlerThread("Pocket-Cam"); thread.start(); io = new Handler(thread.getLooper());
    if (state != null) { look = Math.max(0,Math.min(2,state.getInt("look"))); asked=state.getBoolean("asked"); }
    LinearLayout panel = new LinearLayout(this);
    panel.setOrientation(LinearLayout.VERTICAL); panel.setPadding(dp(12),dp(8),dp(12),dp(9));
    panel.setBackgroundColor(0xff15241d);
    TextView title = new TextView(this);
    title.setText("彦星   /   POCKET CAM"); title.setTextColor(0xffa1f7ce); title.setTextSize(21);
    title.setTypeface(android.graphics.Typeface.MONOSPACE); panel.addView(title);
    finder = new FrameLayout(this); finder.setBackgroundColor(Color.BLACK);
    display = new TextureView(this);
    finder.addView(display,new FrameLayout.LayoutParams(-1,-1,Gravity.CENTER));
    panel.addView(finder,new LinearLayout.LayoutParams(-1,0,1));
    status = new TextView(this); status.setTextColor(Color.WHITE);
    status.setAccessibilityLiveRegion(android.view.View.ACCESSIBILITY_LIVE_REGION_POLITE);
    status.setText("ベータ · Rear camera"); panel.addView(status);
    LinearLayout controls = new LinearLayout(this);
    Button preset = key(LOOKS[look]);
    preset.setOnClickListener(v -> { look=(look+1)%LOOKS.length; preset.setText(LOOKS[look]); tone(); });
    controls.addView(preset,new LinearLayout.LayoutParams(0,dp(54),1));
    shoot=key("●  撮影"); shoot.setContentDescription("Take photo"); shoot.setEnabled(false);
    shoot.setOnClickListener(v -> capture()); controls.addView(shoot,new LinearLayout.LayoutParams(0,dp(54),1));
    Button back=key("戻る"); back.setContentDescription("Back to Hikoboshi");
    back.setOnClickListener(v -> finish()); controls.addView(back,new LinearLayout.LayoutParams(dp(63),dp(54)));
    panel.addView(controls); setContentView(panel); display.setSurfaceTextureListener(this); tone();
  }
  private Button key(String value) {
    Button button=new Button(this); button.setAllCaps(false); button.setText(value);
    button.setTextColor(0xffe5f8ea); button.setTypeface(android.graphics.Typeface.MONOSPACE);
    android.graphics.drawable.GradientDrawable outline = new android.graphics.drawable.GradientDrawable();
    outline.setColor(0xff22382b); outline.setStroke(dp(1),0xffa1f7ce); outline.setCornerRadius(dp(3));
    button.setBackground(new android.graphics.drawable.InsetDrawable(outline,dp(3)));
    return button;
  }
  private static Paint paint(int preset) {
    ColorMatrix matrix=new ColorMatrix();
    if (preset==1) matrix.setSaturation(0f);
    if (preset==0) {
      matrix.setSaturation(.67f);
      matrix.postConcat(new ColorMatrix(new float[]{.94f,0,0,0,12,0,.94f,0,0,6,0,0,.94f,0,1,0,0,0,1,0}));
    }
    Paint paint=new Paint(); paint.setColorFilter(new ColorMatrixColorFilter(matrix)); return paint;
  }
  private void tone() { display.setLayerPaint(paint(look)); }
  @Override protected void onResume() {
    super.onResume(); resumed=true;
    if (io==null) return;
    if (checkSelfPermission(Manifest.permission.CAMERA)==PackageManager.PERMISSION_GRANTED) open();
    else if (!asked) { asked=true; requestPermissions(new String[]{Manifest.permission.CAMERA},1); }
    else status.setText("カメラの許可なし · Camera permission not granted");
  }
  @Override protected void onPause() { resumed=false; retire(null); super.onPause(); }
  @Override protected void onDestroy() { retire(null); if (thread!=null) thread.quitSafely(); super.onDestroy(); }
  @Override protected void onSaveInstanceState(Bundle out) {
    out.putInt("look",look); out.putBoolean("asked",asked); super.onSaveInstanceState(out);
  }
  @Override public void onRequestPermissionsResult(int request,String[] permissions,int[] grants) {
    super.onRequestPermissionsResult(request,permissions,grants);
    if (request!=1 || io==null) return;
    if (grants.length>0 && grants[0]==PackageManager.PERMISSION_GRANTED) open();
    else status.setText("カメラの許可なし · Camera permission not granted");
  }
  @Override public void onSurfaceTextureAvailable(SurfaceTexture t,int w,int h) { open(); }
  @Override public void onSurfaceTextureSizeChanged(SurfaceTexture t,int w,int h) {}
  @Override public void onSurfaceTextureUpdated(SurfaceTexture t) {}
  @Override public boolean onSurfaceTextureDestroyed(SurfaceTexture t) { retire(t); return false; }
  private int degrees() {
    int r=getWindowManager().getDefaultDisplay().getRotation();
    return r==Surface.ROTATION_90?90:r==Surface.ROTATION_180?180:r==Surface.ROTATION_270?270:0;
  }
  private void open() {
    if (!resumed || io==null || !display.isAvailable() || opening || ready
        || checkSelfPermission(Manifest.permission.CAMERA)!=PackageManager.PERMISSION_GRANTED) return;
    int ticket=++epoch, degrees=degrees(); SurfaceTexture surface=display.getSurfaceTexture();
    if (surface==null) return;
    opening=true;
    io.post(() -> {
      close();
      if (ticket!=epoch) return;
      Camera.CameraInfo brief=new Camera.CameraInfo();
      try {
        int back=-1;
        for (int i=0;i<Camera.getNumberOfCameras();i++) {
          Camera.getCameraInfo(i,brief);
          if (brief.facing==Camera.CameraInfo.CAMERA_FACING_BACK) { back=i; break; }
        }
        if (back<0) throw new IllegalStateException("No rear camera");
        rear=Camera.open(back);
        if (ticket!=epoch) { close(); return; }
        Camera.Parameters p=rear.getParameters();
        Camera.Size best=null;
        for (Camera.Size size:p.getSupportedPictureSizes()) {
          long n=(long)size.width*size.height;
          if (n<=3_200_000 && (best==null || n>(long)best.width*best.height)) best=size;
        }
        if (best!=null) p.setPictureSize(best.width,best.height);
        int turn=(brief.orientation-degrees+360)%360;
        p.setRotation((brief.orientation+degrees)%360); rear.setParameters(p);
        rear.setDisplayOrientation(turn); rear.setPreviewTexture(surface); rear.startPreview();
        Camera.Size size=rear.getParameters().getPreviewSize();
        int w=turn%180==0?size.width:size.height, h=turn%180==0?size.height:size.width;
        runOnUiThread(() -> {
          if (ticket!=epoch || !resumed) return;
          double scale=Math.min((double)finder.getWidth()/w,(double)finder.getHeight()/h);
          if (scale>0) display.setLayoutParams(new FrameLayout.LayoutParams(
              Math.max(1,(int)(w*scale)),Math.max(1,(int)(h*scale)),Gravity.CENTER));
          opening=false; ready=true; shoot.setEnabled(true); status.setText("撮影可能 · The selected look is saved");
        });
      } catch (IOException|RuntimeException bad) { close(); result(ticket,false,false); }
    });
  }
  private void retire(SurfaceTexture t) {
    epoch++; opening=false; ready=false;
    if (shoot!=null) shoot.setEnabled(false);
    if (io==null || !io.post(() -> { close(); if(t!=null)t.release(); })) { if(t!=null)t.release(); }
  }
  private void close() {
    Camera previous=rear; rear=null;
    if (previous!=null) { try { previous.stopPreview(); } catch(RuntimeException ignored) {}
      try { previous.release(); } catch(RuntimeException ignored) {} }
  }
  private void capture() {
    if (!ready || !resumed || io==null) return;
    ready=false; shoot.setEnabled(false); int ticket=epoch, style=look;
    long capturedAt=System.currentTimeMillis();
    status.setText("保存中 · Saving");
    io.post(() -> {
      if (ticket!=epoch || rear==null) return;
      try {
        rear.takePicture(null,null,(jpeg,camera) -> {
          if (ticket!=epoch || camera!=rear) return;
          boolean okay=false, preview=false;
          try { save(jpeg,style,capturedAt); okay=true; } catch(IOException|RuntimeException ignored) {}
          if (ticket==epoch && camera==rear) {
            try { camera.startPreview(); preview=true; } catch(RuntimeException ignored) {}
          }
          result(ticket,okay,preview);
        });
      } catch(RuntimeException failure) { result(ticket,false,true); }
    });
  }
  private void result(int ticket,boolean saved,boolean preview) {
    runOnUiThread(() -> {
      if (ticket!=epoch || !resumed) return;
      opening=false; ready=preview; shoot.setEnabled(preview);
      status.setText(saved?"保存しました · Saved to Pictures/Hikoboshi"
          :preview?"保存できません · Photo not saved":"カメラを利用できません · Camera unavailable");
    });
  }
  private void save(byte[] jpeg,int style,long capturedAt) throws IOException {
    if (jpeg==null || jpeg.length==0) throw new IOException("Empty picture");
    ContentValues values=new ContentValues();
    values.put(MediaStore.Images.Media.DISPLAY_NAME,"Hikoboshi-"+java.util.UUID.randomUUID()+".jpg");
    values.put(MediaStore.Images.Media.MIME_TYPE,"image/jpeg");
    values.put(MediaStore.Images.Media.RELATIVE_PATH,"Pictures/Hikoboshi");
    values.put(MediaStore.Images.Media.DATE_TAKEN,capturedAt);
    values.put(MediaStore.Images.Media.IS_PENDING,1);
    Uri uri=getContentResolver().insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI,values);
    if (uri==null) throw new IOException("No gallery entry");
    boolean done=false;
    try {
      try(OutputStream out=getContentResolver().openOutputStream(uri,"w")) {
        if(out==null) throw new IOException("No output");
        int orientation=new android.media.ExifInterface(new java.io.ByteArrayInputStream(jpeg))
            .getAttributeInt(android.media.ExifInterface.TAG_ORIENTATION, 1);
        if(style==2 && (orientation<2 || orientation>8))
          PocketPhotoJpeg.write(jpeg,jpeg.length,capturedAt,out);
        else renderPhoto(jpeg,style,orientation,capturedAt,out);
      }
      ContentValues ready=new ContentValues(); ready.put(MediaStore.Images.Media.IS_PENDING,0);
      done=getContentResolver().update(uri,ready,null,null)==1;
      if(!done) throw new IOException("Can't publish image");
    } finally { if(!done)getContentResolver().delete(uri,null,null); }
  }
  private static void renderPhoto(byte[] jpeg,int style,int orientation,long capturedAt,OutputStream out) throws IOException {
    BitmapFactory.Options opt=new BitmapFactory.Options();
    opt.inJustDecodeBounds=true; BitmapFactory.decodeByteArray(jpeg,0,jpeg.length,opt);
    if(opt.outWidth<=0 || opt.outHeight<=0) throw new IOException("Invalid JPEG");
    int edge=Math.max(opt.outWidth,opt.outHeight); opt.inSampleSize=1;
    if(style!=2) while(edge/opt.inSampleSize>1440) opt.inSampleSize*=2;
    opt.inJustDecodeBounds=false;
    Bitmap original=BitmapFactory.decodeByteArray(jpeg,0,jpeg.length,opt), small=null, rendered=null, upright=null;
    if(original==null)throw new IOException("Can't decode JPEG");
    try {
      Matrix transform=new Matrix();
      if(orientation==3 || orientation==4) transform.setRotate(180);
      if(orientation==5 || orientation==6) transform.setRotate(90);
      if(orientation==7 || orientation==8) transform.setRotate(270);
      if(orientation==2 || orientation==4 || orientation==5 || orientation==7)
        transform.postScale(-1f,1f);
      upright=transform.isIdentity()?original:Bitmap.createBitmap(
          original,0,0,original.getWidth(),original.getHeight(),transform,false);
      Bitmap finished=upright;
      if(style!=2) {
        int w=upright.getWidth(),h=upright.getHeight();
        double scale=Math.min(1.,192./Math.max(w,h));
        small=Bitmap.createScaledBitmap(upright,Math.max(1,(int)(w*scale)),Math.max(1,(int)(h*scale)),true);
        rendered=Bitmap.createBitmap(w,h,Bitmap.Config.ARGB_8888);
        Canvas canvas=new Canvas(rendered);
        Paint p=paint(style); p.setFilterBitmap(false);
        canvas.drawBitmap(small,null,new Rect(0,0,w,h),p);
        finished=rendered;
      }
      PhotoBuffer encoded=new PhotoBuffer();
      if(!finished.compress(Bitmap.CompressFormat.JPEG,93,encoded))throw new IOException("Can't encode JPEG");
      encoded.writePhoto(capturedAt,out);
    } finally {
      if(rendered!=null)rendered.recycle();
      if(small!=null && small!=upright)small.recycle();
      if(upright!=null && upright!=original)upright.recycle();
      original.recycle();
    }
  }
  private static final class PhotoBuffer extends java.io.ByteArrayOutputStream {
    void writePhoto(long capturedAt,OutputStream out) throws IOException {
      PocketPhotoJpeg.write(buf,count,capturedAt,out);
    }
  }
}
