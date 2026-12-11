package com.mafart.camera;
import android.Manifest;
import android.annotation.SuppressLint;
import android.app.AlertDialog;
import android.content.*;
import android.graphics.*;
import android.net.Uri;
import android.os.*;
import android.provider.MediaStore;
import android.view.*;
import android.widget.*;
import androidx.activity.ComponentActivity;
import androidx.camera.core.*;
import androidx.camera.mlkit.vision.MlKitAnalyzer;
import androidx.camera.video.*;
import androidx.camera.view.*;
import androidx.camera.view.video.AudioConfig;
import com.google.mlkit.vision.face.*;
import java.io.*;
import java.nio.file.Files;
import java.util.*;

public class MainActivity extends ComponentActivity {
  private LifecycleCameraController cam;
  private Recording rec;
  private FaceDetector detector;
  private final List<Rect> faces = new ArrayList<>();
  private View overlay, shutter;
  private TextView[] modes, subs;
  private LinearLayout subRow;
  private int mode = 1; // 0 видео, 1 фото, 2 портрет
  private boolean portraitVideo, front;
  private long hideUntil;
  private String request = "";

  @Override protected void onCreate(Bundle b) {
    super.onCreate(b);
    String a = getIntent().getAction();
    if (a != null) request = a;
    if (request.equals(MediaStore.ACTION_VIDEO_CAPTURE) || request.equals(MediaStore.INTENT_ACTION_VIDEO_CAMERA)) mode = 0;
    if (checkSelfPermission(Manifest.permission.CAMERA) == 0) start();
    else requestPermissions(new String[]{Manifest.permission.CAMERA, Manifest.permission.RECORD_AUDIO}, 1);
  }

  @Override public void onRequestPermissionsResult(int code, String[] p, int[] r) {
    super.onRequestPermissionsResult(code, p, r);
    if (checkSelfPermission(Manifest.permission.CAMERA) == 0) { start(); return; }
    new AlertDialog.Builder(this).setTitle("MafartCamera")
        .setMessage("Извини, без доступа к камере мы не сможем работать. До свидания!")
        .setCancelable(false).setPositiveButton("До свидания", (d, w) -> finishAndRemoveTask()).show();
  }

  private void start() {
    FrameLayout root = new FrameLayout(this);
    root.setBackgroundColor(Color.BLACK);
    root.setFitsSystemWindows(true);
    PreviewView preview = new PreviewView(this);
    cam = new LifecycleCameraController(this);
    cam.bindToLifecycle(this);
    preview.setController(cam);
    root.addView(preview);

    Paint yellow = new Paint();
    yellow.setColor(Color.YELLOW); yellow.setStyle(Paint.Style.STROKE); yellow.setStrokeWidth(dp(3));
    overlay = new View(this) {
      @Override protected void onDraw(Canvas c) {
        if (mode == 2 && rec == null && SystemClock.uptimeMillis() > hideUntil)
          for (Rect f : faces) c.drawRect(f, yellow);
      }
    };
    root.addView(overlay);

    LinearLayout top = row();
    modes = new TextView[]{Glass.button(this, "Видео", () -> setMode(0)), Glass.button(this, "Фото", () -> setMode(1)), Glass.button(this, "Портрет", () -> setMode(2))};
    for (TextView t : modes) add(top, t);
    root.addView(top, at(Gravity.TOP, 16));

    subRow = row();
    subs = new TextView[]{Glass.button(this, "Портрет-фото", () -> setSub(false)), Glass.button(this, "Портрет-видео", () -> setSub(true))};
    for (TextView t : subs) add(subRow, t);
    root.addView(subRow, at(Gravity.BOTTOM, 132));

    FrameLayout panel = new FrameLayout(this);
    panel.setBackgroundColor(Color.BLACK);
    root.addView(panel, new FrameLayout.LayoutParams(-1, dp(120), Gravity.BOTTOM));
    panel.addView(Glass.button(this, "Галерея", () -> { if (rec == null) startActivity(new Intent(this, GalleryActivity.class)); }), side(Gravity.LEFT));
    panel.addView(Glass.button(this, "⟲", () -> {
      CameraSelector s = front ? CameraSelector.DEFAULT_BACK_CAMERA : CameraSelector.DEFAULT_FRONT_CAMERA;
      if (rec == null && cam.getInitializationState().isDone() && cam.hasCamera(s)) { front = !front; cam.setCameraSelector(s); faces.clear(); }
    }), side(Gravity.RIGHT));

    Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
    shutter = new View(this) {
      @Override protected void onDraw(Canvas c) {
        float x = getWidth() / 2f, r = x - dp(3);
        p.setStyle(Paint.Style.STROKE); p.setStrokeWidth(dp(4)); p.setColor(Color.WHITE);
        c.drawCircle(x, x, r, p);
        p.setStyle(Paint.Style.FILL);
        p.setColor(mode == 0 ? Color.RED : mode == 2 ? 0xFF1E6BFF : Color.WHITE);
        c.drawCircle(x, x, r - dp(7), p);
        p.setColor(Color.WHITE);
        if (rec != null) c.drawRect(x - dp(10), x - dp(10), x + dp(10), x + dp(10), p);
        else if (mode == 2) { // человечек с улыбкой
          c.drawCircle(x, x - dp(7), dp(10), p);
          c.drawArc(x - dp(18), x + dp(5), x + dp(18), x + dp(35), 180, 180, true, p);
          p.setColor(0xFF1E6BFF);
          c.drawCircle(x - dp(4), x - dp(10), dp(2), p); c.drawCircle(x + dp(4), x - dp(10), dp(2), p);
          c.drawArc(x - dp(5), x - dp(9), x + dp(5), x - dp(1), 20, 140, true, p);
        }
      }
    };
    shutter.setOnClickListener(v -> { if (isVideo()) video(); else photo(); });
    panel.addView(shutter, new FrameLayout.LayoutParams(dp(80), dp(80), Gravity.CENTER));
    setContentView(root);

    detector = FaceDetection.getClient(new FaceDetectorOptions.Builder().setMinFaceSize(0.08f).build());
    cam.setImageAnalysisAnalyzer(getMainExecutor(), new MlKitAnalyzer(Collections.singletonList(detector),
        ImageAnalysis.COORDINATE_SYSTEM_VIEW_REFERENCED, getMainExecutor(), res -> {
      faces.clear();
      List<Face> found = res.getValue(detector);
      if (found != null) for (Face f : found) faces.add(f.getBoundingBox());
      overlay.invalidate();
    }));
    setMode(mode);
  }

  private boolean isVideo() { return mode == 0 || (mode == 2 && portraitVideo); }
  private void setSub(boolean v) { if (rec == null) { portraitVideo = v; setMode(2); } }
  private void setMode(int m) {
    if (rec != null) return;
    mode = m;
    int use = isVideo() ? CameraController.VIDEO_CAPTURE : CameraController.IMAGE_CAPTURE;
    try { cam.setEnabledUseCases(mode == 2 ? use | CameraController.IMAGE_ANALYSIS : use); }
    catch (IllegalStateException e) { cam.setEnabledUseCases(use); toast("На этом телефоне рамка лица недоступна для видео"); }
    for (int i = 0; i < 3; i++) Glass.style(modes[i], i == m);
    for (int i = 0; i < 2; i++) Glass.style(subs[i], (i == 1) == portraitVideo);
    subRow.setVisibility(m == 2 ? View.VISIBLE : View.GONE);
    faces.clear(); overlay.invalidate(); shutter.invalidate();
  }

  private ContentValues values(String ext, String mime) {
    ContentValues v = new ContentValues();
    v.put(MediaStore.MediaColumns.DISPLAY_NAME, "Mafart_" + System.currentTimeMillis() + ext);
    v.put(MediaStore.MediaColumns.MIME_TYPE, mime);
    v.put(MediaStore.MediaColumns.RELATIVE_PATH, "DCIM/MafartCamera");
    return v;
  }

  private void photo() {
    if (!cam.getInitializationState().isDone()) return;
    boolean forApp = request.equals(MediaStore.ACTION_IMAGE_CAPTURE);
    File tmp = new File(getCacheDir(), "capture.jpg");
    ImageCapture.OutputFileOptions o = forApp ? new ImageCapture.OutputFileOptions.Builder(tmp).build()
        : new ImageCapture.OutputFileOptions.Builder(getContentResolver(), MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values(".jpg", "image/jpeg")).build();
    hideUntil = SystemClock.uptimeMillis() + 1500;
    overlay.invalidate();
    cam.takePicture(o, getMainExecutor(), new ImageCapture.OnImageSavedCallback() {
      @Override public void onImageSaved(ImageCapture.OutputFileResults r) {
        if (forApp) giveBack(tmp); else toast("Фото сохранено в галерею");
      }
      @Override public void onError(ImageCaptureException e) { toast("Не удалось сделать фото"); }
    });
  }

  // другое приложение попросило сделать снимок
  private void giveBack(File tmp) {
    Uri out = getIntent().getParcelableExtra(MediaStore.EXTRA_OUTPUT);
    Intent data = new Intent();
    try {
      if (out != null) try (OutputStream s = getContentResolver().openOutputStream(out)) { Files.copy(tmp.toPath(), s); }
      else {
        BitmapFactory.Options small = new BitmapFactory.Options();
        small.inSampleSize = 16;
        data.putExtra("data", BitmapFactory.decodeFile(tmp.getPath(), small));
      }
      setResult(RESULT_OK, data); finish();
    } catch (IOException e) { toast("Не удалось передать фото"); }
  }

  @SuppressLint("MissingPermission")
  private void video() {
    if (rec != null) { rec.stop(); return; }
    if (!cam.getInitializationState().isDone()) return;
    MediaStoreOutputOptions o = new MediaStoreOutputOptions.Builder(getContentResolver(), MediaStore.Video.Media.EXTERNAL_CONTENT_URI)
        .setContentValues(values(".mp4", "video/mp4")).build();
    boolean mic = checkSelfPermission(Manifest.permission.RECORD_AUDIO) == 0;
    rec = cam.startRecording(o, AudioConfig.create(mic), getMainExecutor(), e -> {
      if (!(e instanceof VideoRecordEvent.Finalize)) return;
      rec = null; shutter.invalidate();
      Uri u = ((VideoRecordEvent.Finalize) e).getOutputResults().getOutputUri();
      if (Uri.EMPTY.equals(u)) { toast("Видео не записалось"); return; }
      toast("Видео сохранено в галерею");
      if (request.equals(MediaStore.ACTION_VIDEO_CAPTURE)) {
        setResult(RESULT_OK, new Intent().setData(u).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)); finish();
      }
    });
    shutter.invalidate(); overlay.invalidate();
  }

  private int dp(int v) { return Glass.dp(this, v); }
  private void toast(String s) { Toast.makeText(this, s, Toast.LENGTH_SHORT).show(); }
  private LinearLayout row() { LinearLayout l = new LinearLayout(this); l.setGravity(Gravity.CENTER); return l; }
  private void add(LinearLayout l, View v) {
    LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(-2, dp(48));
    p.setMargins(dp(4), 0, dp(4), 0); l.addView(v, p);
  }
  private FrameLayout.LayoutParams at(int g, int margin) {
    FrameLayout.LayoutParams p = new FrameLayout.LayoutParams(-1, -2, g);
    p.setMargins(0, dp(margin), 0, dp(margin)); return p;
  }
  private FrameLayout.LayoutParams side(int g) {
    FrameLayout.LayoutParams p = new FrameLayout.LayoutParams(-2, dp(56), g | Gravity.CENTER_VERTICAL);
    p.setMargins(dp(16), 0, dp(16), 0); return p;
  }
}
