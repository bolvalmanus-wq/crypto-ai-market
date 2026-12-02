package com.candlepilot.floatingai

import android.app.Activity
import android.content.Intent
import android.os.Bundle
import android.provider.Settings
import android.widget.Button
import android.widget.LinearLayout
import android.widget.TextView

class MainActivity : Activity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val root = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(28, 48, 28, 24) }
        root.addView(TextView(this).apply { text = "CandlePilot Floating AI\n\nচালু করতে নিচের বোতাম চাপুন। তারপর Accessibility settings থেকে CandlePilot Floating Button চালু করুন। Pocket Option-এর চার্ট স্ক্রিনে রেখে বুদবুদটি ব্যবহার করুন।"; textSize = 18f })
        root.addView(Button(this).apply { text = "Enable floating button"; setOnClickListener { startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)) } })
        root.addView(TextView(this).apply { text = "\nগুরুত্বপূর্ণ: এই সংস্করণটি চার্টের দৃশ্যমান পিক্সেল থেকে পরীক্ষামূলক বিশ্লেষণ করবে। এটি লাভ বা নির্ভুলতার নিশ্চয়তা দেয় না।"; textSize = 14f })
        setContentView(root)
    }
}
