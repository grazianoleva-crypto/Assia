package com.example.assia;

import android.Manifest;
import android.app.Activity;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.net.Uri;
import android.os.Build;
import android.provider.Settings;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.speech.RecognizerIntent;
import android.graphics.Color;
import android.view.View;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;
import java.util.ArrayList;
import java.util.Locale;

public final class MainActivity extends Activity {
    private static final int MIC_REQUEST = 100;
    private static final int VOICE_REQUEST = 101;
    private final Handler handler = new Handler(Looper.getMainLooper());
    private EditText phrase;
    private TextView status;
    private Button start;
    private final Runnable refresh = new Runnable() {
        @Override public void run() {
            if (status != null) {
                status.setText(ListenService.alarmActive ? "ALLARME ATTIVO" :
                        ListenService.active ? "In ascolto: " + ListenService.lastStatus : "Ascolto non attivo");
                if (start != null) start.setText(ListenService.active ? "FERMA ASCOLTO" : "AVVIA ASCOLTO");
            }
            handler.postDelayed(this, 1200);
        }
    };
    @Override public void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        ScrollView scroll = new ScrollView(this);
        LinearLayout panel = new LinearLayout(this);
        panel.setOrientation(LinearLayout.VERTICAL);
        panel.setPadding(32, 32, 32, 32);
        panel.setBackgroundColor(Color.rgb(248, 250, 253));
        scroll.addView(panel);
        TextView title = new TextView(this);
        title.setText("ASSIA v1.5"); title.setTextSize(32); title.setTextColor(Color.rgb(19, 55, 105));
        panel.addView(title);
        TextView note = new TextView(this);
        note.setText("Trova il telefono pronunciando la parola chiave. L'ascolto usa il microfono e una notifica visibile.");
        note.setPadding(0, 12, 0, 20); panel.addView(note);
        phrase = new EditText(this);
        phrase.setSingleLine(true);
        phrase.setHint("Parola chiave");
        phrase.setText(getSharedPreferences("assia", MODE_PRIVATE).getString("keyword", "trova telefono"));
        panel.addView(phrase);
        add(panel, "NASCONDI E CONTINUA ASCOLTO", () -> {
            if (!ListenService.active) startListen();
            if (ListenService.active) moveTaskToBack(true);
            else Toast.makeText(this, "Autorizza il microfono e avvia l'ascolto prima di nascondere", Toast.LENGTH_LONG).show();
        });
        add(panel, "AUTORIZZA SCHERMATA ALLARME", () -> {
            try {startActivity(new Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:" + getPackageName())));}
            catch(Exception e) {Toast.makeText(this,"Impostazione non disponibile",Toast.LENGTH_LONG).show();}
        });
        add(panel, "SALVA PAROLA CHIAVE", () -> savePhrase());
        add(panel, "REGISTRA PAROLA CON LA VOCE", () -> recordPhrase());
        start = add(panel, "AVVIA ASCOLTO", () -> {
            if (ListenService.active) stopServiceAction(ListenService.STOP);
            else startListen();
        });
        add(panel, "PROVA ALLARME", () -> {
            if (ListenService.active) sendServiceAction(ListenService.TEST);
            else startListenWithTest();
        });
        add(panel, "FERMA ALLARME", () -> {
            if (ListenService.active) sendServiceAction(ListenService.STOP_ALARM);
        });
        status = new TextView(this);status.setTextSize(16);status.setPadding(0,32,0,8); panel.addView(status);
        setContentView(scroll);
        ensurePermission();
    }
    private Button add(LinearLayout layout, String text, Runnable action) {
        Button b = new Button(this); b.setText(text);
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(-1, -2);
        p.topMargin = 9;layout.addView(b,p);b.setOnClickListener(v -> action.run());return b;
    }
    private void savePhrase() {
        String value = phrase.getText().toString().trim().toLowerCase(Locale.ROOT);
        if (value.isEmpty()) {phrase.setError("Scrivi una parola chiave");return;}
        getSharedPreferences("assia", MODE_PRIVATE).edit().putString("keyword",value).apply();
        Toast.makeText(this, "Parola salvata: " + value,Toast.LENGTH_SHORT).show();
    }
    private boolean hasMic() { return Build.VERSION.SDK_INT < 23 || checkSelfPermission(Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED; }
    private void ensurePermission() {
        if (!hasMic()) requestPermissions(new String[]{Manifest.permission.RECORD_AUDIO}, MIC_REQUEST);
        if (Build.VERSION.SDK_INT >= 33 && checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED)
            requestPermissions(new String[]{Manifest.permission.POST_NOTIFICATIONS}, 103);
    }
    private void startListen() {
        if (!hasMic()) {ensurePermission();return;}
        savePhrase();sendServiceAction(ListenService.START);
    }
    private void startListenWithTest() {
        if (!hasMic()) {ensurePermission();return;}
        sendServiceAction(ListenService.TEST);
    }
    private void sendServiceAction(String action) {
        Intent intent = new Intent(this, ListenService.class);intent.setAction(action);
        if (action.equals(ListenService.START) || action.equals(ListenService.TEST)) {
            if (Build.VERSION.SDK_INT >= 26) startForegroundService(intent);else startService(intent);
        } else startService(intent);
    }
    private void stopServiceAction(String action) {sendServiceAction(action);}
    private void recordPhrase() {
        if (!hasMic()) {ensurePermission();return;}
        Intent intent = new Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH);
        intent.putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL,RecognizerIntent.LANGUAGE_MODEL_FREE_FORM);
        intent.putExtra(RecognizerIntent.EXTRA_LANGUAGE,"it-IT");
        intent.putExtra(RecognizerIntent.EXTRA_PROMPT,"Pronuncia la nuova parola chiave");
        try {startActivityForResult(intent,VOICE_REQUEST);} catch(Exception e) {
            Toast.makeText(this,"Registrazione vocale non disponibile",Toast.LENGTH_LONG).show();
        }
    }
    @Override protected void onActivityResult(int request, int result, Intent data) {
        super.onActivityResult(request,result,data);
        if (request == VOICE_REQUEST && result == RESULT_OK && data != null) {
            ArrayList<String> words = data.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS);
            if (words != null && !words.isEmpty()) {phrase.setText(words.get(0));savePhrase();}
        }
    }
    @Override protected void onResume() {super.onResume();if (!ListenService.active) ListenService.restoreBeeps(this);handler.removeCallbacks(refresh);handler.post(refresh);}
    @Override protected void onPause() {handler.removeCallbacks(refresh);super.onPause();}
}
