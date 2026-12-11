package com.mafart.camera;
import android.app.Activity;
import android.content.ContentUris;
import android.database.Cursor;
import android.net.Uri;
import android.os.*;
import android.provider.MediaStore;
import android.view.*;
import android.widget.*;
import java.util.*;

public class GalleryActivity extends Activity {
  private final List<Uri> items = new ArrayList<>();
  private final List<Boolean> isVideo = new ArrayList<>();
  private final Handler handler = new Handler(Looper.getMainLooper());
  private ImageView image; private VideoView player; private SeekBar seek; private TextView play, count;
  private LinearLayout controls;
  private int index; private float downX;
  private final Runnable tick = new Runnable() {
    public void run() {
      seek.setMax(Math.max(player.getDuration(), 0)); seek.setProgress(player.getCurrentPosition());
      play.setText(player.isPlaying() ? "❚❚" : "▶");
      handler.postDelayed(this, 200);
    }
  };

  @Override protected void onCreate(Bundle b) {
    super.onCreate(b);
    FrameLayout root = new FrameLayout(this);
    root.setBackgroundColor(0xFF000000); root.setFitsSystemWindows(true);
    image = new ImageView(this); root.addView(image);
    player = new VideoView(this); root.addView(player, new FrameLayout.LayoutParams(-1, -1, 17));
    View touch = new View(this); root.addView(touch);
    touch.setOnTouchListener((v, e) -> {
      if (e.getAction() == MotionEvent.ACTION_DOWN) downX = e.getX();
      if (e.getAction() == MotionEvent.ACTION_UP && Math.abs(e.getX() - downX) > 100) show(index + (e.getX() < downX ? 1 : -1));
      return true;
    });
    root.addView(Glass.button(this, "✕ Выйти", this::finish), new FrameLayout.LayoutParams(-2, -2, Gravity.TOP | Gravity.LEFT));
    count = Glass.button(this, "", () -> {});
    root.addView(count, new FrameLayout.LayoutParams(-2, -2, Gravity.TOP | Gravity.RIGHT));
    controls = new LinearLayout(this); controls.setGravity(16);
    play = Glass.button(this, "▶", () -> { if (player.isPlaying()) player.pause(); else player.start(); });
    seek = new SeekBar(this);
    seek.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
      public void onProgressChanged(SeekBar s, int p, boolean user) { if (user) player.seekTo(p); }
      public void onStartTrackingTouch(SeekBar s) {}
      public void onStopTrackingTouch(SeekBar s) {}
    });
    controls.addView(play); controls.addView(seek, new LinearLayout.LayoutParams(0, -2, 1));
    root.addView(controls, new FrameLayout.LayoutParams(-1, -2, Gravity.BOTTOM));
    setContentView(root);
  }

  @Override protected void onResume() {
    super.onResume();
    items.clear(); isVideo.clear();
    String[] cols = {"_id", "mime_type"};
    try (Cursor c = getContentResolver().query(MediaStore.Files.getContentUri("external"), cols,
        "relative_path LIKE 'DCIM/MafartCamera%'", null, "date_added DESC")) {
      while (c != null && c.moveToNext()) {
        boolean v = String.valueOf(c.getString(1)).startsWith("video");
        items.add(ContentUris.withAppendedId(v ? MediaStore.Video.Media.EXTERNAL_CONTENT_URI : MediaStore.Images.Media.EXTERNAL_CONTENT_URI, c.getLong(0)));
        isVideo.add(v);
      }
    }
    show(index);
  }

  @Override protected void onPause() { super.onPause(); player.pause(); handler.removeCallbacks(tick); }

  private void show(int i) {
    handler.removeCallbacks(tick); player.stopPlayback();
    index = Math.max(0, Math.min(i, items.size() - 1));
    boolean video = !items.isEmpty() && isVideo.get(index);
    player.setVisibility(video ? View.VISIBLE : View.GONE);
    controls.setVisibility(video ? View.VISIBLE : View.GONE);
    image.setImageDrawable(null);
    count.setText(items.isEmpty() ? "Пока пусто, сделай первый снимок" : (index + 1) + " / " + items.size());
    if (video) { player.setVideoURI(items.get(index)); player.seekTo(1); handler.post(tick); }
    else if (!items.isEmpty()) image.setImageURI(items.get(index));
  }
}
