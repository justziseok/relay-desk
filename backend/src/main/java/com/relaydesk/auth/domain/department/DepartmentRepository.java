package com.relaydesk.auth.domain.department;

import com.relaydesk.auth.domain.AuthError;
import com.relaydesk.common.error.BusinessException;
import java.util.Optional;

public interface DepartmentRepository {
    Department save(Department department);

    Optional<Department> findById(long id);

    default Department getById(long id) {
        return findById(id).orElseThrow(() -> new BusinessException(AuthError.DEPARTMENT_NOT_FOUND));
    }
}
