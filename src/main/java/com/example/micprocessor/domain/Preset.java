package com.example.micprocessor.domain;

import io.quarkus.hibernate.orm.panache.PanacheEntityBase;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

@Entity
@Table(name = "preset")
public class Preset extends PanacheEntityBase {

    @Id
    @Column(length = 8)
    public String id;

    @Column(nullable = false)
    public String name;

    @Column(name = "volume_val")
    public double volume = 1.0;

    @Column(name = "effect_mix")
    public double effectMix = 0.3;

    @Column(name = "delay_time_ms")
    public double delayTimeMs = 300;

    public double feedback = 0.4;

    public boolean muted;

    @Column(name = "effect_on")
    public boolean effectOn = true;

    public boolean bypass;

    public Preset() {
    }

    public static Preset create(String name, double volume, double effectMix,
                                double delayTimeMs, double feedback,
                                boolean muted, boolean effectOn, boolean bypass) {
        Preset p = new Preset();
        p.id = IdProviderHolder.provider().nextId();
        p.name = name;
        p.volume = volume;
        p.effectMix = effectMix;
        p.delayTimeMs = delayTimeMs;
        p.feedback = feedback;
        p.muted = muted;
        p.effectOn = effectOn;
        p.bypass = bypass;
        return p;
    }
}
