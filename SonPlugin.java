package com.sonplayer.app;

import android.Manifest;
import android.content.Intent;
import android.database.Cursor;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Color;
import android.media.MediaMetadataRetriever;
import android.os.Build;
import android.provider.MediaStore;
import android.util.Base64;
import com.getcapacitor.JSArray;
import com.getcapacitor.JSObject;
import com.getcapacitor.PermissionState;
import com.getcapacitor.Plugin;
import com.getcapacitor.PluginCall;
import com.getcapacitor.PluginMethod;
import com.getcapacitor.annotation.CapacitorPlugin;
import com.getcapacitor.annotation.Permission;
import com.getcapacitor.annotation.PermissionCallback;

@CapacitorPlugin(
  name = "SonService",
  permissions = {
    @Permission(strings = { Manifest.permission.READ_MEDIA_AUDIO }, alias = "audio13"),
    @Permission(strings = { Manifest.permission.READ_EXTERNAL_STORAGE }, alias = "audioOld")
  }
)
public class SonPlugin extends Plugin {
  private String alias() {
    return Build.VERSION.SDK_INT >= 33 ? "audio13" : "audioOld";
  }

  static SonPlugin inst;

  static void send(String a) {
    final SonPlugin p = inst;
    if (p == null || a == null || !a.matches("[a-z]+")) return;
    final String js = "window.sonAct&&window.sonAct('" + a + "')";
    try {
      p.getActivity().runOnUiThread(new Runnable() {
        public void run() {
          try { p.getBridge().getWebView().evaluateJavascript(js, null); } catch (Exception e) { }
        }
      });
    } catch (Exception e) { }
  }

  @PluginMethod
  public void start(PluginCall call) {
    inst = this;
    String t = call.getString("title", "SON PLAYER");
    String a = call.getString("artist", "");
    String col = call.getString("color", "");
    String art = call.getString("art", "");
    boolean playing = call.getBoolean("playing", true);
    byte[] ab = null;
    if (!art.isEmpty()) {
      try { ab = Base64.decode(art, Base64.DEFAULT); } catch (Exception e) { }
    }
    int c = 0;
    if (!col.isEmpty()) {
      try { c = Color.parseColor(col); } catch (Exception e) { }
    }
    try {
      if (SonService.instance != null) {
        Bitmap bm = null;
        if (ab != null) bm = BitmapFactory.decodeByteArray(ab, 0, ab.length);
        SonService.instance.update(t, a, bm, c, playing);
      } else {
        Intent i = new Intent(getContext(), SonService.class);
        i.putExtra("title", t);
        i.putExtra("artist", a);
        i.putExtra("color", c);
        i.putExtra("playing", playing);
        if (ab != null) i.putExtra("art", ab);
        if (Build.VERSION.SDK_INT >= 26) getContext().startForegroundService(i);
        else getContext().startService(i);
      }
    } catch (Exception e) { }
    call.resolve();
  }

  @PluginMethod
  public void stop(PluginCall call) {
    try { getContext().stopService(new Intent(getContext(), SonService.class)); } catch (Exception e) { }
    call.resolve();
  }

  @PluginMethod
  public void scan(PluginCall call) {
    if (getPermissionState(alias()) != PermissionState.GRANTED) {
      if (call.getBoolean("silent", false)) {
        JSObject o = new JSObject();
        o.put("denied", true);
        call.resolve(o);
        return;
      }
      requestPermissionForAlias(alias(), call, "permResult");
      return;
    }
    doScan(call);
  }

  @PermissionCallback
  private void permResult(PluginCall call) {
    if (getPermissionState(alias()) == PermissionState.GRANTED) {
      doScan(call);
    } else {
      JSObject o = new JSObject();
      o.put("denied", true);
      call.resolve(o);
    }
  }

  private void doScan(PluginCall call) {
    JSArray arr = new JSArray();
    String[] proj = {
      MediaStore.Audio.Media.DISPLAY_NAME,
      MediaStore.Audio.Media.SIZE,
      MediaStore.Audio.Media.TITLE,
      MediaStore.Audio.Media.ARTIST,
      MediaStore.Audio.Media.ALBUM,
      MediaStore.Audio.Media.DATA,
      MediaStore.Audio.Media.DURATION
    };
    try (Cursor c = getContext().getContentResolver().query(MediaStore.Audio.Media.EXTERNAL_CONTENT_URI, proj, MediaStore.Audio.Media.IS_MUSIC + " != 0", null, null)) {
      if (c != null) {
        while (c.moveToNext()) {
          JSObject o = new JSObject();
          o.put("name", c.getString(0));
          o.put("size", c.getLong(1));
          o.put("title", c.getString(2));
          o.put("artist", c.getString(3));
          o.put("album", c.getString(4));
          o.put("path", c.getString(5));
          o.put("duration", c.getLong(6));
          arr.put(o);
        }
      }
    } catch (Exception e) {
      call.reject("No se pudo leer la música: " + e.getMessage());
      return;
    }
    JSObject res = new JSObject();
    res.put("songs", arr);
    call.resolve(res);
  }

  @Override
  public void load() {
    inst = this;
    SonServer.start();
  }

  @PluginMethod
  public void serverInfo(PluginCall call) {
    SonServer.start();
    JSObject o = new JSObject();
    o.put("port", SonServer.port);
    o.put("token", SonServer.token);
    call.resolve(o);
  }

  @PluginMethod
  public void cover(PluginCall call) {
    String p = call.getString("path");
    JSObject res = new JSObject();
    if (p != null) {
      MediaMetadataRetriever m = new MediaMetadataRetriever();
      try {
        m.setDataSource(p);
        byte[] b = m.getEmbeddedPicture();
        if (b != null && b.length > 0 && b.length < 6000000) res.put("data", Base64.encodeToString(b, Base64.NO_WRAP));
      } catch (Exception e) {
      } finally {
        try { m.release(); } catch (Exception e) { }
      }
    }
    call.resolve(res);
  }
}
