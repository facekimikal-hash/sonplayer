package com.sonplayer.app;

import android.net.Uri;
import android.webkit.MimeTypeMap;
import android.webkit.WebResourceRequest;
import android.webkit.WebResourceResponse;
import android.webkit.WebView;
import com.getcapacitor.Bridge;
import com.getcapacitor.BridgeWebViewClient;
import java.io.File;
import java.io.FileInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.util.HashMap;
import java.util.Map;

public class RangeClient extends BridgeWebViewClient {
  public RangeClient(Bridge bridge) {
    super(bridge);
  }

  static class Lim extends InputStream {
    final FileInputStream in;
    long left;

    Lim(FileInputStream in, long start, long len) throws IOException {
      this.in = in;
      in.getChannel().position(start);
      this.left = len;
    }

    @Override public int read() throws IOException {
      if (left <= 0) return -1;
      int r = in.read();
      if (r >= 0) left--;
      return r;
    }

    @Override public int read(byte[] b, int o, int l) throws IOException {
      if (left <= 0) return -1;
      int r = in.read(b, o, (int) Math.min((long) l, left));
      if (r > 0) left -= r;
      return r;
    }

    @Override public void close() throws IOException {
      in.close();
    }
  }

  @Override
  public WebResourceResponse shouldInterceptRequest(WebView view, WebResourceRequest req) {
    try {
      Uri u = req.getUrl();
      String p = u.getPath();
      if (p != null && p.startsWith("/_capacitor_file_/")) {
        File f = new File(p.substring("/_capacitor_file_".length()));
        if (f.isFile() && f.canRead()) {
          long len = f.length();
          long s = 0;
          long en = len - 1;
          boolean part = false;
          String rg = req.getRequestHeaders().get("Range");
          if (rg == null) rg = req.getRequestHeaders().get("range");
          if (rg != null && rg.startsWith("bytes=")) {
            String[] a = rg.substring(6).split(",")[0].trim().split("-", -1);
            if (a[0].isEmpty()) {
              s = Math.max(0, len - Long.parseLong(a[1]));
            } else {
              s = Long.parseLong(a[0]);
              if (a.length > 1 && !a[1].isEmpty()) en = Math.min(len - 1, Long.parseLong(a[1]));
            }
            part = true;
          }
          Map<String, String> h = new HashMap<>();
          h.put("Accept-Ranges", "bytes");
          if (s >= len || en < s) {
            h.put("Content-Range", "bytes */" + len);
            return new WebResourceResponse("audio/mpeg", null, 416, "Range Not Satisfiable", h, new java.io.ByteArrayInputStream(new byte[0]));
          }
          String name = f.getName().toLowerCase();
          int d = name.lastIndexOf('.');
          String mime = d >= 0 ? MimeTypeMap.getSingleton().getMimeTypeFromExtension(name.substring(d + 1)) : null;
          if (mime == null) mime = "audio/mpeg";
          h.put("Content-Length", String.valueOf(en - s + 1));
          if (part) h.put("Content-Range", "bytes " + s + "-" + en + "/" + len);
          InputStream is = new Lim(new FileInputStream(f), s, en - s + 1);
          return new WebResourceResponse(mime, null, part ? 206 : 200, part ? "Partial Content" : "OK", h, is);
        }
      }
    } catch (Exception ex) {
    }
    return super.shouldInterceptRequest(view, req);
  }
}
