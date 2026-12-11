package com.aidesign.ai;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.PrePersist;
import jakarta.persistence.Table;

import java.time.Instant;

@Entity
@Table(name = "ai_call_logs")
public class AiCallLog {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "user_id", nullable = false)
    private Long userId;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 32)
    private AiCapability capability;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 16)
    private AiCallStatus status;

    @Column(name = "duration_ms", nullable = false)
    private Integer durationMs;

    @Column(name = "error_summary", length = 255)
    private String errorSummary;

    @Column(name = "credits_charged", nullable = false)
    private Integer creditsCharged;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @PrePersist
    void prePersist() {
        if (this.createdAt == null) {
            this.createdAt = Instant.now();
        }
    }

    public Long getId() {
        return id;
    }

    public Long getUserId() {
        return userId;
    }

    public void setUserId(Long userId) {
        this.userId = userId;
    }

    public AiCapability getCapability() {
        return capability;
    }

    public void setCapability(AiCapability capability) {
        this.capability = capability;
    }

    public AiCallStatus getStatus() {
        return status;
    }

    public void setStatus(AiCallStatus status) {
        this.status = status;
    }

    public Integer getDurationMs() {
        return durationMs;
    }

    public void setDurationMs(Integer durationMs) {
        this.durationMs = durationMs;
    }

    public String getErrorSummary() {
        return errorSummary;
    }

    public void setErrorSummary(String errorSummary) {
        this.errorSummary = errorSummary;
    }

    public Integer getCreditsCharged() {
        return creditsCharged;
    }

    public void setCreditsCharged(Integer creditsCharged) {
        this.creditsCharged = creditsCharged;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }
}
