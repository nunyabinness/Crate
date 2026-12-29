package app.crate.player;

import android.app.Activity;
import android.content.Intent;
import android.net.Uri;
import android.os.Bundle;
import android.webkit.*;
import java.io.*;
import java.nio.charset.StandardCharsets;

public class MainActivity extends Activity {
  private ValueCallback<Uri[]> picker;
  static WebView web;
  static void send(String c) { if (web != null) web.post(() -> web.evaluateJavascript("cmd('" + c + "')", null)); }

  @Override protected void onCreate(Bundle b) {
    super.onCreate(b);
    if (android.os.Build.VERSION.SDK_INT >= 33) requestPermissions(new String[]{"android.permission.POST_NOTIFICATIONS"}, 2);
    WebView w = new WebView(this);
    web = w;
    w.addJavascriptInterface(new Object() {
      @JavascriptInterface public void update(String t, String a, boolean playing, int pos, int dur, String art) {
        startForegroundService(new Intent(MainActivity.this, PlayerService.class).putExtra("t", t).putExtra("a", a)
            .putExtra("on", playing).putExtra("pos", pos).putExtra("dur", dur).putExtra("art", art));
      }
    }, "Native");
    setContentView(w);
    w.getSettings().setJavaScriptEnabled(true);
    w.getSettings().setDomStorageEnabled(true);
    w.getSettings().setMediaPlaybackRequiresUserGesture(false);
    w.setWebViewClient(new WebViewClient() {
      @Override public WebResourceResponse shouldInterceptRequest(WebView v, WebResourceRequest r) {
        String host = String.valueOf(r.getUrl().getHost());
        if (!host.endsWith("mzstatic.com") && !host.startsWith("audio-ssl")) return null;
        try {
          java.net.URLConnection c = new java.net.URL(r.getUrl().toString()).openConnection();
          java.util.Map<String, String> h = java.util.Collections.singletonMap("Access-Control-Allow-Origin", "*");
          return new WebResourceResponse(c.getContentType(), null, 200, "OK", h, c.getInputStream());
        } catch (IOException e) { return null; }
      }
      @Override public boolean shouldOverrideUrlLoading(WebView v, WebResourceRequest r) {
        if (!r.isForMainFrame()) return false;
        startActivity(new Intent(Intent.ACTION_VIEW, r.getUrl()));
        return true;
      }
    });
    w.setWebChromeClient(new WebChromeClient() {
      @Override public boolean onShowFileChooser(WebView v, ValueCallback<Uri[]> cb, FileChooserParams p) {
        if (picker != null) picker.onReceiveValue(null);
        picker = cb;
        Intent i = new Intent(Intent.ACTION_GET_CONTENT).setType("audio/*")
            .addCategory(Intent.CATEGORY_OPENABLE).putExtra(Intent.EXTRA_ALLOW_MULTIPLE, true);
        startActivityForResult(i, 1);
        return true;
      }
    });
    try (InputStream in = getAssets().open("index.html")) {
      ByteArrayOutputStream out = new ByteArrayOutputStream();
      byte[] buf = new byte[8192];
      for (int n; (n = in.read(buf)) > 0; ) out.write(buf, 0, n);
      w.loadDataWithBaseURL("https://crate.local/", new String(out.toByteArray(), StandardCharsets.UTF_8), "text/html", "utf-8", null);
    } catch (IOException e) { throw new RuntimeException(e); }
  }

  @Override protected void onActivityResult(int req, int res, Intent data) {
    if (req != 1 || picker == null) return;
    Uri[] uris = null;
    if (res == RESULT_OK && data != null) {
      if (data.getClipData() != null) {
        uris = new Uri[data.getClipData().getItemCount()];
        for (int i = 0; i < uris.length; i++) uris[i] = data.getClipData().getItemAt(i).getUri();
      } else if (data.getData() != null) uris = new Uri[]{data.getData()};
    }
    picker.onReceiveValue(uris);
    picker = null;
  }

  @Override protected void onDestroy() {
    web = null;
    stopService(new Intent(this, PlayerService.class));
    super.onDestroy();
  }

  @Override public void onBackPressed() { moveTaskToBack(true); }
}
