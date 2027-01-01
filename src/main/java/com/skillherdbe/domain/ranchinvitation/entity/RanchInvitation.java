package com.skillherdbe.domain.ranchinvitation.entity;

import com.skillherdbe.domain.member.entity.Member;
import com.skillherdbe.domain.ranch.entity.Ranch;
import com.skillherdbe.domain.ranch.entity.RanchRole;
import com.skillherdbe.global.entity.UtcLocalDateTimeConverter;
import jakarta.persistence.Column;
import jakarta.persistence.Convert;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.ForeignKey;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Index;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import java.time.Duration;
import java.time.LocalDateTime;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;
import org.hibernate.annotations.ColumnDefault;

@Getter
@Entity
@NoArgsConstructor(access = AccessLevel.PROTECTED)
@Table(name = "ranch_invitations",
        indexes = @Index(name = "idx_ranch_invitations_ranch_id", columnList = "ranch_id"))
public class RanchInvitation {

    private static final Duration VALIDITY = Duration.ofHours(24);

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "ranch_invitation_id")
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "ranch_id", nullable = false, foreignKey = @ForeignKey(name = "fk_ranch_invitations_ranch"))
    private Ranch ranch;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "invited_by_member_id", nullable = false,
            foreignKey = @ForeignKey(name = "fk_ranch_invitations_inviter"))
    private Member invitedBy;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "target_member_id", nullable = false,
            foreignKey = @ForeignKey(name = "fk_ranch_invitations_target"))
    private Member targetMember;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 16)
    private RanchRole role;

    @Convert(converter = UtcLocalDateTimeConverter.class)
    @Column(name = "created_at", nullable = false, updatable = false)
    private LocalDateTime createdAt;

    @Convert(converter = UtcLocalDateTimeConverter.class)
    @Column(name = "expires_at", nullable = false)
    private LocalDateTime expiresAt;

    @Column(name = "is_watched", nullable = false)
    @ColumnDefault("false")
    private boolean watched;

    @Convert(converter = UtcLocalDateTimeConverter.class)
    @Column(name = "watched_at")
    private LocalDateTime watchedAt;

    @Column(name = "is_accepted", nullable = false)
    @ColumnDefault("false")
    private boolean accepted;

    @Convert(converter = UtcLocalDateTimeConverter.class)
    @Column(name = "accepted_at")
    private LocalDateTime acceptedAt;

    @Column(name = "is_refused", nullable = false)
    @ColumnDefault("false")
    private boolean refused;

    @Convert(converter = UtcLocalDateTimeConverter.class)
    @Column(name = "refused_at")
    private LocalDateTime refusedAt;

    private RanchInvitation(
            Ranch ranch, Member invitedBy, Member targetMember, RanchRole role, LocalDateTime createdAt
    ) {
        this.ranch = ranch;
        this.invitedBy = invitedBy;
        this.targetMember = targetMember;
        this.role = role;
        this.createdAt = createdAt;
        this.expiresAt = createdAt.plus(VALIDITY);
    }

    public static RanchInvitation create(
            Ranch ranch, Member invitedBy, Member targetMember, RanchRole role, LocalDateTime createdAt
    ) {
        return new RanchInvitation(ranch, invitedBy, targetMember, role, createdAt);
    }

    /** 최초 읽음 시각을 기록한다. */
    public void markWatched(LocalDateTime now) {
        if (watched) {
            return;
        }
        watched = true;
        watchedAt = now;
    }

    /** 유효한 초대의 최초 수락 상태와 시각을 기록한다. */
    public void markAccepted(LocalDateTime now) {
        accepted = true;
        acceptedAt = now;
    }

    /** 유효한 초대의 최초 거절 상태와 시각을 기록한다. */
    public void markRefused(LocalDateTime now) {
        refused = true;
        refusedAt = now;
    }
}
