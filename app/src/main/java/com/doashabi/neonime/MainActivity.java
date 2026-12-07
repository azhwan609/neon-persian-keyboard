package com.doashabi.neonime;

import android.app.Activity;
import android.content.Intent;
import android.os.Bundle;
import android.provider.Settings;
import android.view.inputmethod.InputMethodManager;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.TextView;

public class MainActivity extends Activity {
    @Override public void onCreate(Bundle state) {
        super.onCreate(state);
        int pad = (int)(20 * getResources().getDisplayMetrics().density);
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(pad, pad, pad, pad);
        root.setBackgroundColor(0xff171b20);
        TextView title = new TextView(this);
        title.setText("کیبورد نئون فارسی و انگلیسی");
        title.setTextSize(23); title.setTextColor(0xff14d7ff);
        root.addView(title);
        TextView info = new TextView(this);
        info.setText("این یک کیبورد بومی Android است. برای استفاده، سرویس را در تنظیمات فعال و سپس به‌عنوان روش ورودی انتخاب کنید.\n\nنسخهٔ آزمایشی ۰٫۱ — هیچ متن تایپ‌شده‌ای ذخیره یا ارسال نمی‌شود.\n\nپس از نصب: دکمهٔ فعال‌سازی را بزنید؛ سپس کیبورد را انتخاب کنید. در صورت نیاز از آیکون صفحه‌کلید نوار سیستم نیز روش ورودی را عوض کنید.");
        info.setTextSize(16); info.setTextColor(0xffeeeeee); info.setPadding(0,pad,0,pad);
        root.addView(info);
        Button enable = new Button(this); enable.setText("۱) فعال‌سازی در تنظیمات کیبوردها");
        enable.setOnClickListener(v -> startActivity(new Intent(Settings.ACTION_INPUT_METHOD_SETTINGS)));
        root.addView(enable);
        Button choose = new Button(this); choose.setText("۲) انتخاب کیبورد فعال");
        choose.setOnClickListener(v -> ((InputMethodManager)getSystemService(INPUT_METHOD_SERVICE)).showInputMethodPicker());
        root.addView(choose);
        TextView test = new TextView(this);
        test.setText("آزمون پیشنهادی: در پیام‌رسان یا یادداشت، فارسی و English را تایپ کنید؛ تعویض زبان با کلید 🌐، فاصله، حذف و Enter را امتحان کنید. لطفاً نتیجه و مدل گوشی/نسخهٔ Android را برای اصلاح مرحله‌ای بفرستید.");
        test.setTextSize(14); test.setTextColor(0xffcccccc); test.setPadding(0,pad,0,0);
        root.addView(test);
        setContentView(root);
    }
}
