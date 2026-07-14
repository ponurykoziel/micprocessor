package com.example.micprocessor.domain;

import io.quarkus.hibernate.orm.panache.PanacheEntityBase;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.LocalDateTime;

@Entity
@Table(name = "sound_clip")
public class SoundClip extends PanacheEntityBase {

    @Id
    @Column(length = 8)
    public String id;

    @Column(nullable = false)
    public String title;

    @Column(name = "file_name", nullable = false)
    public String fileName;

    @Column(name = "duration_seconds")
    public Double durationSeconds;

    @Column(name = "created_at")
    public LocalDateTime createdAt;

    public SoundClip() {
    }

    public static SoundClip create(String title, String fileName, Double durationSeconds) {
        SoundClip clip = new SoundClip();
        clip.id = IdProviderHolder.provider().nextId();
        clip.title = title;
        clip.fileName = fileName;
        clip.durationSeconds = durationSeconds;
        clip.createdAt = LocalDateTime.now();
        return clip;
    }
}
