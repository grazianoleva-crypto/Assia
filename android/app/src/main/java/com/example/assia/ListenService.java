package com.example.assia;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.Service;
import android.content.Context;
import android.content.Intent;
import android.media.AudioAttributes;
import android.media.AudioManager;
import android.media.MediaPlayer;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.IBinder;
import android.os.Looper;
import android.util.Log;
import java.util.Locale;
import org.json.JSONObject;
import org.vosk.Model;
import org.vosk.Recognizer;
import org.vosk.android.SpeechService;
import org.vosk.android.StorageService;

public final class ListenService extends Service {
    public static final String START = "com.example.assia.START";
    public static final String STOP = "com.example.assia.STOP";
    public static final String TEST = "com.example.assia.TEST";
    public static final String STOP_ALARM = "com.example.assia.STOP_ALARM";
    public static volatile boolean active = false;
    public static volatile boolean alarmActive = false;
    public static volatile String lastStatus = "Pronto";
    private static final String CHANNEL = "assia_listen";
    private static final String ALARM_CHANNEL = "assia_alarm";
    private final Handler handler = new Handler(Looper.getMainLooper());
    private Model model;
    private SpeechService speech;
    private boolean loadingModel = false;
    private MediaPlayer player;
    private AudioManager audio;
    private Integer previousAlarmVolume;
    private boolean restarting = false;
    private int failures = 0;
    private final Runnable retry = this::listen;
    private final VoskListener voskListener = new VoskListener();
    // L'ascolto ora usa un riconoscitore offline (Vosk) che non emette bip: non si silenzia piu' nessun volume.
    // restoreBeeps ripristina solo eventuali volumi lasciati silenziati dalle versioni precedenti.
    static void restoreBeeps(Context c) {
        try {
            android.content.SharedPreferences sp=c.getSharedPreferences("assia",Context.MODE_PRIVATE);
            if (sp.getBoolean("beep_muted",false)) {
                AudioManager am=(AudioManager)c.getSystemService(Context.AUDIO_SERVICE);
                String list=sp.getString("beep_streams",String.valueOf(AudioManager.STREAM_MUSIC)+",");
                for (String t : list.split(",")) {
                    if (t.isEmpty()) continue;
                    try {am.adjustStreamVolume(Integer.parseInt(t),AudioManager.ADJUST_UNMUTE,0);}
                    catch(Exception e) {Log.w("Assia","Ripristino audio non riuscito sul flusso "+t,e);}
                }
                sp.edit().putBoolean("beep_muted",false).remove("beep_streams").apply();
            }
        } catch(Exception e) {Log.w("Assia","Ripristino audio non riuscito",e);}
    }
    @Override public void onCreate() {super.onCreate();audio=(AudioManager)getSystemService(Context.AUDIO_SERVICE);}
    @Override public int onStartCommand(Intent intent, int flags, int startId) {
        String action = intent == null ? START : intent.getAction();
        if (STOP.equals(action)) {stopSelf();return START_NOT_STICKY;}
        if (STOP_ALARM.equals(action)) {stopAlarm();return START_STICKY;}
        if (!active) {
            makeNotification();active=true;restoreBeeps(this);
            listen();
        }
        if (TEST.equals(action)) triggerAlarm();
        return START_STICKY;
    }
    private void makeNotification() {
        NotificationManager nm = (NotificationManager)getSystemService(NOTIFICATION_SERVICE);
        if (Build.VERSION.SDK_INT >= 26) {
            NotificationChannel channel = new NotificationChannel(CHANNEL,"Assia - ascolto",NotificationManager.IMPORTANCE_LOW);
            nm.createNotificationChannel(channel);
        }
        Intent open = new Intent(this,MainActivity.class);
        open.setFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_SINGLE_TOP | Intent.FLAG_ACTIVITY_CLEAR_TOP);
        int immutable = Build.VERSION.SDK_INT >= 23 ? PendingIntent.FLAG_IMMUTABLE : 0;
        PendingIntent openPending = PendingIntent.getActivity(this,1,open,PendingIntent.FLAG_UPDATE_CURRENT | immutable);
        Intent stop = new Intent(this,ListenService.class);stop.setAction(STOP);
        PendingIntent stopPending = PendingIntent.getService(this,2,stop,PendingIntent.FLAG_UPDATE_CURRENT | immutable);
        Notification.Builder nb = Build.VERSION.SDK_INT >= 26 ? new Notification.Builder(this,CHANNEL) : new Notification.Builder(this);
        Notification n = nb.setContentTitle("Assia in ascolto").setContentText("Tocca per riaprire Assia")
            .setSmallIcon(R.mipmap.ic_launcher).setLargeIcon(android.graphics.BitmapFactory.decodeResource(getResources(),R.mipmap.ic_launcher)).setContentIntent(openPending)
            .addAction(android.R.drawable.ic_media_pause,"Ferma ascolto",stopPending).setOngoing(true).build();
        startForeground(1001,n);
    }
    private void listen() {
        handler.removeCallbacks(retry);
        if (!active || alarmActive || speech != null) return;
        if (model == null) {
            if (loadingModel) return;
            loadingModel=true;lastStatus="Carico il modello vocale (solo al primo avvio)...";
            StorageService.unpack(this,"model-it","model",
                (m) -> {loadingModel=false;model=m;if (active) listen();},
                (e) -> {loadingModel=false;lastStatus="Errore modello vocale: "+e.getMessage();});
            return;
        }
        try {
            Recognizer rec=new Recognizer(model,16000.0f);
            speech=new SpeechService(rec,16000.0f);
            speech.startListening(voskListener);
            lastStatus="microfono attivo";
        } catch(Exception e) {
            speech=null;failures++;lastStatus="Ascolto non avviabile";scheduleRetry();
        }
    }
    private void stopSpeech() {
        SpeechService sp=speech;speech=null;
        if (sp != null) {try {sp.stop();} catch(Exception ignored) {} try {sp.shutdown();} catch(Exception ignored) {}}
    }
    private void scheduleRetry() {
        if (!active || alarmActive || restarting) return;
        restarting=true;
        long pause=Math.min(5000,500 + (long)failures * 500);
        handler.postDelayed(() -> {restarting=false;listen();},pause);
    }
    private void checkText(String spoken) {
        if (!active || alarmActive || spoken == null || spoken.isEmpty()) return;
        String key=getSharedPreferences("assia",MODE_PRIVATE).getString("keyword","trova telefono");
        if (KeywordEngine.matches(spoken.toLowerCase(Locale.ROOT),key.toLowerCase(Locale.ROOT))) triggerAlarm();
    }
    private void triggerAlarm() {
        if (alarmActive) return;
        alarmActive=true;lastStatus="Allarme in corso";handler.removeCallbacks(retry);stopSpeech();
        try {
            if (audio != null) {
                previousAlarmVolume=audio.getStreamVolume(AudioManager.STREAM_ALARM);
                audio.setStreamVolume(AudioManager.STREAM_ALARM,audio.getStreamMaxVolume(AudioManager.STREAM_ALARM),0);
            }
        } catch(Exception e) {Log.w("Assia","Volume limitato dalle impostazioni Android",e);}
        try {
            player=new MediaPlayer();
            player.setAudioAttributes(new AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_ALARM)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION).build());
            try (android.content.res.AssetFileDescriptor afd=getResources().openRawResourceFd(R.raw.alarm)) {
                player.setDataSource(afd.getFileDescriptor(),afd.getStartOffset(),afd.getLength());
            }
            player.setLooping(true);
            player.prepare();
            player.start();
        } catch(Exception e) {
            lastStatus="Errore riproduzione";Log.e("Assia","Alarm",e);
            if (player != null) {player.release();player=null;}
        }
        showAlarmScreen();
    }
    private void showAlarmScreen() {
        Intent i = new Intent(this, AlarmActivity.class);
        i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TOP | Intent.FLAG_ACTIVITY_NO_USER_ACTION);
        try {
            NotificationManager nm = (NotificationManager)getSystemService(NOTIFICATION_SERVICE);
            if (Build.VERSION.SDK_INT >= 26) {
                NotificationChannel ch = new NotificationChannel(ALARM_CHANNEL,"Assia - allarme",NotificationManager.IMPORTANCE_HIGH);
                ch.setSound(null,null);ch.enableVibration(false);
                nm.createNotificationChannel(ch);
            }
            int immutable = Build.VERSION.SDK_INT >= 23 ? PendingIntent.FLAG_IMMUTABLE : 0;
            PendingIntent pi = PendingIntent.getActivity(this,3,i,PendingIntent.FLAG_UPDATE_CURRENT | immutable);
            Notification.Builder nb = Build.VERSION.SDK_INT >= 26 ? new Notification.Builder(this,ALARM_CHANNEL) : new Notification.Builder(this);
            Notification n = nb.setContentTitle("ALLARME Assia").setContentText("Tocca per spegnere")
                .setSmallIcon(R.mipmap.ic_launcher).setCategory(Notification.CATEGORY_ALARM)
                .setOngoing(true).setContentIntent(pi).setFullScreenIntent(pi,true).build();
            nm.notify(1002,n);
        } catch(Exception e) {Log.w("Assia","Notifica allarme non riuscita",e);}
        try {startActivity(i);} catch(Exception e) {Log.w("Assia","Schermata allarme non aperta",e);}
    }
    private void stopAlarm() {
        if (!alarmActive) return;
        try {((NotificationManager)getSystemService(NOTIFICATION_SERVICE)).cancel(1002);} catch(Exception ignored) {}
        if (player != null) {try {player.stop();} catch(Exception ignored) {}player.release();player=null;}
        if (audio != null && previousAlarmVolume != null) {
            try {audio.setStreamVolume(AudioManager.STREAM_ALARM,previousAlarmVolume,0);} catch(Exception ignored) {}
        }
        previousAlarmVolume=null;alarmActive=false;failures=0;lastStatus="Allarme fermato";
        if (active) handler.postDelayed(retry,300);
    }
    @Override public void onDestroy() {
        active=false;handler.removeCallbacksAndMessages(null);
        stopAlarm();stopSpeech();restoreBeeps(this);
        if (model != null) {try {model.close();} catch(Exception ignored) {} model=null;}
        super.onDestroy();
    }
    @Override public IBinder onBind(Intent intent) {return null;}
    private final class VoskListener implements org.vosk.android.RecognitionListener {
        private String text(String json,String field) {
            try {return new JSONObject(json).optString(field,"");} catch(Exception e) {return "";}
        }
        @Override public void onPartialResult(String hypothesis) {checkText(text(hypothesis,"partial"));}
        @Override public void onResult(String hypothesis) {failures=0;checkText(text(hypothesis,"text"));}
        @Override public void onFinalResult(String hypothesis) {checkText(text(hypothesis,"text"));}
        @Override public void onError(Exception e) {
            if (!active || alarmActive) return;
            failures++;lastStatus="Riprovo ascolto";stopSpeech();scheduleRetry();
        }
        @Override public void onTimeout() {if (active && !alarmActive) {stopSpeech();scheduleRetry();}}
    }
}
