package com.qianji.sdk.smoke;

import android.app.Activity;
import android.os.Bundle;
import android.util.Log;
import android.widget.TextView;

public final class MainActivity extends Activity {
    private static final String TAG = "qianji-sdk-smoke";

    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);
        TextView output = new TextView(this);
        output.setText("Running SDK smoke checks...");
        output.setTextIsSelectable(true);
        setContentView(output);
        new Thread(() -> {
            String result;
            try {
                result = SmokeChecks.run(getApplicationContext());
                Log.i(TAG, result);
            } catch (RuntimeException | AssertionError failure) {
                result = "FAIL: SDK smoke checks; see logcat";
                Log.e(TAG, result, failure);
            }
            String message = result;
            runOnUiThread(() -> {
                if (!isFinishing() && !isDestroyed()) { output.setText(message); }
            });
        }, "qianji-sdk-smoke-worker").start();
    }
}
