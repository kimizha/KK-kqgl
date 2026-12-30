package com.kk.dental;

import android.app.Activity;
import android.os.Bundle;
import android.webkit.JavascriptInterface;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.widget.Toast;
import org.json.JSONArray;
import org.json.JSONObject;

public class MainActivity extends Activity {
    private WebView webView;
    private DentalDatabaseHelper database;

    @Override public void onCreate(Bundle state) {
        super.onCreate(state);
        database = new DentalDatabaseHelper(this);
        webView = new WebView(this);
        setContentView(webView);
        WebSettings settings = webView.getSettings();
        settings.setJavaScriptEnabled(true);
        settings.setDomStorageEnabled(true);
        settings.setAllowFileAccess(true);
        settings.setAllowContentAccess(false);
        settings.setMixedContentMode(WebSettings.MIXED_CONTENT_NEVER_ALLOW);
        webView.setWebViewClient(new WebViewClient());
        webView.addJavascriptInterface(new LocalBridge(), "KKLocal");
        webView.loadUrl("file:///android_asset/index.html");
    }

    private class LocalBridge {
        @JavascriptInterface public String listPatients() { return database.list("patients"); }
        @JavascriptInterface public String listAppointments() { return database.list("appointments"); }
        @JavascriptInterface public String listTreatments() { return database.list("treatment_records"); }
        @JavascriptInterface public String save(String table, String json) {
            try { return database.save(table, new JSONObject(json)).toString(); }
            catch (Exception e) { return "{\"ok\":false,\"error\":\"数据格式错误\"}"; }
        }
        @JavascriptInterface public String delete(String table, long id) {
            return database.delete(table, id) ? "{\"ok\":true}" : "{\"ok\":false}";
        }
        @JavascriptInterface public String exportAll() { return database.exportAll(); }
    }

    @Override public void onBackPressed() {
        if (webView != null && webView.canGoBack()) webView.goBack();
        else super.onBackPressed();
    }

    @Override protected void onDestroy() {
        if (webView != null) webView.destroy();
        super.onDestroy();
    }
}
