package com.example.micprocessor.audio;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import javax.sound.sampled.*;

/**
 * Static helpers for enumerating JVM audio devices.
 */
final class JvmDeviceLister {

    private JvmDeviceLister() {}

    static List<Map<String, String>> listInputs() {
        List<Map<String, String>> devices = new ArrayList<>();
        for (Mixer.Info info : AudioSystem.getMixerInfo()) {
            try {
                Mixer mixer = AudioSystem.getMixer(info);
                for (Line.Info li : mixer.getTargetLineInfo()) {
                    if (li instanceof DataLine.Info && ((DataLine.Info) li).getFormats().length > 0) {
                        Map<String, String> d = new LinkedHashMap<>();
                        d.put("name", info.getName());
                        d.put("description", info.getDescription());
                        d.put("vendor", info.getVendor());
                        devices.add(d);
                        break;
                    }
                }
            } catch (Exception e) { /* skip */ }
        }
        return devices;
    }

    static List<Map<String, String>> listOutputs() {
        List<Map<String, String>> devices = new ArrayList<>();
        for (Mixer.Info info : AudioSystem.getMixerInfo()) {
            try {
                Mixer mixer = AudioSystem.getMixer(info);
                for (Line.Info li : mixer.getSourceLineInfo()) {
                    if (li instanceof DataLine.Info && ((DataLine.Info) li).getFormats().length > 0) {
                        Map<String, String> d = new LinkedHashMap<>();
                        d.put("name", info.getName());
                        d.put("description", info.getDescription());
                        d.put("vendor", info.getVendor());
                        devices.add(d);
                        break;
                    }
                }
            } catch (Exception e) { /* skip */ }
        }
        return devices;
    }
}
