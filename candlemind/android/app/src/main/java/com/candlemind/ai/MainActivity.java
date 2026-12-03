package com.candlemind.ai;

import android.app.Activity;
import android.content.Intent;
import android.media.projection.MediaProjectionManager;
import android.net.Uri;
import android.os.Bundle;
import android.provider.Settings;
import android.widget.Button;
import android.widget.EditText;
import android.widget.TextView;
import android.widget.Toast;

import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.appcompat.app.AppCompatActivity;

public class MainActivity extends AppCompatActivity {
    private static final String PREFS = "candlemind";
    private static final String DEFAULT_API_URL = "https://candlemind-ai.bolvalmanus.workers.dev";
    private EditText websiteUrl;
    private Button permissionButton;
    private TextView permissionStatus;
    private ActivityResultLauncher<Intent> capturePermission;

    @Override protected void onCreate(Bundle state) {
        super.onCreate(state);
        setContentView(R.layout.activity_main);
        websiteUrl = findViewById(R.id.websiteUrl);
        permissionButton = findViewById(R.id.permissionButton);
        permissionStatus = findViewById(R.id.permissionStatus);

        String savedUrl = getSharedPreferences(PREFS, MODE_PRIVATE).getString("url", DEFAULT_API_URL);
        websiteUrl.setText(savedUrl.isEmpty() ? DEFAULT_API_URL : savedUrl);

        capturePermission = registerForActivityResult(
            new ActivityResultContracts.StartActivityForResult(),
            result -> {
                if (result.getResultCode() != Activity.RESULT_OK || result.getData() == null) {
                    Toast.makeText(this, "স্ক্রিন ক্যাপচার অনুমতি দেওয়া হয়নি।", Toast.LENGTH_LONG).show();
                    return;
                }
                startScanner(result.getResultCode(), result.getData(), websiteUrl.getText().toString().trim());
            }
        );

        permissionButton.setOnClickListener(v -> openOverlaySettings());

        findViewById(R.id.startButton).setOnClickListener(v -> {
            String url = websiteUrl.getText().toString().trim();
            Uri parsed = Uri.parse(url);
            if (!"https".equalsIgnoreCase(parsed.getScheme()) || parsed.getHost() == null ||
                parsed.getUserInfo() != null || parsed.getQuery() != null || parsed.getFragment() != null) {
                websiteUrl.setError("সঠিক HTTPS API URL দিন");
                return;
            }
            if (BuildConfig.APP_TOKEN.isEmpty()) {
                Toast.makeText(this, "অ্যাপটি সঠিক App Token দিয়ে তৈরি হয়নি। নতুন APK তৈরি প্রয়োজন।", Toast.LENGTH_LONG).show();
                return;
            }
            getSharedPreferences(PREFS, MODE_PRIVATE).edit().putString("url", url).apply();
            if (!Settings.canDrawOverlays(this)) {
                Toast.makeText(this, "Floating permission চালু করে আবার START চাপুন।", Toast.LENGTH_LONG).show();
                openOverlaySettings();
                return;
            }
            MediaProjectionManager manager = (MediaProjectionManager) getSystemService(MEDIA_PROJECTION_SERVICE);
            if (manager == null) {
                Toast.makeText(this, "এই ডিভাইসে Screen Capture পাওয়া যাচ্ছে না।", Toast.LENGTH_LONG).show();
                return;
            }
            capturePermission.launch(manager.createScreenCaptureIntent());
        });
        refreshPermissionState();
    }

    @Override protected void onResume() {
        super.onResume();
        refreshPermissionState();
    }

    private void refreshPermissionState() {
        boolean allowed = Settings.canDrawOverlays(this);
        permissionStatus.setText(allowed
            ? "Floating permission: চালু আছে ✓"
            : "Floating permission: এখনো বন্ধ — নিচের বাটন চাপুন, CANDLEMIND AI নির্বাচন করে Allow দিন।");
        permissionButton.setText(allowed ? "FLOATING PERMISSION ✓" : "FLOATING PERMISSION চালু করুন");
    }

    private void openOverlaySettings() {
        if (Settings.canDrawOverlays(this)) {
            refreshPermissionState();
            Toast.makeText(this, "Floating permission আগে থেকেই চালু আছে।", Toast.LENGTH_SHORT).show();
            return;
        }
        Intent intent = new Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
            Uri.parse("package:" + getPackageName()));
        try {
            startActivity(intent);
        } catch (Exception firstError) {
            try {
                Intent fallback = new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                    Uri.parse("package:" + getPackageName()));
                startActivity(fallback);
            } catch (Exception secondError) {
                Toast.makeText(this, "ফোনের Settings → Apps → CANDLEMIND AI → Display over other apps থেকে অনুমতি দিন।", Toast.LENGTH_LONG).show();
            }
        }
    }

    private void startScanner(int resultCode, Intent data, String url) {
        Intent service = new Intent(this, FloatingService.class);
        service.putExtra(FloatingService.EXTRA_RESULT_CODE, resultCode);
        service.putExtra(FloatingService.EXTRA_RESULT_DATA, data);
        service.putExtra(FloatingService.EXTRA_API_URL, url);
        service.putExtra(FloatingService.EXTRA_APP_TOKEN, BuildConfig.APP_TOKEN);
        if (android.os.Build.VERSION.SDK_INT >= 26) startForegroundService(service);
        else startService(service);
    }
}
