package com.aqilcomputers.app;

import android.content.ContentValues;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Environment;
import android.provider.MediaStore;
import android.util.Base64;
import android.webkit.JavascriptInterface;

import com.getcapacitor.BridgeActivity;

import java.io.File;
import java.io.FileOutputStream;
import java.io.OutputStream;

public class MainActivity extends BridgeActivity {

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        /* Bills are drawn in the web layer and handed here as base64 PDF.
           A normal <a download> cannot save a blob inside the Capacitor
           WebView, so this bridge writes the file to the device instead. */
        if (getBridge() != null && getBridge().getWebView() != null) {
            getBridge().getWebView().addJavascriptInterface(new NativeBridge(), "AqilNative");
        }
    }

    private class NativeBridge {

        @JavascriptInterface
        public String savePdf(String base64, String name) {
            try {
                if (base64 == null || base64.isEmpty()) return "";
                byte[] bytes = Base64.decode(base64, Base64.DEFAULT);
                if (bytes.length == 0 || bytes.length > 25 * 1024 * 1024) return "";
                String safe = safeName(name);

                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    ContentValues cv = new ContentValues();
                    cv.put(MediaStore.MediaColumns.DISPLAY_NAME, safe);
                    cv.put(MediaStore.MediaColumns.MIME_TYPE, "application/pdf");
                    cv.put(MediaStore.MediaColumns.RELATIVE_PATH, Environment.DIRECTORY_DOWNLOADS);
                    Uri uri = getContentResolver().insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, cv);
                    if (uri == null) return "";
                    OutputStream os = getContentResolver().openOutputStream(uri);
                    if (os == null) return "";
                    try {
                        os.write(bytes);
                    } finally {
                        os.close();
                    }
                    return uri.toString();
                }

                /* Android 7–9: app-specific Downloads folder needs no permission. */
                File dir = getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS);
                if (dir == null) dir = getFilesDir();
                if (!dir.exists() && !dir.mkdirs()) return "";
                File f = new File(dir, safe);
                FileOutputStream fos = new FileOutputStream(f);
                try {
                    fos.write(bytes);
                } finally {
                    fos.close();
                }
                return Uri.fromFile(f).toString();
            } catch (Exception e) {
                return "";
            }
        }

        private String safeName(String name) {
            String s = (name == null || name.trim().isEmpty()) ? "bill.pdf" : name.trim();
            s = s.replaceAll("[^A-Za-z0-9._-]", "_");
            if (s.isEmpty()) s = "bill.pdf";
            if (!s.toLowerCase().endsWith(".pdf")) s = s + ".pdf";
            return s;
        }
    }
}
