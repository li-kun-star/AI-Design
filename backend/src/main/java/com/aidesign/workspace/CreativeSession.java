package com.aidesign.workspace;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.PrePersist;
import jakarta.persistence.PreUpdate;
import jakarta.persistence.Table;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import java.time.Instant;

@Entity
@Table(name = "creative_sessions")
public class CreativeSession {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "owner_user_id", nullable = false)
    private Long ownerUserId;

    @Column(nullable = false, length = 100)
    private String title = "未命名创意会话";

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 24)
    private SessionPreset preset = SessionPreset.GENERAL;

    @Column(name = "collab_enabled", nullable = false)
    private boolean collabEnabled = false;

    @Column(name = "room_code", length = 12, unique = true)
    private String roomCode;

    @JdbcTypeCode(SqlTypes.TINYINT)
    @Column(name = "max_participants", nullable = false)
    private Integer maxParticipants = 6;

    @Enumerated(EnumType.STRING)
    @Column(name = "collab_status", nullable = false, length = 16)
    private CollabStatus collabStatus = CollabStatus.SOLO;

    @Column(name = "whiteboard_bg_url", length = 255)
    private String whiteboardBgUrl;

    @Column(name = "next_artifact_version", nullable = false)
    private Integer nextArtifactVersion = 1;

    @Column(name = "last_activity_at", nullable = false)
    private Instant lastActivityAt;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    @PrePersist
    void prePersist() {
        Instant now = Instant.now();
        if (this.createdAt == null) this.createdAt = now;
        if (this.updatedAt == null) this.updatedAt = now;
        if (this.lastActivityAt == null) this.lastActivityAt = now;
        if (this.preset == null) this.preset = SessionPreset.GENERAL;
        if (this.collabStatus == null) this.collabStatus = CollabStatus.SOLO;
        if (this.maxParticipants == null) this.maxParticipants = 6;
        if (this.nextArtifactVersion == null) this.nextArtifactVersion = 1;
    }

    @PreUpdate
    void preUpdate() {
        this.updatedAt = Instant.now();
    }

    public Long getId() {
        return id;
    }

    public Long getOwnerUserId() {
        return ownerUserId;
    }

    public void setOwnerUserId(Long ownerUserId) {
        this.ownerUserId = ownerUserId;
    }

    public String getTitle() {
        return title;
    }

    public void setTitle(String title) {
        this.title = title;
    }

    public SessionPreset getPreset() {
        return preset;
    }

    public void setPreset(SessionPreset preset) {
        this.preset = preset;
    }

    public boolean isCollabEnabled() {
        return collabEnabled;
    }

    public void setCollabEnabled(boolean collabEnabled) {
        this.collabEnabled = collabEnabled;
    }

    public String getRoomCode() {
        return roomCode;
    }

    public void setRoomCode(String roomCode) {
        this.roomCode = roomCode;
    }

    public Integer getMaxParticipants() {
        return maxParticipants;
    }

    public void setMaxParticipants(Integer maxParticipants) {
        this.maxParticipants = maxParticipants;
    }

    public CollabStatus getCollabStatus() {
        return collabStatus;
    }

    public void setCollabStatus(CollabStatus collabStatus) {
        this.collabStatus = collabStatus;
    }

    public String getWhiteboardBgUrl() {
        return whiteboardBgUrl;
    }

    public void setWhiteboardBgUrl(String whiteboardBgUrl) {
        this.whiteboardBgUrl = whiteboardBgUrl;
    }

    public Integer getNextArtifactVersion() {
        return nextArtifactVersion;
    }

    public void setNextArtifactVersion(Integer nextArtifactVersion) {
        this.nextArtifactVersion = nextArtifactVersion;
    }

    public Instant getLastActivityAt() {
        return lastActivityAt;
    }

    public void setLastActivityAt(Instant lastActivityAt) {
        this.lastActivityAt = lastActivityAt;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    public Instant getUpdatedAt() {
        return updatedAt;
    }
}
