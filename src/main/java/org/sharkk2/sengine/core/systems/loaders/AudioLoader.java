package org.sharkk2.sengine.core.systems.loaders;

import org.sharkk2.sengine.Logger;
import org.sharkk2.sengine.core.classes.AudioData;

import javax.sound.sampled.AudioFormat;
import javax.sound.sampled.AudioInputStream;
import javax.sound.sampled.AudioSystem;
import javax.sound.sampled.UnsupportedAudioFileException;
import java.io.File;
import java.io.IOException;
import java.util.HashMap;
import java.util.Map;

public class AudioLoader {
    AudioLoader() {}

    private final Map<String, AudioData> audioCache = new HashMap<>();

    public AudioData loadAudioFile(String path) {
        if (audioCache.containsKey(path)) return audioCache.get(path);
        try (AudioInputStream stream = AudioSystem.getAudioInputStream(new File(path))) {
            AudioFormat format = stream.getFormat();
            byte[] audioBytes = stream.readAllBytes();
            AudioData dat = new AudioData(
                    audioBytes,
                    format.getChannels(),
                    format.getSampleSizeInBits(),
                    (int) format.getSampleRate(),
                    format.isBigEndian()
            );
            audioCache.put(path, dat);
            return dat;

        } catch (UnsupportedAudioFileException | IOException e) {
            Logger.error("Failed to load audio file: " + path, e);
            return null;
        }
    }

    public void clearCache() {
        audioCache.clear();
    }


}
