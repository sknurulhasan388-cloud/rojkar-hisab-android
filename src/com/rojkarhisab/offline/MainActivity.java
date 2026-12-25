package com.rojkarhisab.offline;

import android.annotation.SuppressLint;
import android.app.Activity;
import android.content.ClipData;
import android.content.Intent;
import android.content.res.Configuration;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Color;
import android.graphics.Insets;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.util.Base64;
import android.view.View;
import android.view.Window;
import android.view.WindowInsets;
import android.view.WindowInsetsController;
import android.webkit.JavascriptInterface;
import android.webkit.WebChromeClient;
import android.webkit.WebResourceRequest;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.widget.FrameLayout;
import android.widget.Toast;

import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.util.LinkedHashSet;

public class MainActivity extends Activity {

    private static final String APP_URL = "file:///android_asset/index.html";
    private static final String EXPENSES_FILE = "expenses.json";

    private static final int REQ_EXPORT_CSV = 1001;
    private static final int REQ_EXPORT_JSON = 1002;
    private static final int REQ_IMPORT_JSON = 1003;

    private FrameLayout rootContainer;
    private WebView webView;
    private boolean pageLoaded = false;
    private String pendingShareText = null;
    private String pendingShareImageDataUrl = null;
    private String pendingExportContent = null;
    private String pendingExportDoneMsg = null;

    @SuppressLint({"SetJavaScriptEnabled", "AddJavascriptInterface"})
    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        rootContainer = new FrameLayout(this);
        webView = new WebView(this);
        rootContainer.addView(webView, new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.MATCH_PARENT
        ));
        setContentView(rootContainer);

        applySystemBarAppearance();
        applyEdgeToEdgeInsets();

        WebSettings settings = webView.getSettings();
        settings.setJavaScriptEnabled(true);
        settings.setDomStorageEnabled(true);
        settings.setDatabaseEnabled(true);
        settings.setAllowFileAccess(true);
        settings.setAllowContentAccess(false);
        settings.setAllowFileAccessFromFileURLs(false);
        settings.setAllowUniversalAccessFromFileURLs(false);
        settings.setBlockNetworkLoads(true);
        settings.setBlockNetworkImage(true);
        settings.setMixedContentMode(WebSettings.MIXED_CONTENT_NEVER_ALLOW);
        settings.setSupportZoom(false);
        settings.setBuiltInZoomControls(false);
        settings.setDisplayZoomControls(false);
        settings.setUseWideViewPort(true);
        settings.setLoadWithOverviewMode(true);
        settings.setCacheMode(WebSettings.LOAD_NO_CACHE);

        webView.setOverScrollMode(View.OVER_SCROLL_NEVER);
        webView.setWebChromeClient(new WebChromeClient());
        webView.addJavascriptInterface(new OfflineBridge(), "AndroidBridge");

        webView.setWebViewClient(new WebViewClient() {
            @Override
            public boolean shouldOverrideUrlLoading(WebView view, WebResourceRequest request) {
                String url = request.getUrl() != null ? request.getUrl().toString() : "";
                return !url.startsWith("file:///android_asset/");
            }

            @SuppressWarnings("deprecation")
            @Override
            public boolean shouldOverrideUrlLoading(WebView view, String url) {
                return url == null || !url.startsWith("file:///android_asset/");
            }

            @Override
            public void onPageFinished(WebView view, String url) {
                super.onPageFinished(view, url);
                pageLoaded = true;
                flushPendingShare();
            }
        });

        captureShareIntent(getIntent());
        webView.loadUrl(APP_URL);
    }

    @Override
    protected void onNewIntent(Intent intent) {
        super.onNewIntent(intent);
        setIntent(intent);
        captureShareIntent(intent);
        if (pageLoaded) {
            flushPendingShare();
        }
    }

    @Override
    public void onConfigurationChanged(Configuration newConfig) {
        super.onConfigurationChanged(newConfig);
        applySystemBarAppearance();
    }

    private boolean isDarkMode() {
        int mask = getResources().getConfiguration().uiMode & Configuration.UI_MODE_NIGHT_MASK;
        return mask == Configuration.UI_MODE_NIGHT_YES;
    }

    @SuppressWarnings("deprecation")
    private void applySystemBarAppearance() {
        boolean dark = isDarkMode();
        int topColor = dark ? Color.parseColor("#0d4a46") : Color.parseColor("#115e59");
        int bottomColor = dark ? Color.parseColor("#132120") : Color.parseColor("#ffffff");
        int bgColor = dark ? Color.parseColor("#0b1413") : Color.parseColor("#f4f7f6");

        rootContainer.setBackgroundColor(topColor);
        webView.setBackgroundColor(bgColor);

        Window window = getWindow();
        if (window == null) return;
        window.setStatusBarColor(topColor);
        window.setNavigationBarColor(bottomColor);

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            WindowInsetsController controller = window.getInsetsController();
            if (controller != null) {
                controller.setSystemBarsAppearance(0, WindowInsetsController.APPEARANCE_LIGHT_STATUS_BARS);
                int lightNav = dark ? 0 : WindowInsetsController.APPEARANCE_LIGHT_NAVIGATION_BARS;
                controller.setSystemBarsAppearance(lightNav, WindowInsetsController.APPEARANCE_LIGHT_NAVIGATION_BARS);
            }
        } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            int flags = window.getDecorView().getSystemUiVisibility();
            flags &= ~View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR;
            if (!dark) {
                flags |= View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR;
            } else {
                flags &= ~View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR;
            }
            window.getDecorView().setSystemUiVisibility(flags);
        }
    }

    @SuppressWarnings("deprecation")
    private void applyEdgeToEdgeInsets() {
        rootContainer.setOnApplyWindowInsetsListener((v, windowInsets) -> {
            int top;
            int bottom;
            int left;
            int right;
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                Insets bars = windowInsets.getInsets(WindowInsets.Type.systemBars() | WindowInsets.Type.displayCutout());
                Insets ime = windowInsets.getInsets(WindowInsets.Type.ime());
                top = bars.top;
                left = bars.left;
                right = bars.right;
                bottom = Math.max(bars.bottom, ime.bottom);
            } else {
                top = windowInsets.getSystemWindowInsetTop();
                left = windowInsets.getSystemWindowInsetLeft();
                right = windowInsets.getSystemWindowInsetRight();
                bottom = windowInsets.getSystemWindowInsetBottom();
            }
            v.setPadding(left, top, right, bottom);
            return windowInsets;
        });
    }

    private void addUniqueTextPart(LinkedHashSet<String> parts, CharSequence cs) {
        if (cs == null) return;
        String s = cs.toString().trim();
        if (!s.isEmpty()) {
            parts.add(s);
        }
    }

    @SuppressWarnings("deprecation")
    private void captureShareIntent(Intent intent) {
        if (intent == null) return;
        String action = intent.getAction();
        if (!Intent.ACTION_SEND.equals(action)) return;

        String type = intent.getType();
        LinkedHashSet<String> textParts = new LinkedHashSet<>();

        // Gather text from all common fields used by PhonePe / GPay / Paytm / BHIM / SMS apps
        addUniqueTextPart(textParts, intent.getCharSequenceExtra(Intent.EXTRA_SUBJECT));
        addUniqueTextPart(textParts, intent.getCharSequenceExtra(Intent.EXTRA_TEXT));
        addUniqueTextPart(textParts, intent.getCharSequenceExtra(Intent.EXTRA_TITLE));

        Uri imageUri = null;
        if (type != null && type.startsWith("image/")) {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                imageUri = intent.getParcelableExtra(Intent.EXTRA_STREAM, Uri.class);
            } else {
                imageUri = intent.getParcelableExtra(Intent.EXTRA_STREAM);
            }
        }

        // Also inspect ClipData (some UPI apps place shared text or image URI only in ClipData)
        ClipData clip = intent.getClipData();
        if (clip != null) {
            for (int i = 0; i < clip.getItemCount(); i++) {
                ClipData.Item item = clip.getItemAt(i);
                if (item == null) continue;
                addUniqueTextPart(textParts, item.getText());
                if (imageUri == null && type != null && type.startsWith("image/") && item.getUri() != null) {
                    imageUri = item.getUri();
                }
            }
        }

        if (!textParts.isEmpty()) {
            StringBuilder sb = new StringBuilder();
            for (String part : textParts) {
                if (sb.length() > 0) sb.append('\n');
                sb.append(part);
            }
            pendingShareText = sb.toString();
        } else {
            pendingShareText = null;
        }

        if (imageUri != null) {
            pendingShareImageDataUrl = loadScaledImageDataUrl(imageUri);
        } else {
            pendingShareImageDataUrl = null;
        }

        // Clear action/extras so rotation or process recreation won't re-add the expense
        intent.setAction(Intent.ACTION_MAIN);
        intent.removeExtra(Intent.EXTRA_TEXT);
        intent.removeExtra(Intent.EXTRA_SUBJECT);
        intent.removeExtra(Intent.EXTRA_TITLE);
        intent.removeExtra(Intent.EXTRA_STREAM);
        intent.setClipData(null);
    }

    private String loadScaledImageDataUrl(Uri uri) {
        try {
            // Pass 1: measure dimensions safely without loading full bitmap into RAM
            BitmapFactory.Options bounds = new BitmapFactory.Options();
            bounds.inJustDecodeBounds = true;
            try (InputStream in = getContentResolver().openInputStream(uri)) {
                if (in == null) return null;
                BitmapFactory.decodeStream(in, null, bounds);
            }
            if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null;

            int maxDim = 900;
            int sample = 1;
            int longest = Math.max(bounds.outWidth, bounds.outHeight);
            while (longest / sample > maxDim) {
                sample *= 2;
            }

            // Pass 2: decode downsampled bitmap
            BitmapFactory.Options opts = new BitmapFactory.Options();
            opts.inSampleSize = sample;
            Bitmap bitmap;
            try (InputStream in = getContentResolver().openInputStream(uri)) {
                if (in == null) return null;
                bitmap = BitmapFactory.decodeStream(in, null, opts);
            }
            if (bitmap == null) return null;

            // Fine-scale if still slightly above maxDim
            int w = bitmap.getWidth();
            int h = bitmap.getHeight();
            if (Math.max(w, h) > maxDim) {
                float ratio = (float) maxDim / (float) Math.max(w, h);
                int nw = Math.max(1, Math.round(w * ratio));
                int nh = Math.max(1, Math.round(h * ratio));
                Bitmap scaled = Bitmap.createScaledBitmap(bitmap, nw, nh, true);
                if (scaled != bitmap) bitmap.recycle();
                bitmap = scaled;
            }

            ByteArrayOutputStream bos = new ByteArrayOutputStream();
            bitmap.compress(Bitmap.CompressFormat.JPEG, 78, bos);
            bitmap.recycle();
            String b64 = Base64.encodeToString(bos.toByteArray(), Base64.NO_WRAP);
            return "data:image/jpeg;base64," + b64;
        } catch (Exception e) {
            return null;
        }
    }

    private void flushPendingShare() {
        String text = pendingShareText;
        String imgUrl = pendingShareImageDataUrl;
        pendingShareText = null;
        pendingShareImageDataUrl = null;

        if (imgUrl != null && !imgUrl.isEmpty()) {
            final String qImg = JSONObject.quote(imgUrl);
            final String qTxt = JSONObject.quote(text != null ? text : "");
            runOnUiThread(() -> webView.evaluateJavascript(
                    "window.onAndroidShareImage && window.onAndroidShareImage(" + qImg + ", " + qTxt + ");", null));
        } else if (text != null && !text.isEmpty()) {
            dispatchShareToWeb(text);
        }
    }

    private void dispatchShareToWeb(final String text) {
        final String quoted = JSONObject.quote(text);
        runOnUiThread(() -> webView.evaluateJavascript("window.onAndroidShare && window.onAndroidShare(" + quoted + ");", null));
    }

    private void showWebMessage(final String message) {
        final String quoted = JSONObject.quote(message);
        runOnUiThread(() -> {
            if (pageLoaded) {
                webView.evaluateJavascript("window.onAndroidMessage && window.onAndroidMessage(" + quoted + ");", null);
            } else {
                Toast.makeText(MainActivity.this, message, Toast.LENGTH_SHORT).show();
            }
        });
    }

    @SuppressWarnings("deprecation")
    @Override
    public void onBackPressed() {
        if (pageLoaded && webView != null) {
            webView.evaluateJavascript("window.onAndroidBackPressed ? window.onAndroidBackPressed() : false;", value -> {
                if (!"true".equals(value)) {
                    MainActivity.super.onBackPressed();
                }
            });
        } else {
            super.onBackPressed();
        }
    }

    @Override
    protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (resultCode != RESULT_OK || data == null || data.getData() == null) {
            if (requestCode == REQ_EXPORT_CSV || requestCode == REQ_EXPORT_JSON) {
                pendingExportContent = null;
                pendingExportDoneMsg = null;
            }
            return;
        }

        Uri uri = data.getData();
        if (requestCode == REQ_EXPORT_CSV || requestCode == REQ_EXPORT_JSON) {
            String content = pendingExportContent;
            String doneMsg = pendingExportDoneMsg;
            pendingExportContent = null;
            pendingExportDoneMsg = null;
            if (content == null) return;
            try (OutputStream out = getContentResolver().openOutputStream(uri)) {
                if (out == null) throw new IllegalStateException("Cannot open output stream");
                out.write(content.getBytes(StandardCharsets.UTF_8));
                out.flush();
                showWebMessage(doneMsg != null ? doneMsg : "ফাইল সেভ হয়েছে");
            } catch (Exception e) {
                showWebMessage("ফাইল সেভ করা যায়নি");
            }
        } else if (requestCode == REQ_IMPORT_JSON) {
            try (InputStream in = getContentResolver().openInputStream(uri)) {
                if (in == null) throw new IllegalStateException("Cannot open input stream");
                String content = readAllUtf8(in);
                final String quoted = JSONObject.quote(content);
                runOnUiThread(() -> webView.evaluateJavascript("window.onAndroidJsonImported && window.onAndroidJsonImported(" + quoted + ");", null));
            } catch (Exception e) {
                showWebMessage("JSON ফাইল খোলা যায়নি");
            }
        }
    }

    private String readAllUtf8(InputStream in) throws Exception {
        ByteArrayOutputStream bos = new ByteArrayOutputStream();
        byte[] buf = new byte[4096];
        int len;
        while ((len = in.read(buf)) != -1) {
            bos.write(buf, 0, len);
        }
        return bos.toString(StandardCharsets.UTF_8.name());
    }

    private synchronized String readExpensesFile() {
        File file = new File(getFilesDir(), EXPENSES_FILE);
        if (!file.exists()) return "";
        try (FileInputStream fis = new FileInputStream(file)) {
            return readAllUtf8(fis);
        } catch (Exception e) {
            return "";
        }
    }

    private synchronized void writeExpensesFile(String json) {
        File target = new File(getFilesDir(), EXPENSES_FILE);
        File tmp = new File(getFilesDir(), EXPENSES_FILE + ".tmp");
        try (FileOutputStream fos = new FileOutputStream(tmp)) {
            fos.write((json == null ? "[]" : json).getBytes(StandardCharsets.UTF_8));
            fos.flush();
            fos.getFD().sync();
        } catch (Exception e) {
            return;
        }
        if (tmp.exists()) {
            if (!tmp.renameTo(target)) {
                try (FileOutputStream fos = new FileOutputStream(target)) {
                    fos.write((json == null ? "[]" : json).getBytes(StandardCharsets.UTF_8));
                    fos.flush();
                } catch (Exception ignored) {
                }
                //noinspection ResultOfMethodCallIgnored
                tmp.delete();
            }
        }
    }

    private void startSaveDocument(String filename, String mimeType, String content, int reqCode, String doneMsg) {
        pendingExportContent = content;
        pendingExportDoneMsg = doneMsg;
        Intent intent = new Intent(Intent.ACTION_CREATE_DOCUMENT);
        intent.addCategory(Intent.CATEGORY_OPENABLE);
        intent.setType(mimeType);
        intent.putExtra(Intent.EXTRA_TITLE, filename);
        try {
            startActivityForResult(intent, reqCode);
        } catch (Exception e) {
            pendingExportContent = null;
            pendingExportDoneMsg = null;
            showWebMessage("ফাইল সেভার পাওয়া যায়নি");
        }
    }

    private void startOpenJsonDocument() {
        Intent intent = new Intent(Intent.ACTION_OPEN_DOCUMENT);
        intent.addCategory(Intent.CATEGORY_OPENABLE);
        intent.setType("*/*");
        intent.putExtra(Intent.EXTRA_MIME_TYPES, new String[]{"application/json", "text/plain"});
        try {
            startActivityForResult(intent, REQ_IMPORT_JSON);
        } catch (Exception e) {
            showWebMessage("ফাইল পিকার পাওয়া যায়নি");
        }
    }

    @Override
    protected void onDestroy() {
        if (webView != null) {
            webView.destroy();
            webView = null;
        }
        super.onDestroy();
    }

    public class OfflineBridge {

        @JavascriptInterface
        public String loadExpenses() {
            return readExpensesFile();
        }

        @JavascriptInterface
        public void saveExpenses(String json) {
            writeExpensesFile(json);
        }

        @JavascriptInterface
        public void exportCsv(String filename, String csvContent) {
            runOnUiThread(() -> startSaveDocument(
                    filename,
                    "text/csv",
                    csvContent,
                    REQ_EXPORT_CSV,
                    "CSV ফাইল সেভ হয়েছে"
            ));
        }

        @JavascriptInterface
        public void exportJson(String filename, String jsonContent) {
            runOnUiThread(() -> startSaveDocument(
                    filename,
                    "application/json",
                    jsonContent,
                    REQ_EXPORT_JSON,
                    "JSON ব্যাকআপ সেভ হয়েছে"
            ));
        }

        @JavascriptInterface
        public void importJson() {
            runOnUiThread(MainActivity.this::startOpenJsonDocument);
        }
    }
}
