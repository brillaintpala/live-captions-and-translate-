package com.voxlive.captions.engine.speech

interface SpeechEngineListener {
    fun onPartial(text: String)
    fun onFinal(text: String)
    fun onAudioMetrics(rmsDb: Float, waveformBars: List<Float>, soundTag: String)
    fun onStatus(message: String)
    fun onError(message: String, isFatal: Boolean)
}

interface SpeechEngine {
    val engineLabel: String
    fun start()
    fun stop()
}
