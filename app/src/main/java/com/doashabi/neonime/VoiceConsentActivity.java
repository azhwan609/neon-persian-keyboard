package com.doashabi.neonime;

import android.Manifest;
import android.app.Activity;
import android.content.pm.PackageManager;
import android.os.Bundle;
import android.view.Gravity;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.TextView;

/** One-time disclosure/consent and Android runtime permission gate for speech input. */
public class VoiceConsentActivity extends Activity {
    private static final int REQUEST_MICROPHONE = 704;
    private boolean completed = false;

    @Override protected void onCreate(Bundle state) {
        super.onCreate(state);
        int pad=(int)(20*getResources().getDisplayMetrics().density);
        LinearLayout root=new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(pad,pad,pad,pad);
        root.setGravity(Gravity.CENTER_VERTICAL);
        TextView title=new TextView(this);
        title.setText("اجازهٔ تایپ صوتی");
        title.setTextSize(20);
        title.setTextColor(0xff111111);
        root.addView(title);
        TextView notice=new TextView(this);
        notice.setPadding(0,pad,0,pad);
        notice.setText("با ادامه، اجازه می‌دهید میکروفون برای تبدیل گفتار به متن استفاده شود. صدا در برنامهٔ کیبورد ذخیره نمی‌شود؛ سرویس تشخیص گفتار انتخاب‌شده در Android ممکن است برای پردازش، صدا را به‌صورت آنلاین ارسال کند. رفتار و آفلاین‌بودن به سرویس دستگاه بستگی دارد.");
        notice.setTextSize(15);
        notice.setTextColor(0xff222222);
        root.addView(notice);
        Button allow=new Button(this);
        allow.setText("ادامه و اجازهٔ میکروفون");
        allow.setOnClickListener(v -> continueWithPermission());
        root.addView(allow);
        Button cancel=new Button(this);
        cancel.setText("انصراف");
        cancel.setOnClickListener(v -> finishDenied());
        root.addView(cancel);
        setContentView(root);
    }

    private void continueWithPermission() {
        getSharedPreferences("voice_input", MODE_PRIVATE).edit().putBoolean("disclosure_accepted", true).apply();
        if (checkSelfPermission(Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED) {
            finishGranted();
        } else {
            requestPermissions(new String[]{Manifest.permission.RECORD_AUDIO}, REQUEST_MICROPHONE);
        }
    }

    @Override public void onRequestPermissionsResult(int requestCode, String[] permissions, int[] grantResults) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults);
        if (requestCode != REQUEST_MICROPHONE) return;
        if (grantResults.length > 0 && grantResults[0] == PackageManager.PERMISSION_GRANTED) finishGranted();
        else finishDenied();
    }

    private void finishGranted() {
        if (completed) return;
        completed = true;
        NeonImeService service=NeonImeService.runningInstance;
        if (service != null) service.onVoiceAuthorizationResult(true);
        finish();
    }
    private void finishDenied() {
        if (!completed) {
            completed = true;
            NeonImeService service=NeonImeService.runningInstance;
            if (service != null) service.onVoiceAuthorizationResult(false);
        }
        finish();
    }

    @Override public void onBackPressed() { finishDenied(); }
}
