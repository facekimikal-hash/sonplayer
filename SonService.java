package com.sonplayer.app;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.Service;
import android.content.Intent;
import android.content.pm.ServiceInfo;
import android.os.Build;
import android.os.IBinder;
import android.os.PowerManager;

public class SonService extends Service {
  static final String CH = "son_play";
  static SonService instance;
  PowerManager.WakeLock wl;

  @Override public IBinder onBind(Intent i) { return null; }

  Notification build(String t, String a) {
    int fl = PendingIntent.FLAG_UPDATE_CURRENT | (Build.VERSION.SDK_INT >= 23 ? PendingIntent.FLAG_IMMUTABLE : 0);
    Intent open = new Intent(this, MainActivity.class).setFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP | Intent.FLAG_ACTIVITY_NEW_TASK);
    PendingIntent po = PendingIntent.getActivity(this, 0, open, fl);
    Intent st = new Intent(this, SonService.class).setAction("STOP");
    PendingIntent ps = PendingIntent.getService(this, 1, st, fl);
    Notification.Builder b = Build.VERSION.SDK_INT >= 26 ? new Notification.Builder(this, CH) : new Notification.Builder(this);
    b.setSmallIcon(android.R.drawable.ic_media_play)
     .setContentTitle(t == null || t.isEmpty() ? "SON PLAYER" : t)
     .setContentText(a == null ? "" : a)
     .setContentIntent(po)
     .setOngoing(true)
     .addAction(android.R.drawable.ic_menu_close_clear_cancel, "Cerrar", ps);
    return b.build();
  }

  void update(String t, String a) {
    NotificationManager nm = (NotificationManager) getSystemService(NOTIFICATION_SERVICE);
    nm.notify(1, build(t, a));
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
    String t = in != null ? in.getStringExtra("title") : null;
    String a = in != null ? in.getStringExtra("artist") : null;
    Notification n = build(t, a);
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
    if (wl != null && wl.isHeld()) wl.release();
    wl = null;
    super.onDestroy();
  }
}
