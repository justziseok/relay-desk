package com.relaydesk.auth.adapter.persistence.department;

import com.relaydesk.auth.domain.department.Department;
import org.springframework.data.jpa.repository.JpaRepository;

public interface DepartmentJpaRepository extends JpaRepository<Department, Long> {
}
