package com.aidesign.user;

import java.io.Serializable;
import java.time.LocalDate;
import java.util.Objects;

public class UserDailyActivityId implements Serializable {

    private LocalDate activeDate;
    private Long userId;

    public UserDailyActivityId() {
    }

    public UserDailyActivityId(LocalDate activeDate, Long userId) {
        this.activeDate = activeDate;
        this.userId = userId;
    }

    @Override
    public boolean equals(Object o) {
        if (this == o) return true;
        if (!(o instanceof UserDailyActivityId that)) return false;
        return Objects.equals(activeDate, that.activeDate) && Objects.equals(userId, that.userId);
    }

    @Override
    public int hashCode() {
        return Objects.hash(activeDate, userId);
    }
}
