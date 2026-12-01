package org.sharkk2.sengine.core.classes;

public record AudioData(byte[] pcmData, int channels, int bitsPerSample, int sampleRate, boolean bigEndian) {}
