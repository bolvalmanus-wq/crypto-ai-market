package com.candlemind.ai;

import android.Manifest;
import android.app.Activity;
import android.content.Intent;
import android.media.projection.MediaProjectionManager;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.provider.Settings;
import android.widget.Button;
import android.widget.EditText;
import android.widget.Toast;

import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.appcompat.app.AppCompatActivity;

public class MainActivity extends AppCompatActivity {
    private static final String PREFS = "candlemind";
    private EditText websiteUrl;
    private ActivityResultLauncher<Intent> capturePermission;

    @Override protected void onCreate(Bundle state) {
        super.onCreate(state);
        setContentView(R.layout.activity_main);
        websiteUrl = findViewById(R.id.websiteUrl);
        websiteUrl.setText(getSharedPreferences(PREFS, MODE_PRIVATE).getString("url", ""));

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

        Button permission = findViewById(R.id.permissionButton);
        permission.setOnClickListener(v -> {
            Intent intent = new Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                Uri.parse("package:" + getPackageName()));
            startActivity(intent);
        });

        findViewById(R.id.startButton).setOnClickListener(v -> {
            String url = websiteUrl.getText().toString().trim();
            Uri parsed = Uri.parse(url);
            if (!url.startsWith("https://") || parsed.getHost() == null ||
                parsed.getUserInfo() != null || parsed.getQuery() != null || parsed.getFragment() != null) {
                websiteUrl.setError("সঠিক HTTPS API URL দিন");
                return;
            }
            if (BuildConfig.APP_TOKEN.isEmpty()) {
                Toast.makeText(this, "Build করার আগে CANDLEMIND_APP_TOKEN Gradle property সেট করুন।", Toast.LENGTH_LONG).show();
                return;
            }
            getSharedPreferences(PREFS, MODE_PRIVATE).edit().putString("url", url).apply();
            if (!Settings.canDrawOverlays(this)) {
                startActivity(new Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                    Uri.parse("package:" + getPackageName())));
                Toast.makeText(this, "আগে Floating Permission চালু করুন।", Toast.LENGTH_LONG).show();
                return;
            }
            MediaProjectionManager manager = (MediaProjectionManager) getSystemService(MEDIA_PROJECTION_SERVICE);
            if (manager == null) {
                Toast.makeText(this, "এই ডিভাইসে Screen Capture পাওয়া যাচ্ছে না।", Toast.LENGTH_LONG).show();
                return;
            }
            capturePermission.launch(manager.createScreenCaptureIntent());
        });
    }

    private void startScanner(int resultCode, Intent data, String url) {
        Intent service = new Intent(this, FloatingService.class);
        service.putExtra(FloatingService.EXTRA_RESULT_CODE, resultCode);
        service.putExtra(FloatingService.EXTRA_RESULT_DATA, data);
        service.putExtra(FloatingService.EXTRA_API_URL, url);
        service.putExtra(FloatingService.EXTRA_APP_TOKEN, BuildConfig.APP_TOKEN);
        if (Build.VERSION.SDK_INT >= 26) startForegroundService(service);
        else startService(service);
    }
}
