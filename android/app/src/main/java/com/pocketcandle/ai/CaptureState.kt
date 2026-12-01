package com.pocketcandle.ai

object CaptureState {
    @Volatile var running: Boolean = false
    @Volatile var analysisEnabled: Boolean = false
    @Volatile var frames: Long = 0
    @Volatile var lastMessage: String = "স্ক্রিন শেয়ারিং শুরু হয়নি"
    @Volatile var detectedCandles: Int = 0
    @Volatile var greenCandles: Int = 0
    @Volatile var redCandles: Int = 0
    @Volatile var lastAnalysisAt: Long = 0
    @Volatile var analysisSummary: String = "এখনো কোনো চার্ট বিশ্লেষণ হয়নি"
    @Volatile var lastCandles: List<CandleCandidate> = emptyList()
    @Volatile var lastCandleUpdateAt: Long = 0
    @Volatile var consecutiveEmptyFrames: Int = 0
}