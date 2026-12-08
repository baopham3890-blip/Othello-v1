package com.egaroucid.mobile;

import android.annotation.SuppressLint;
import android.app.Activity;
import android.content.Intent;
import android.content.res.AssetManager;
import android.graphics.Color;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.webkit.JavascriptInterface;
import android.webkit.WebChromeClient;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.widget.Toast;
import android.window.OnBackInvokedDispatcher;

import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicInteger;

public class MainActivity extends Activity {
    private static final int REQ_PICK_BOOK = 1001;

    private WebView webView;
    private final ExecutorService engineExecutor = Executors.newSingleThreadExecutor();
    private final AtomicInteger latestReqId = new AtomicInteger(0);
    private volatile String engineStatus = "LOADING";
    private long lastBackPressMs = 0L;

    @SuppressLint("SetJavaScriptEnabled")
    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        webView = new WebView(this);
        webView.setBackgroundColor(Color.parseColor("#071510"));
        WebSettings ws = webView.getSettings();
        ws.setJavaScriptEnabled(true);
        ws.setDomStorageEnabled(true);
        ws.setDatabaseEnabled(true);
        ws.setAllowFileAccess(true);
        ws.setBuiltInZoomControls(false);
        ws.setDisplayZoomControls(false);

        webView.setWebChromeClient(new WebChromeClient());
        webView.setWebViewClient(new WebViewClient());
        webView.addJavascriptInterface(new AndroidNativeBridge(), "EgaroucidBridge");

        setContentView(webView);
        webView.loadUrl("file:///android_asset/index.html");

        engineExecutor.execute(this::initEgaroucidResources);

        if (Build.VERSION.SDK_INT >= 33) {
            getOnBackInvokedDispatcher().registerOnBackInvokedCallback(
                OnBackInvokedDispatcher.PRIORITY_DEFAULT,
                this::handleBackAction
            );
        }
    }

    private void initEgaroucidResources() {
        try {
            File outDir = new File(getFilesDir(), "engine");
            if (!outDir.exists() && !outDir.mkdirs()) {
                engineStatus = "ERR:mkdir_failed";
                notifyStatus();
                return;
            }
            AssetManager am = getAssets();
            String[] files = am.list("engine");
            if (files != null) {
                byte[] buf = new byte[65536];
                for (String name : files) {
                    if (name.startsWith(".")) continue;
                    File target = new File(outDir, name);
                    if (target.exists() && target.length() > 0) {
                        continue;
                    }
                    try (InputStream in = am.open("engine/" + name);
                         FileOutputStream out = new FileOutputStream(target)) {
                        int n;
                        while ((n = in.read(buf)) > 0) {
                            out.write(buf, 0, n);
                        }
                    }
                }
            }
            String res = NativeEngine.nativeInit(outDir.getAbsolutePath());
            engineStatus = "OK".equals(res) ? "READY" : res;
        } catch (Throwable t) {
            engineStatus = "ERR:" + t.getMessage();
        }
        notifyStatus();
    }

    private void notifyStatus() {
        if (webView != null) {
            final String safe = engineStatus.replace("\\", "\\\\").replace("\"", "\\\"");
            webView.post(() -> {
                if (webView != null) {
                    webView.evaluateJavascript("if(window.__onEgaroucidStatus) window.__onEgaroucidStatus(\"" + safe + "\");", null);
                }
            });
        }
    }

    @Override
    protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (requestCode == REQ_PICK_BOOK && resultCode == RESULT_OK && data != null && data.getData() != null) {
            final Uri uri = data.getData();
            engineExecutor.execute(() -> {
                try {
                    File outDir = new File(getFilesDir(), "engine");
                    if (!outDir.exists()) outDir.mkdirs();
                    File bookFile = new File(outDir, "book.egbk3");
                    byte[] buf = new byte[65536];
                    try (InputStream in = getContentResolver().openInputStream(uri);
                         FileOutputStream out = new FileOutputStream(bookFile)) {
                        if (in == null) throw new IllegalStateException("Không đọc được file");
                        int n;
                        while ((n = in.read(buf)) > 0) {
                            out.write(buf, 0, n);
                        }
                    }
                    runOnUiThread(() -> {
                        Toast.makeText(MainActivity.this, "Đã nạp Book mới! Đang khởi động lại app...", Toast.LENGTH_LONG).show();
                        restartAppProcess();
                    });
                } catch (Throwable t) {
                    runOnUiThread(() -> Toast.makeText(MainActivity.this, "Lỗi nạp Book: " + t.getMessage(), Toast.LENGTH_LONG).show());
                }
            });
        }
    }

    private void restartAppProcess() {
        Intent intent = getPackageManager().getLaunchIntentForPackage(getPackageName());
        if (intent != null) {
            intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK);
            startActivity(intent);
        }
        Runtime.getRuntime().exit(0);
    }

    private void handleBackAction() {
        if (webView != null && webView.canGoBack()) {
            webView.goBack();
            return;
        }
        long now = System.currentTimeMillis();
        if (now - lastBackPressMs < 2000L) {
            finish();
        } else {
            lastBackPressMs = now;
            Toast.makeText(MainActivity.this, "Nhấn Back lần nữa để thoát", Toast.LENGTH_SHORT).show();
        }
    }

    @Override
    @SuppressWarnings("deprecation")
    public void onBackPressed() {
        if (Build.VERSION.SDK_INT < 33) {
            handleBackAction();
        } else {
            super.onBackPressed();
        }
    }

    @Override
    protected void onDestroy() {
        latestReqId.incrementAndGet();
        engineExecutor.shutdownNow();
        if (webView != null) {
            webView.destroy();
        }
        super.onDestroy();
    }

    private static int[] parseBoard(String boardCsv) {
        String[] parts = boardCsv.split(",");
        int[] board = new int[64];
        for (int i = 0; i < 64 && i < parts.length; i++) {
            try {
                board[i] = Integer.parseInt(parts[i].trim());
            } catch (NumberFormatException ignored) {
                board[i] = 0;
            }
        }
        return board;
    }

    private class AndroidNativeBridge {
        @JavascriptInterface
        public String getStatus() {
            return engineStatus;
        }

        @JavascriptInterface
        public String getBookInfo() {
            File f = new File(new File(getFilesDir(), "engine"), "book.egbk3");
            if (!f.exists()) return "Chưa có book.egbk3";
            double mb = f.length() / (1024.0 * 1024.0);
            return String.format(java.util.Locale.US, "book.egbk3 (%.2f MB)", mb);
        }

        @JavascriptInterface
        public void pickBookFile() {
            runOnUiThread(() -> {
                Intent intent = new Intent(Intent.ACTION_OPEN_DOCUMENT);
                intent.addCategory(Intent.CATEGORY_OPENABLE);
                intent.setType("*/*");
                startActivityForResult(intent, REQ_PICK_BOOK);
            });
        }

        @JavascriptInterface
        public void restoreDefaultBook() {
            engineExecutor.execute(() -> {
                try {
                    File outDir = new File(getFilesDir(), "engine");
                    File bookFile = new File(outDir, "book.egbk3");
                    byte[] buf = new byte[65536];
                    try (InputStream in = getAssets().open("engine/book.egbk3");
                         FileOutputStream out = new FileOutputStream(bookFile)) {
                        int n;
                        while ((n = in.read(buf)) > 0) {
                            out.write(buf, 0, n);
                        }
                    }
                    runOnUiThread(() -> {
                        Toast.makeText(MainActivity.this, "Đã khôi phục Book gốc! Đang khởi động lại...", Toast.LENGTH_SHORT).show();
                        restartAppProcess();
                    });
                } catch (Throwable t) {
                    runOnUiThread(() -> Toast.makeText(MainActivity.this, "Không tìm thấy Book gốc trong APK", Toast.LENGTH_SHORT).show());
                }
            });
        }

        @JavascriptInterface
        public void cancelSearch() {
            latestReqId.incrementAndGet();
        }

        @JavascriptInterface
        public void searchAsync(int reqId, String boardCsv, int turn, int level, int useBook, int bookAcc, int useMultiThread) {
            latestReqId.set(reqId);
            engineExecutor.execute(() -> {
                if (reqId != latestReqId.get()) return;
                if (!"READY".equals(engineStatus)) {
                    initEgaroucidResources();
                }
                if (!"READY".equals(engineStatus)) {
                    final String errJson = "{\"ok\":false,\"error\":\"" + engineStatus.replace("\"", "'") + "\"}";
                    postJs("window.__onEgaroucidResult(" + reqId + "," + errJson + ")", reqId);
                    return;
                }
                final String json = NativeEngine.nativeSearch(parseBoard(boardCsv), turn, level, useBook, bookAcc, useMultiThread);
                postJs("window.__onEgaroucidResult(" + reqId + "," + json + ")", reqId);
            });
        }

        @JavascriptInterface
        public void analyzeAllAsync(int reqId, String boardCsv, int turn, int level, int useBook, int bookAcc, int useMultiThread) {
            latestReqId.set(reqId);
            engineExecutor.execute(() -> {
                if (reqId != latestReqId.get()) return;
                if (!"READY".equals(engineStatus)) {
                    initEgaroucidResources();
                }
                if (!"READY".equals(engineStatus)) {
                    final String errJson = "{\"ok\":false,\"error\":\"" + engineStatus.replace("\"", "'") + "\"}";
                    postJs("window.__onEgaroucidAll(" + reqId + "," + errJson + ")", reqId);
                    return;
                }
                final String json = NativeEngine.nativeAnalyzeAll(parseBoard(boardCsv), turn, level, useBook, bookAcc, useMultiThread);
                postJs("window.__onEgaroucidAll(" + reqId + "," + json + ")", reqId);
            });
        }

        private void postJs(String js, int reqId) {
            if (reqId != latestReqId.get() || webView == null) return;
            webView.post(() -> {
                if (reqId == latestReqId.get() && webView != null) {
                    webView.evaluateJavascript(js, null);
                }
            });
        }
    }
}
