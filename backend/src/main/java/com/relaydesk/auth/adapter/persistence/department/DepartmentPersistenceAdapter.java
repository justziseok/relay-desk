package com.relaydesk.auth.adapter.persistence.department;

import com.relaydesk.auth.domain.department.Department;
import com.relaydesk.auth.domain.department.DepartmentRepository;
import java.util.Optional;
import org.springframework.stereotype.Repository;

@Repository
public class DepartmentPersistenceAdapter implements DepartmentRepository {
    private final DepartmentJpaRepository jpa;

    public DepartmentPersistenceAdapter(DepartmentJpaRepository jpa) {
        this.jpa = jpa;
    }

    @Override
    public Department save(Department department) {
        return jpa.save(department);
    }

    @Override
    public Optional<Department> findById(long id) {
        return jpa.findById(id);
    }
}
