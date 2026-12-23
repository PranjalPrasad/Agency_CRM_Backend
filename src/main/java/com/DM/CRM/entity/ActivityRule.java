package com.DM.CRM.entity;

import com.DM.CRM.base.TenantEntity;
import com.DM.CRM.enums.ActivityType;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Table;

/**
 * Follow-up rule of one activity type: days until the next follow-up and the limit of unanswered attempts.
 */
@Entity
@Table(name = "activity_rules")
public class ActivityRule extends TenantEntity {

    @Enumerated(EnumType.STRING)
    @Column(name = "activity_type", nullable = false, length = 20)
    private ActivityType activityType;

    @Column(name = "follow_up_days", nullable = false)
    private int followUpDays;

    @Column(name = "max_attempts", nullable = false)
    private int maxAttempts;

    public ActivityRule() {
    }

    public ActivityType getActivityType() { return activityType; }
    public void setActivityType(ActivityType activityType) { this.activityType = activityType; }

    public int getFollowUpDays() { return followUpDays; }
    public void setFollowUpDays(int followUpDays) { this.followUpDays = followUpDays; }

    public int getMaxAttempts() { return maxAttempts; }
    public void setMaxAttempts(int maxAttempts) { this.maxAttempts = maxAttempts; }
}
