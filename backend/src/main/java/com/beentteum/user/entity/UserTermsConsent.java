package com.beentteum.user.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import java.time.Instant;

@Entity
@Table(
        name = "user_terms_consents",
        uniqueConstraints = @UniqueConstraint(
                name = "uq_user_terms_consents_user_code_version",
                columnNames = {"user_id", "consent_code", "terms_version"}
        )
)
public class UserTermsConsent {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "consent_id")
    private Long consentId;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "user_id", nullable = false)
    private User user;

    @Column(name = "consent_code", nullable = false, length = 30)
    private String consentCode;

    @Column(name = "terms_version", nullable = false, length = 20)
    private String termsVersion;

    @Column(nullable = false)
    private boolean accepted;

    @Column(name = "accepted_at")
    private Instant acceptedAt;

    @Column(name = "created_at", nullable = false, insertable = false, updatable = false)
    private Instant createdAt;

    protected UserTermsConsent() {
    }

    public UserTermsConsent(User user, String consentCode, String termsVersion, boolean accepted) {
        this.user = user;
        this.consentCode = consentCode;
        this.termsVersion = termsVersion;
        this.accepted = accepted;
        this.acceptedAt = accepted ? Instant.now() : null;
    }

    public Long getConsentId() {
        return consentId;
    }

    public User getUser() {
        return user;
    }

    public String getConsentCode() {
        return consentCode;
    }

    public String getTermsVersion() {
        return termsVersion;
    }

    public boolean isAccepted() {
        return accepted;
    }

    public Instant getAcceptedAt() {
        return acceptedAt;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }
}
