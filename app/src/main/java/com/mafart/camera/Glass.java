package com.mafart.camera;
import android.content.Context;
import android.graphics.drawable.GradientDrawable;
import android.widget.TextView;
class Glass {
  static int dp(Context c, int v) { return Math.round(v * c.getResources().getDisplayMetrics().density); }
  static TextView button(Context c, String text, Runnable run) {
    TextView t = new TextView(c);
    t.setText(text); t.setTextColor(-1); t.setTextSize(16); t.setGravity(17);
    t.setMinWidth(dp(c, 56)); t.setMinHeight(dp(c, 48));
    t.setPadding(dp(c, 16), 0, dp(c, 16), 0);
    style(t, false);
    t.setOnClickListener(v -> run.run());
    return t;
  }
  static void style(TextView t, boolean on) {
    GradientDrawable g = new GradientDrawable(GradientDrawable.Orientation.TL_BR,
        on ? new int[]{0xAAFFFFFF, 0x55FFFFFF} : new int[]{0x55FFFFFF, 0x18FFFFFF});
    g.setCornerRadius(dp(t.getContext(), 28));
    g.setStroke(dp(t.getContext(), 1), 0x88FFFFFF);
    t.setBackground(g);
  }
}
