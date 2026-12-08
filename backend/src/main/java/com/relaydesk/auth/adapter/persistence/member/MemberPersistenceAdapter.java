package com.relaydesk.auth.adapter.persistence.member;

import com.relaydesk.auth.domain.member.Member;
import com.relaydesk.auth.domain.member.MemberRepository;
import java.util.Optional;
import org.springframework.stereotype.Repository;

@Repository
public class MemberPersistenceAdapter implements MemberRepository {
    private final MemberJpaRepository jpa;

    public MemberPersistenceAdapter(MemberJpaRepository jpa) {
        this.jpa = jpa;
    }

    @Override
    public Member save(Member member) {
        return jpa.save(member);
    }

    @Override
    public Optional<Member> findById(long id) {
        return jpa.findById(id);
    }

    @Override
    public Optional<Member> findByEmail(String email) {
        return jpa.findByEmail(email);
    }

    @Override
    public boolean existsByEmail(String email) {
        return jpa.existsByEmail(email);
    }
}
