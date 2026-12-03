package com.candlemind.ai;

import android.app.*;
import android.content.*;
import android.content.pm.ServiceInfo;
import android.graphics.*;
import android.hardware.display.*;
import android.media.*;
import android.media.projection.*;
import android.os.*;
import android.provider.Settings;
import android.util.Base64;
import android.util.DisplayMetrics;
import android.view.*;
import android.widget.*;

import com.google.mlkit.vision.common.InputImage;
import com.google.mlkit.vision.text.TextRecognition;
import com.google.mlkit.vision.text.TextRecognizer;
import com.google.mlkit.vision.text.latin.TextRecognizerOptions;

import org.json.JSONObject;

import java.io.*;
import java.net.*;
import java.nio.ByteBuffer;
import java.util.concurrent.*;
import java.util.regex.*;

public class FloatingService extends Service {
    public static final String EXTRA_RESULT_CODE = "result_code";
    public static final String EXTRA_RESULT_DATA = "result_data";
    public static final String EXTRA_API_URL = "api_url";
    public static final String EXTRA_APP_TOKEN = "app_token";
    private static final String CHANNEL = "candlemind_capture";
    private static final int NOTIFICATION_ID = 4210;

    private WindowManager wm;
    private View overlay;
    private TextView signal, reason, countdown;
    private Button scan, close;
    private MediaProjection projection;
    private VirtualDisplay display;
    private ImageReader reader;
    private TextRecognizer recognizer;
    private Handler handler;
    private ExecutorService network = Executors.newSingleThreadExecutor();
    private String apiUrl, appToken;
    private int width, height, density;
    private volatile boolean analyzing;
    private volatile boolean triggeredForCurrentCandle;
    private long lastOcrAt;
    private int previousSeconds = -1;
    private Bitmap latestBitmap;
    private final Object bitmapLock = new Object();

    private final MediaProjection.Callback projectionCallback = new MediaProjection.Callback() {
        @Override public void onStop() { stopSelf(); }
    };

    @Override public void onCreate() {
        super.onCreate();
        handler = new Handler(Looper.getMainLooper());
        wm = (WindowManager) getSystemService(WINDOW_SERVICE);
        recognizer = TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS);
        createChannel();
    }

    @Override public int onStartCommand(Intent intent, int flags, int startId) {
        if (intent == null || projection != null) { stopSelf(); return START_NOT_STICKY; }
        apiUrl = intent.getStringExtra(EXTRA_API_URL);
        appToken = intent.getStringExtra(EXTRA_APP_TOKEN);
        int resultCode = intent.getIntExtra(EXTRA_RESULT_CODE, Activity.RESULT_CANCELED);
        Intent data;
        if (Build.VERSION.SDK_INT >= 33) data = intent.getParcelableExtra(EXTRA_RESULT_DATA, Intent.class);
        else data = intent.getParcelableExtra(EXTRA_RESULT_DATA);
        if (data == null || apiUrl == null || appToken == null || !Settings.canDrawOverlays(this)) {
            stopSelf(); return START_NOT_STICKY;
        }
        try {
            startForegroundCompat();
            startProjection(resultCode, data);
            showOverlay();
        } catch (Exception e) {
            Toast.makeText(this, "Scanner চালু হয়নি: " + e.getMessage(), Toast.LENGTH_LONG).show();
            stopSelf();
        }
        return START_NOT_STICKY;
    }

    private void createChannel() {
        if (Build.VERSION.SDK_INT >= 26) {
            NotificationChannel channel = new NotificationChannel(CHANNEL, "CANDLEMIND Screen Capture", NotificationManager.IMPORTANCE_LOW);
            getSystemService(NotificationManager.class).createNotificationChannel(channel);
        }
    }

    private void startForegroundCompat() {
        Intent open = new Intent(this, MainActivity.class);
        PendingIntent pi = PendingIntent.getActivity(this, 0, open,
            PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
        Notification.Builder b = Build.VERSION.SDK_INT >= 26
            ? new Notification.Builder(this, CHANNEL) : new Notification.Builder(this);
        Notification n = b.setSmallIcon(android.R.drawable.ic_menu_camera)
            .setContentTitle("CANDLEMIND AI").setContentText("স্ক্রিন স্ক্যানার চালু আছে")
            .setOngoing(true).setContentIntent(pi).build();
        if (Build.VERSION.SDK_INT >= 29) {
            startForeground(NOTIFICATION_ID, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PROJECTION);
        } else startForeground(NOTIFICATION_ID, n);
    }

    private void startProjection(int resultCode, Intent data) {
        DisplayMetrics dm = new DisplayMetrics();
        wm.getDefaultDisplay().getRealMetrics(dm);
        width = dm.widthPixels; height = dm.heightPixels; density = dm.densityDpi;
        MediaProjectionManager manager = (MediaProjectionManager) getSystemService(MEDIA_PROJECTION_SERVICE);
        projection = manager.getMediaProjection(resultCode, data);
        if (projection == null) throw new IllegalStateException("MediaProjection পাওয়া যায়নি");
        projection.registerCallback(projectionCallback, handler);
        reader = ImageReader.newInstance(width, height, PixelFormat.RGBA_8888, 3);
        reader.setOnImageAvailableListener(this::onFrame, handler);
        display = projection.createVirtualDisplay("CANDLEMIND_CAPTURE", width, height, density,
            DisplayManager.VIRTUAL_DISPLAY_FLAG_AUTO_MIRROR, reader.getSurface(), null, handler);
    }

    private void onFrame(ImageReader source) {
        Image image = null;
        Bitmap full = null, frame = null;
        try {
            image = source.acquireLatestImage();
            if (image == null) return;
            Image.Plane plane = image.getPlanes()[0];
            ByteBuffer buffer = plane.getBuffer();
            int pixelStride = plane.getPixelStride();
            int rowStride = plane.getRowStride();
            int paddedWidth = width + (rowStride - pixelStride * width) / pixelStride;
            full = Bitmap.createBitmap(paddedWidth, height, Bitmap.Config.ARGB_8888);
            buffer.rewind();
            full.copyPixelsFromBuffer(buffer);
            frame = Bitmap.createBitmap(full, 0, 0, width, height);
            synchronized (bitmapLock) {
                if (latestBitmap != null) latestBitmap.recycle();
                latestBitmap = frame;
                frame = null;
            }
            long now = SystemClock.elapsedRealtime();
            if (now - lastOcrAt >= 1000 && !analyzing) {
                lastOcrAt = now;
                runCountdownOcr();
            }
        } catch (Exception e) {
            android.util.Log.e("CANDLEMIND", "Frame capture error", e);
        } finally {
            if (image != null) image.close();
            if (full != null) full.recycle();
            if (frame != null) frame.recycle();
        }
    }

    private void runCountdownOcr() {
        Bitmap copy;
        synchronized (bitmapLock) {
            if (latestBitmap == null || latestBitmap.isRecycled()) return;
            copy = latestBitmap.copy(Bitmap.Config.ARGB_8888, false);
        }
        InputImage input = InputImage.fromBitmap(copy, 0);
        recognizer.process(input)
            .addOnSuccessListener(result -> {
                int seconds = findCountdownSeconds(result.getText());
                if (seconds >= 0) {
                    handler.post(() -> {
                        countdown.setText(String.format(java.util.Locale.US, "Candle: %02d:%02d", seconds / 60, seconds % 60));
                        if (previousSeconds > 20 && seconds <= 20 && seconds >= 0 && !triggeredForCurrentCandle) {
                            triggeredForCurrentCandle = true;
                            captureAndAnalyze();
                        }
                        if (previousSeconds >= 0 && seconds > previousSeconds + 3) triggeredForCurrentCandle = false;
                        previousSeconds = seconds;
                    });
                }
            })
            .addOnFailureListener(e -> android.util.Log.w("CANDLEMIND", "Countdown OCR failed", e))
            .addOnCompleteListener(task -> copy.recycle());
    }

    private int findCountdownSeconds(String text) {
        Matcher m = Pattern.compile("(?<!\\d)([0-5]?\\d):([0-5]\\d)(?!\\d)").matcher(text);
        int best = -1;
        while (m.find()) {
            int value = Integer.parseInt(m.group(1)) * 60 + Integer.parseInt(m.group(2));
            if (value <= 3600 && (best < 0 || value < best)) best = value;
        }
        return best;
    }

    private void showOverlay() {
        overlay = LayoutInflater.from(this).inflate(R.layout.floating_layout, null);
        signal = overlay.findViewById(R.id.signalText);
        reason = overlay.findViewById(R.id.reasonText);
        countdown = overlay.findViewById(R.id.countdownText);
        scan = overlay.findViewById(R.id.scanButton);
        close = overlay.findViewById(R.id.closeButton);
        scan.setOnClickListener(v -> captureAndAnalyze());
        close.setOnClickListener(v -> stopSelf());
        int type = Build.VERSION.SDK_INT >= 26 ? WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY : WindowManager.LayoutParams.TYPE_PHONE;
        WindowManager.LayoutParams p = new WindowManager.LayoutParams(
            dp(250), WindowManager.LayoutParams.WRAP_CONTENT, type,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE | WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
            PixelFormat.TRANSLUCENT);
        p.gravity = Gravity.TOP | Gravity.START; p.x = dp(18); p.y = dp(140);
        wm.addView(overlay, p);
    }

    private int dp(int value) { return Math.round(value * getResources().getDisplayMetrics().density); }

    private void captureAndAnalyze() {
        if (analyzing) return;
        Bitmap snapshot;
        synchronized (bitmapLock) {
            if (latestBitmap == null || latestBitmap.isRecycled()) {
                setResult("WAIT", "স্ক্রিন ফ্রেমের অপেক্ষায় আছি।", Color.WHITE); return;
            }
            snapshot = latestBitmap.copy(Bitmap.Config.ARGB_8888, false);
        }
        analyzing = true;
        scan.setEnabled(false); scan.setText("বিশ্লেষণ চলছে…");
        setResult("WAIT", "চার্ট Vision AI-তে পাঠানো হচ্ছে…", Color.WHITE);
        network.execute(() -> {
            try {
                Bitmap scaled = snapshot;
                if (snapshot.getWidth() > 1600) {
                    int w = 1600, h = Math.round(snapshot.getHeight() * (w / (float) snapshot.getWidth()));
                    scaled = Bitmap.createScaledBitmap(snapshot, w, h, true);
                }
                ByteArrayOutputStream out = new ByteArrayOutputStream();
                scaled.compress(Bitmap.CompressFormat.JPEG, 82, out);
                if (scaled != snapshot) scaled.recycle();
                snapshot.recycle();
                JSONObject body = new JSONObject();
                body.put("image", Base64.encodeToString(out.toByteArray(), Base64.NO_WRAP));
                body.put("mimeType", "image/jpeg");
                JSONObject result = postJson(body);
                String s = result.optString("signal", "WAIT");
                String r = result.optString("reason", "কারণ পাওয়া যায়নি।");
                int color = "BUY".equals(s) ? Color.rgb(54,214,165) : "SELL".equals(s) ? Color.rgb(255,100,110) : Color.WHITE;
                handler.post(() -> setResult(s, r, color));
            } catch (Exception e) {
                handler.post(() -> setResult("WAIT", "API ত্রুটি: " + e.getMessage(), Color.WHITE));
            } finally {
                handler.post(() -> { analyzing = false; scan.setEnabled(true); scan.setText("SCAN CHART"); });
            }
        });
    }

    private JSONObject postJson(JSONObject body) throws Exception {
        String endpoint = apiUrl.replaceAll("/+$", "");
        if (!endpoint.endsWith("/analyze")) endpoint += "/analyze";
        HttpURLConnection c = (HttpURLConnection) new URL(endpoint).openConnection();
        try {
            c.setRequestMethod("POST"); c.setDoOutput(true);
            c.setConnectTimeout(20000); c.setReadTimeout(60000);
            c.setRequestProperty("Content-Type", "application/json; charset=UTF-8");
            c.setRequestProperty("X-App-Token", appToken);
            byte[] bytes = body.toString().getBytes("UTF-8");
            c.setFixedLengthStreamingMode(bytes.length);
            try (OutputStream os = c.getOutputStream()) { os.write(bytes); }
            int code = c.getResponseCode();
            InputStream is = code >= 200 && code < 300 ? c.getInputStream() : c.getErrorStream();
            if (is == null) throw new IOException("HTTP " + code);
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            try (InputStream in = is) { byte[] b = new byte[4096]; int n; while ((n = in.read(b)) != -1) { out.write(b,0,n); if (out.size() > 1024*1024) throw new IOException("Response too large"); } }
            JSONObject json = new JSONObject(out.toString("UTF-8"));
            if (code < 200 || code >= 300 || !json.optBoolean("success", false)) throw new IOException(json.optString("error", "HTTP " + code));
            return json;
        } finally { c.disconnect(); }
    }

    private void setResult(String value, String explanation, int color) {
        if (signal == null) return;
        signal.setText(value); signal.setTextColor(color); reason.setText(explanation);
    }

    @Override public void onDestroy() {
        if (overlay != null) { try { wm.removeView(overlay); } catch (Exception ignored) {} overlay = null; }
        if (reader != null) { reader.setOnImageAvailableListener(null, null); reader.close(); reader = null; }
        if (display != null) { display.release(); display = null; }
        if (projection != null) { projection.unregisterCallback(projectionCallback); projection.stop(); projection = null; }
        synchronized (bitmapLock) { if (latestBitmap != null) { latestBitmap.recycle(); latestBitmap = null; } }
        if (recognizer != null) recognizer.close();
        network.shutdownNow();
        stopForeground(true);
        super.onDestroy();
    }

    @Override public IBinder onBind(Intent intent) { return null; }
}
