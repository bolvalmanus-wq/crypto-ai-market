package com.pocketcandle.ai

object CaptureState {
    @Volatile var running: Boolean = false
    @Volatile var frames: Long = 0
    @Volatile var lastMessage: String = "স্ক্রিন শেয়ারিং শুরু হয়নি"
}
