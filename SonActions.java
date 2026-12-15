package com.sonplayer.app;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;

public class SonActions extends BroadcastReceiver {
  @Override
  public void onReceive(Context c, Intent i) {
    String a = i.getAction();
    if ("close".equals(a)) {
      try { c.stopService(new Intent(c, SonService.class)); } catch (Exception e) { }
      android.os.Process.killProcess(android.os.Process.myPid());
      return;
    }
    SonPlugin.send(a);
  }
}
