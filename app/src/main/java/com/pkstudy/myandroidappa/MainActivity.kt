package com.pkstudy.myandroidappa

import android.os.Bundle
import android.widget.Button
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity

class MainActivity : AppCompatActivity() {
    private var clicks = 0

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)

        val tvTitle = findViewById<TextView>(R.id.tvTitle)
        val btnAction = findViewById<Button>(R.id.btnAction)
        btnAction.setOnClickListener {
            clicks++
            tvTitle.text = "Clicked $clicks times!"
            Toast.makeText(this, "Hello from PS ANDRO STUDIO", Toast.LENGTH_SHORT).show()
        }
    }
}
