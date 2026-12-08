package com.relaydesk.auth.application.department;

import com.relaydesk.auth.application.department.dto.CreateDepartmentCommand;
import com.relaydesk.auth.application.department.dto.DepartmentView;
import com.relaydesk.auth.domain.AuthError;
import com.relaydesk.auth.domain.department.Department;
import com.relaydesk.auth.domain.department.DepartmentRepository;
import com.relaydesk.common.error.BusinessException;
import java.time.Clock;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class CreateDepartmentUseCase {
    private final DepartmentRepository departments;
    private final Clock clock;

    public CreateDepartmentUseCase(DepartmentRepository departments, Clock clock) {
        this.departments = departments;
        this.clock = clock;
    }

    @Transactional
    public DepartmentView execute(CreateDepartmentCommand command) {
        Department department = Department.create(command.name(), clock.instant());
        if (departments.existsByName(department.getName())) {
            throw new BusinessException(AuthError.DEPARTMENT_NAME_TAKEN);
        }
        try {
            departments.save(department);
        } catch (DataIntegrityViolationException e) {
            // 같은 이름으로 동시에 만들면 위 확인을 둘 다 통과하고 유니크 키에서 걸립니다
            throw new BusinessException(AuthError.DEPARTMENT_NAME_TAKEN);
        }
        return new DepartmentView(department.getId(), department.getName(), 0, department.getCreatedAt());
    }
}
