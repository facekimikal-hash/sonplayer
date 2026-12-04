package com.sonplayer.app;

import android.Manifest;
import android.content.pm.PackageManager;
import android.os.Build;
import android.os.Bundle;
import android.webkit.WebView;
import androidx.core.app.ActivityCompat;
import androidx.core.content.ContextCompat;
import com.getcapacitor.BridgeActivity;

public class MainActivity extends BridgeActivity {
  @Override
  public void onCreate(Bundle savedInstanceState) {
    registerPlugin(SonPlugin.class);
    super.onCreate(savedInstanceState);
    if (Build.VERSION.SDK_INT >= 33 && ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
      ActivityCompat.requestPermissions(this, new String[]{Manifest.permission.POST_NOTIFICATIONS}, 1);
    }
    try { getBridge().getWebView().getSettings().setMediaPlaybackRequiresUserGesture(false); } catch (Exception e) { }
    try { getBridge().getWebView().setWebViewClient(new RangeClient(getBridge())); } catch (Exception e) { }
  }

  void keep() {
    try {
      WebView w = getBridge().getWebView();
      w.onResume();
      w.resumeTimers();
    } catch (Exception e) { }
  }

  @Override public void onPause() { super.onPause(); keep(); }
  @Override public void onStop() { super.onStop(); keep(); }
}
