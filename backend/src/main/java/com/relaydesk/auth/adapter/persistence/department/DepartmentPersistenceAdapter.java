package com.relaydesk.auth.adapter.persistence.department;

import com.relaydesk.auth.application.department.dto.DepartmentOption;
import com.relaydesk.auth.application.department.dto.DepartmentView;
import com.relaydesk.auth.application.department.port.DepartmentReader;
import com.relaydesk.auth.domain.department.Department;
import com.relaydesk.auth.domain.department.DepartmentRepository;
import java.util.List;
import java.util.Optional;
import org.springframework.stereotype.Repository;

@Repository
public class DepartmentPersistenceAdapter implements DepartmentRepository, DepartmentReader {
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

    @Override
    public boolean existsByName(String name) {
        return jpa.existsByName(name);
    }

    @Override
    public List<DepartmentOption> findOptions() {
        return jpa.findOptions();
    }

    @Override
    public List<DepartmentView> findWithMemberCount() {
        return jpa.findWithMemberCount();
    }
}
