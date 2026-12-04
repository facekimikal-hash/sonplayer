package com.sonplayer.app;

import android.webkit.MimeTypeMap;
import java.io.BufferedOutputStream;
import java.io.BufferedReader;
import java.io.File;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.io.RandomAccessFile;
import java.net.InetAddress;
import java.net.ServerSocket;
import java.net.Socket;
import java.net.URLDecoder;
import java.security.SecureRandom;
import java.util.HashMap;
import java.util.Map;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public class SonServer {
  static int port = 0;
  static String token = "";
  static ServerSocket ss;
  static final ExecutorService ex = Executors.newCachedThreadPool();

  static synchronized void start() {
    if (ss != null) return;
    try {
      ss = new ServerSocket(0, 50, InetAddress.getByName("127.0.0.1"));
      port = ss.getLocalPort();
      byte[] b = new byte[16];
      new SecureRandom().nextBytes(b);
      StringBuilder sb = new StringBuilder();
      for (byte x : b) sb.append(String.format("%02x", x));
      token = sb.toString();
      Thread t = new Thread(() -> {
        while (true) {
          try {
            final Socket s = ss.accept();
            ex.execute(() -> handle(s));
          } catch (IOException e) {
            break;
          }
        }
      });
      t.setDaemon(true);
      t.start();
    } catch (Exception e) {
      ss = null;
      port = 0;
    }
  }

  static void head(OutputStream o, int code, String msg, String mime, long len, String cr) throws IOException {
    StringBuilder h = new StringBuilder("HTTP/1.1 " + code + " " + msg + "\r\n");
    h.append("Access-Control-Allow-Origin: *\r\n");
    h.append("Access-Control-Allow-Headers: Range\r\n");
    h.append("Accept-Ranges: bytes\r\n");
    h.append("Connection: close\r\n");
    if (mime != null) h.append("Content-Type: " + mime + "\r\n");
    h.append("Content-Length: " + len + "\r\n");
    if (cr != null) h.append("Content-Range: " + cr + "\r\n");
    h.append("\r\n");
    o.write(h.toString().getBytes("ISO-8859-1"));
  }

  static Map<String, String> query(String target) throws Exception {
    Map<String, String> m = new HashMap<>();
    int q = target.indexOf('?');
    if (q < 0) return m;
    for (String kv : target.substring(q + 1).split("&")) {
      int e = kv.indexOf('=');
      if (e > 0) m.put(kv.substring(0, e), URLDecoder.decode(kv.substring(e + 1), "UTF-8"));
    }
    return m;
  }

  static void handle(Socket s) {
    try {
      s.setSoTimeout(20000);
      BufferedReader r = new BufferedReader(new InputStreamReader(s.getInputStream(), "ISO-8859-1"));
      String line = r.readLine();
      if (line == null) {
        s.close();
        return;
      }
      String[] rl = line.split(" ");
      String range = null;
      String h;
      while ((h = r.readLine()) != null && !h.isEmpty()) {
        if (h.toLowerCase().startsWith("range:")) range = h.substring(6).trim();
      }
      OutputStream o = new BufferedOutputStream(s.getOutputStream());
      if (rl.length < 2) {
        s.close();
        return;
      }
      if ("OPTIONS".equals(rl[0])) {
        head(o, 204, "No Content", null, 0, null);
        o.flush();
        s.close();
        return;
      }
      Map<String, String> q = query(rl[1]);
      String p = q.get("p");
      if (!token.equals(q.get("t")) || p == null) {
        head(o, 403, "Forbidden", null, 0, null);
        o.flush();
        s.close();
        return;
      }
      File f = new File(p);
      if (!f.isFile() || !f.canRead()) {
        head(o, 404, "Not Found", null, 0, null);
        o.flush();
        s.close();
        return;
      }
      long len = f.length();
      long st = 0;
      long en = len - 1;
      boolean part = false;
      if (range != null && range.startsWith("bytes=")) {
        String[] a = range.substring(6).split(",")[0].trim().split("-", -1);
        if (a[0].isEmpty()) {
          st = Math.max(0, len - Long.parseLong(a[1]));
        } else {
          st = Long.parseLong(a[0]);
          if (a.length > 1 && !a[1].isEmpty()) en = Math.min(len - 1, Long.parseLong(a[1]));
        }
        part = true;
      }
      if (st >= len || en < st) {
        head(o, 416, "Range Not Satisfiable", null, 0, "bytes */" + len);
        o.flush();
        s.close();
        return;
      }
      String name = f.getName().toLowerCase();
      int d = name.lastIndexOf('.');
      String mime = d >= 0 ? MimeTypeMap.getSingleton().getMimeTypeFromExtension(name.substring(d + 1)) : null;
      if (mime == null) mime = "audio/mpeg";
      long total = en - st + 1;
      head(o, part ? 206 : 200, part ? "Partial Content" : "OK", mime, total, part ? "bytes " + st + "-" + en + "/" + len : null);
      if (!"HEAD".equals(rl[0])) {
        try (RandomAccessFile raf = new RandomAccessFile(f, "r")) {
          raf.seek(st);
          byte[] buf = new byte[65536];
          long left = total;
          while (left > 0) {
            int n = raf.read(buf, 0, (int) Math.min((long) buf.length, left));
            if (n < 0) break;
            o.write(buf, 0, n);
            left -= n;
          }
        }
      }
      o.flush();
      s.close();
    } catch (Exception e) {
      try {
        s.close();
      } catch (Exception e2) {
      }
    }
  }
}
