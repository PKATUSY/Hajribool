package com.pkstudy.firstapp;

import android.os.Bundle;
import android.widget.Button;
import android.widget.TextView;
import android.widget.Toast;
import androidx.appcompat.app.AppCompatActivity;

public class MainActivity extends AppCompatActivity {

    private int clickCount = 0;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_main);

        TextView tvTitle = findViewById(R.id.tvTitle);
        Button btnAction = findViewById(R.id.btnAction);

        btnAction.setOnClickListener(v -> {
            clickCount++;
            tvTitle.setText("Button tapped " + clickCount + " times!");
            Toast.makeText(this, "Working!", Toast.LENGTH_SHORT).show();
        });
    }
}
