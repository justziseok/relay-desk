package com.relaydesk.auth.adapter.persistence.department;

import com.relaydesk.auth.application.department.dto.DepartmentOption;
import com.relaydesk.auth.application.department.dto.DepartmentView;
import com.relaydesk.auth.domain.department.Department;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

public interface DepartmentJpaRepository extends JpaRepository<Department, Long> {
    boolean existsByName(String name);

    @Query("select new com.relaydesk.auth.application.department.dto.DepartmentOption(d.id, d.name) "
            + "from Department d order by d.id")
    List<DepartmentOption> findOptions();

    /** 회원이 없는 부서도 0으로 나오도록 left join이고, 조건은 where가 아니라 on에 둡니다. */
    @Query("select new com.relaydesk.auth.application.department.dto.DepartmentView("
            + "d.id, d.name, count(m.id), d.createdAt) "
            + "from Department d left join Member m "
            + "on m.departmentId = d.id and m.approval.status = com.relaydesk.auth.domain.member.MemberStatus.ACTIVE "
            + "group by d.id, d.name, d.createdAt order by d.id")
    List<DepartmentView> findWithMemberCount();
}
