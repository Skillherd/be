package com.skillherdbe.domain.ranch.entity;

import com.skillherdbe.domain.member.entity.Member;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.ForeignKey;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

@Getter
@Entity
@NoArgsConstructor(access = AccessLevel.PROTECTED)
@Table(name = "member_ranches", uniqueConstraints = @UniqueConstraint(
        name = "uk_member_ranches_ranch_id_member_id", columnNames = {"ranch_id", "member_id"}))
public class MemberRanch {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "member_ranch_id")
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "ranch_id", nullable = false, foreignKey = @ForeignKey(name = "fk_member_ranches_ranch"))
    private Ranch ranch;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "member_id", nullable = false, foreignKey = @ForeignKey(name = "fk_member_ranches_member"))
    private Member member;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 16)
    private RanchRole role;

    private MemberRanch(Ranch ranch, Member member, RanchRole role) {
        this.ranch = ranch;
        this.member = member;
        this.role = role;
    }

    public static MemberRanch createOwner(Ranch ranch, Member member) {
        return create(ranch, member, RanchRole.OWNER);
    }

    public static MemberRanch create(Ranch ranch, Member member, RanchRole role) {
        return new MemberRanch(ranch, member, role);
    }

    public void changeRole(RanchRole role) {
        this.role = role;
    }
}
