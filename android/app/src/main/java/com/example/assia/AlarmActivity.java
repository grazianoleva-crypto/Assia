package com.example.assia;

import android.app.Activity;
import android.content.Intent;
import android.graphics.Color;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.WindowManager;
import android.widget.ImageView;

public final class AlarmActivity extends Activity {
    private final Handler handler = new Handler(Looper.getMainLooper());
    private final Runnable check = new Runnable() {
        @Override public void run() {
            if (!ListenService.alarmActive) {finish();return;}
            handler.postDelayed(this, 500);
        }
    };
    @Override protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        if (Build.VERSION.SDK_INT >= 27) {setShowWhenLocked(true);setTurnScreenOn(true);}
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON
                | WindowManager.LayoutParams.FLAG_SHOW_WHEN_LOCKED
                | WindowManager.LayoutParams.FLAG_TURN_SCREEN_ON
                | WindowManager.LayoutParams.FLAG_DISMISS_KEYGUARD);
        ImageView img = new ImageView(this);
        img.setBackgroundColor(Color.WHITE);
        img.setScaleType(ImageView.ScaleType.FIT_CENTER);
        img.setImageResource(R.drawable.panic_button);
        img.setOnClickListener(v -> {
            Intent stop = new Intent(this, ListenService.class);
            stop.setAction(ListenService.STOP_ALARM);
            startService(stop);
            finish();
        });
        setContentView(img);
    }
    @Override protected void onResume() {super.onResume();handler.removeCallbacks(check);handler.post(check);}
    @Override protected void onPause() {handler.removeCallbacks(check);super.onPause();}
    @Override public void onBackPressed() {}
}
