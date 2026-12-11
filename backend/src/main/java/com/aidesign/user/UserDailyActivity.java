package com.aidesign.user;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.IdClass;
import jakarta.persistence.Table;

import java.time.LocalDate;

@Entity
@Table(name = "user_daily_activity")
@IdClass(UserDailyActivityId.class)
public class UserDailyActivity {

    @Id
    @Column(name = "active_date", nullable = false)
    private LocalDate activeDate;

    @Id
    @Column(name = "user_id", nullable = false)
    private Long userId;

    public UserDailyActivity() {
    }

    public UserDailyActivity(LocalDate activeDate, Long userId) {
        this.activeDate = activeDate;
        this.userId = userId;
    }

    public LocalDate getActiveDate() {
        return activeDate;
    }

    public Long getUserId() {
        return userId;
    }
}
