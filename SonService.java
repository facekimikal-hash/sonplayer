package com.sonplayer.app;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.Service;
import android.content.Intent;
import android.content.pm.ServiceInfo;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.drawable.Icon;
import android.media.MediaMetadata;
import android.media.session.MediaSession;
import android.media.session.PlaybackState;
import android.os.Build;
import android.os.IBinder;
import android.os.PowerManager;

public class SonService extends Service {
  static final String CH = "son_play2";
  static SonService instance;
  PowerManager.WakeLock wl;
  MediaSession ms;
  String title = "SON PLAYER";
  String artist = "";
  Bitmap art;
  int color = 0;
  boolean playing = true;

  @Override public IBinder onBind(Intent i) { return null; }

  PendingIntent act(String a, int code) {
    Intent i = new Intent(this, SonActions.class).setAction(a);
    return PendingIntent.getBroadcast(this, code, i, PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
  }

  Notification.Action action(int icon, String label, String a, int code) {
    return new Notification.Action.Builder(Icon.createWithResource(this, icon), label, act(a, code)).build();
  }

  Notification build() {
    int fl = PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE;
    Intent open = new Intent(this, MainActivity.class).setFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP | Intent.FLAG_ACTIVITY_NEW_TASK);
    PendingIntent po = PendingIntent.getActivity(this, 0, open, fl);
    Notification.Builder b = Build.VERSION.SDK_INT >= 26 ? new Notification.Builder(this, CH) : new Notification.Builder(this);
    b.setSmallIcon(R.drawable.ic_stat_son)
     .setContentTitle(title)
     .setContentText(artist)
     .setContentIntent(po)
     .setOngoing(true)
     .setShowWhen(false)
     .setVisibility(Notification.VISIBILITY_PUBLIC);
    if (art != null) b.setLargeIcon(art);
    if (color != 0) {
      b.setColor(color);
      if (Build.VERSION.SDK_INT >= 26) b.setColorized(true);
    }
    b.addAction(action(android.R.drawable.ic_media_previous, "Anterior", "prev", 1));
    b.addAction(action(playing ? android.R.drawable.ic_media_pause : android.R.drawable.ic_media_play, playing ? "Pausa" : "Reproducir", "pp", 2));
    b.addAction(action(android.R.drawable.ic_media_next, "Siguiente", "next", 3));
    b.addAction(action(android.R.drawable.ic_menu_close_clear_cancel, "Cerrar", "close", 4));
    Notification.MediaStyle st = new Notification.MediaStyle().setShowActionsInCompactView(0, 1, 2);
    if (ms != null) st.setMediaSession(ms.getSessionToken());
    b.setStyle(st);
    return b.build();
  }

  void syncSession() {
    if (ms == null) return;
    MediaMetadata.Builder m = new MediaMetadata.Builder()
      .putString(MediaMetadata.METADATA_KEY_TITLE, title)
      .putString(MediaMetadata.METADATA_KEY_ARTIST, artist);
    if (art != null) m.putBitmap(MediaMetadata.METADATA_KEY_ALBUM_ART, art);
    ms.setMetadata(m.build());
    long acts = PlaybackState.ACTION_PLAY | PlaybackState.ACTION_PAUSE | PlaybackState.ACTION_PLAY_PAUSE
      | PlaybackState.ACTION_SKIP_TO_NEXT | PlaybackState.ACTION_SKIP_TO_PREVIOUS | PlaybackState.ACTION_STOP;
    ms.setPlaybackState(new PlaybackState.Builder()
      .setActions(acts)
      .setState(playing ? PlaybackState.STATE_PLAYING : PlaybackState.STATE_PAUSED, PlaybackState.PLAYBACK_POSITION_UNKNOWN, playing ? 1f : 0f)
      .build());
  }

  void apply(String t, String a, Bitmap bm, int c, boolean p) {
    title = (t == null || t.isEmpty()) ? "SON PLAYER" : t;
    artist = a == null ? "" : a;
    art = bm;
    color = c;
    playing = p;
    syncSession();
  }

  void update(String t, String a, Bitmap bm, int c, boolean p) {
    apply(t, a, bm, c, p);
    NotificationManager nm = (NotificationManager) getSystemService(NOTIFICATION_SERVICE);
    nm.notify(1, build());
  }

  @Override public int onStartCommand(Intent in, int f, int id) {
    if (in != null && "STOP".equals(in.getAction())) {
      stopForeground(true);
      stopSelf();
      android.os.Process.killProcess(android.os.Process.myPid());
      return START_NOT_STICKY;
    }
    instance = this;
    NotificationManager nm = (NotificationManager) getSystemService(NOTIFICATION_SERVICE);
    if (Build.VERSION.SDK_INT >= 26) nm.createNotificationChannel(new NotificationChannel(CH, "Reproducción", NotificationManager.IMPORTANCE_LOW));
    if (ms == null) {
      ms = new MediaSession(this, "SonPlayer");
      ms.setCallback(new MediaSession.Callback() {
        @Override public void onPlay() { SonPlugin.send("play"); }
        @Override public void onPause() { SonPlugin.send("pause"); }
        @Override public void onSkipToNext() { SonPlugin.send("next"); }
        @Override public void onSkipToPrevious() { SonPlugin.send("prev"); }
        @Override public void onStop() { SonPlugin.send("pause"); }
      });
      ms.setFlags(MediaSession.FLAG_HANDLES_MEDIA_BUTTONS | MediaSession.FLAG_HANDLES_TRANSPORT_CONTROLS);
      ms.setActive(true);
    }
    String t = in != null ? in.getStringExtra("title") : null;
    String a = in != null ? in.getStringExtra("artist") : null;
    int c = in != null ? in.getIntExtra("color", 0) : 0;
    boolean p = in == null || in.getBooleanExtra("playing", true);
    byte[] ab = in != null ? in.getByteArrayExtra("art") : null;
    Bitmap bm = null;
    if (ab != null && ab.length > 0) {
      try { bm = BitmapFactory.decodeByteArray(ab, 0, ab.length); } catch (Exception e) { }
    }
    apply(t, a, bm, c, p);
    Notification n = build();
    if (Build.VERSION.SDK_INT >= 29) startForeground(1, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK);
    else startForeground(1, n);
    if (wl == null) {
      PowerManager pm = (PowerManager) getSystemService(POWER_SERVICE);
      wl = pm.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "son:play");
      wl.acquire();
    }
    return START_NOT_STICKY;
  }

  @Override public void onTaskRemoved(Intent rootIntent) {
    stopForeground(true);
    stopSelf();
    super.onTaskRemoved(rootIntent);
  }

  @Override public void onDestroy() {
    instance = null;
    if (ms != null) {
      try { ms.setActive(false); ms.release(); } catch (Exception e) { }
      ms = null;
    }
    if (wl != null && wl.isHeld()) wl.release();
    wl = null;
    super.onDestroy();
  }
}
