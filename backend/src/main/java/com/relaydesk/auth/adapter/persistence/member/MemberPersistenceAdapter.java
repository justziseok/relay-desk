package com.relaydesk.auth.adapter.persistence.member;

import com.relaydesk.auth.application.dto.MemberView;
import com.relaydesk.auth.application.port.MemberReader;
import com.relaydesk.auth.domain.member.Member;
import com.relaydesk.auth.domain.member.MemberRepository;
import com.relaydesk.auth.domain.member.MemberStatus;
import com.relaydesk.common.pagination.KeysetPage;
import com.relaydesk.common.pagination.Slice;
import jakarta.persistence.criteria.Predicate;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Repository;

@Repository
public class MemberPersistenceAdapter implements MemberRepository, MemberReader {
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

    @Override
    public Optional<Member> findByIdForUpdate(long id) {
        return jpa.findLockedById(id);
    }

    /** 조건이 없는 컬럼은 쿼리에서 빼야 (department_id, status, id) 인덱스를 탈 수 있습니다. */
    @Override
    public Slice<MemberView> findForAdmin(Long departmentId, MemberStatus status, KeysetPage page) {
        Specification<Member> spec = (root, query, cb) -> {
            List<Predicate> conditions = new ArrayList<>();
            if (departmentId != null) {
                conditions.add(cb.equal(root.get("departmentId"), departmentId));
            }
            if (status != null) {
                conditions.add(cb.equal(root.get("approval").get("status"), status));
            }
            if (page.beforeId() != null) {
                conditions.add(cb.lessThan(root.get("id"), page.beforeId()));
            }
            return cb.and(conditions.toArray(Predicate[]::new));
        };
        List<Member> rows = jpa.findBy(spec, q -> q.sortBy(Sort.by(Sort.Direction.DESC, "id"))
                .limit(page.size() + 1) // 한 건 더 읽어 다음 페이지가 있는지 봅니다
                .all());
        return Slice.of(rows.stream().map(MemberView::from).toList(), page.size(), MemberView::id);
    }
}
