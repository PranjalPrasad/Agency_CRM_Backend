package com.DM.CRM.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;

/** The profile picture of one user. */
@Entity
@Table(name = "user_avatar")
public class UserAvatar extends ImageBlob {

    @Column(name = "user_id", nullable = false, updatable = false)
    private Long userId;

    public UserAvatar() {
    }

    public Long getUserId() { return userId; }
    public void setUserId(Long userId) { this.userId = userId; }
}
