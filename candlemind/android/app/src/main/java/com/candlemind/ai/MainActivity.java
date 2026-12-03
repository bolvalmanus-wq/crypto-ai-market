package com.candlemind.ai;

import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.net.Uri;
import android.os.Bundle;
import android.util.Base64;
import android.widget.EditText;
import android.widget.TextView;
import android.widget.Toast;
import android.content.Intent;

import androidx.appcompat.app.AppCompatActivity;

import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.io.ByteArrayOutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public class MainActivity extends AppCompatActivity {
    private static final String PREFS = "candlemind";
    private static final String DEFAULT_API_URL = "https://candlemind-ai.bolvalmanus.workers.dev";
    private static final int MAX_IMAGE_BYTES = 8 * 1024 * 1024;
    private EditText websiteUrl;
    private TextView resultStatus;
    private final ExecutorService network = Executors.newSingleThreadExecutor();

    @Override protected void onCreate(Bundle state) {
        super.onCreate(state);
        setContentView(R.layout.activity_main);
        websiteUrl = findViewById(R.id.websiteUrl);
        resultStatus = findViewById(R.id.resultStatus);
        String savedUrl = getSharedPreferences(PREFS, MODE_PRIVATE).getString("url", DEFAULT_API_URL);
        websiteUrl.setText(savedUrl.isEmpty() ? DEFAULT_API_URL : savedUrl);
        handleShareIntent(getIntent());
    }

    @Override protected void onNewIntent(Intent intent) {
        super.onNewIntent(intent);
        setIntent(intent);
        handleShareIntent(intent);
    }

    private void handleShareIntent(Intent intent) {
        if (intent == null || !Intent.ACTION_SEND.equals(intent.getAction())) return;
        String type = intent.getType();
        if (type == null || !type.startsWith("image/")) {
            showStatus("শুধু Screenshot বা ছবি Share করুন।");
            return;
        }
        Uri imageUri;
        if (android.os.Build.VERSION.SDK_INT >= 33) {
            imageUri = intent.getParcelableExtra(Intent.EXTRA_STREAM, Uri.class);
        } else {
            imageUri = intent.getParcelableExtra(Intent.EXTRA_STREAM);
        }
        if (imageUri == null) {
            showStatus("শেয়ার করা ছবিটি পাওয়া যায়নি। আবার Share করুন।");
            return;
        }
        String url = websiteUrl.getText().toString().trim();
        if (!url.startsWith("https://")) {
            showStatus("সঠিক HTTPS API Server URL দিন।");
            return;
        }
        getSharedPreferences(PREFS, MODE_PRIVATE).edit().putString("url", url).apply();
        showStatus("Screenshot প্রস্তুত হচ্ছে এবং AI-তে পাঠানো হচ্ছে…");
        Uri finalUri = imageUri;
        network.execute(() -> analyzeSharedImage(finalUri, url));
    }

    private void analyzeSharedImage(Uri uri, String apiUrl) {
        Bitmap bitmap = null;
        try {
            try (InputStream input = getContentResolver().openInputStream(uri)) {
                if (input == null) throw new IllegalStateException("ছবিটি পড়া যাচ্ছে না।");
                bitmap = BitmapFactory.decodeStream(input);
            }
            if (bitmap == null) throw new IllegalArgumentException("ছবির ফরম্যাট সমর্থিত নয়।");
            Bitmap scaled = bitmap;
            if (bitmap.getWidth() > 1600) {
                int newWidth = 1600;
                int newHeight = Math.max(1, Math.round(bitmap.getHeight() * (newWidth / (float) bitmap.getWidth())));
                scaled = Bitmap.createScaledBitmap(bitmap, newWidth, newHeight, true);
            }
            ByteArrayOutputStream output = new ByteArrayOutputStream();
            scaled.compress(Bitmap.CompressFormat.JPEG, 82, output);
            if (scaled != bitmap) scaled.recycle();
            bitmap.recycle();
            bitmap = null;
            byte[] imageBytes = output.toByteArray();
            if (imageBytes.length == 0 || imageBytes.length > MAX_IMAGE_BYTES) {
                throw new IllegalArgumentException("ছবিটি ৮ MB-এর বেশি। ছোট Screenshot পাঠান।");
            }
            JSONObject body = new JSONObject();
            body.put("image", Base64.encodeToString(imageBytes, Base64.NO_WRAP));
            body.put("mimeType", "image/jpeg");
            JSONObject result = postJson(apiUrl, body);
            String signal = result.optString("signal", "WAIT");
            String reason = result.optString("reason", "কারণ পাওয়া যায়নি।");
            showStatus("বিশ্লেষণ: " + signal + "\n" + reason);
        } catch (Exception e) {
            showStatus("বিশ্লেষণ ব্যর্থ: " + (e.getMessage() == null ? "অজানা সমস্যা" : e.getMessage()));
        } finally {
            if (bitmap != null && !bitmap.isRecycled()) bitmap.recycle();
        }
    }

    private JSONObject postJson(String apiUrl, JSONObject body) throws Exception {
        String endpoint = apiUrl.replaceAll("/+$", "");
        if (!endpoint.endsWith("/analyze")) endpoint += "/analyze";
        HttpURLConnection connection = (HttpURLConnection) new URL(endpoint).openConnection();
        try {
            connection.setRequestMethod("POST");
            connection.setDoOutput(true);
            connection.setConnectTimeout(20000);
            connection.setReadTimeout(60000);
            connection.setRequestProperty("Content-Type", "application/json; charset=UTF-8");
            connection.setRequestProperty("X-App-Token", BuildConfig.APP_TOKEN);
            byte[] bytes = body.toString().getBytes("UTF-8");
            connection.setFixedLengthStreamingMode(bytes.length);
            try (OutputStream stream = connection.getOutputStream()) { stream.write(bytes); }
            int code = connection.getResponseCode();
            InputStream responseStream = code >= 200 && code < 300
                ? connection.getInputStream() : connection.getErrorStream();
            if (responseStream == null) throw new IllegalStateException("Server HTTP " + code);
            ByteArrayOutputStream responseBytes = new ByteArrayOutputStream();
            try (InputStream stream = responseStream) {
                byte[] buffer = new byte[4096];
                int count;
                while ((count = stream.read(buffer)) != -1) {
                    responseBytes.write(buffer, 0, count);
                    if (responseBytes.size() > 1024 * 1024) throw new IllegalStateException("Server response অতিরিক্ত বড়।");
                }
            }
            JSONObject json = new JSONObject(responseBytes.toString("UTF-8"));
            if (code < 200 || code >= 300 || !json.optBoolean("success", false)) {
                throw new IllegalStateException(json.optString("error", "HTTP " + code));
            }
            return json;
        } finally {
            connection.disconnect();
        }
    }

    private void showStatus(String message) {
        runOnUiThread(() -> {
            if (resultStatus != null) resultStatus.setText(message);
        });
    }

    @Override protected void onDestroy() {
        network.shutdown();
        super.onDestroy();
    }
}