package io.github.ege16tan.litwave;

import android.app.Activity;
import android.os.Bundle;
import android.view.Gravity;
import android.widget.TextView;

public class MainActivity extends Activity {
    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        TextView text = new TextView(this);
        text.setText("Hello World");
        text.setTextSize(40f);
        text.setGravity(Gravity.CENTER);
        setContentView(text);
    }
}
