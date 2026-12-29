package com.skillherdbe.domain.ranchinvitation.entity;

import com.skillherdbe.domain.member.entity.Member;
import com.skillherdbe.domain.ranch.entity.Ranch;
import com.skillherdbe.domain.ranch.entity.RanchRole;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EntityListeners;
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
import jakarta.persistence.UniqueConstraint;
import java.time.Instant;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;
import org.springframework.data.annotation.CreatedDate;
import org.springframework.data.jpa.domain.support.AuditingEntityListener;

@Getter
@Entity
@NoArgsConstructor(access = AccessLevel.PROTECTED)
@EntityListeners(AuditingEntityListener.class)
@Table(name = "ranch_invitations",
        indexes = @Index(name = "idx_ranch_invitations_ranch_id", columnList = "ranch_id"),
        uniqueConstraints = @UniqueConstraint(name = "uk_ranch_invitations_token_hash", columnNames = "token_hash"))
public class RanchInvitation {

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

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "target_member_id", foreignKey = @ForeignKey(name = "fk_ranch_invitations_target"))
    private Member targetMember;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 16)
    private RanchRole role;

    @Column(name = "token_hash", nullable = false)
    private byte[] tokenHash;

    @CreatedDate
    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @Column(name = "expires_at", nullable = false)
    private Instant expiresAt;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "accepted_by_member_id", foreignKey = @ForeignKey(name = "fk_ranch_invitations_accepter"))
    private Member acceptedBy;

    @Column(name = "accepted_at")
    private Instant acceptedAt;
}
