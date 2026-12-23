package com.DM.CRM.entity;

import com.DM.CRM.base.TenantEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;

/**
 * A comment on a creative by the team or the client. createdBy (from BaseEntity) is the author.
 */
@Entity
@Table(name = "creative_comments")
public class CreativeComment extends TenantEntity {

    @Column(name = "client_id", nullable = false)
    private Long clientId;

    @Column(name = "creative_id", nullable = false)
    private Long creativeId;

    @Column(name = "text", nullable = false, length = 1000)
    private String text;

    /** Role name of the author at that time, for example CLIENT_ADMIN. */
    @Column(name = "author_role", nullable = false, length = 30)
    private String authorRole;

    public CreativeComment() {
    }

    public Long getClientId() { return clientId; }
    public void setClientId(Long clientId) { this.clientId = clientId; }

    public Long getCreativeId() { return creativeId; }
    public void setCreativeId(Long creativeId) { this.creativeId = creativeId; }

    public String getText() { return text; }
    public void setText(String text) { this.text = text; }

    public String getAuthorRole() { return authorRole; }
    public void setAuthorRole(String authorRole) { this.authorRole = authorRole; }
}