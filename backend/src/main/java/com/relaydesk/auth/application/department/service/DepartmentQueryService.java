package com.relaydesk.auth.application.department.service;

import com.relaydesk.auth.application.department.dto.DepartmentOption;
import com.relaydesk.auth.application.department.dto.DepartmentView;
import com.relaydesk.auth.application.department.port.DepartmentReader;
import java.util.List;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@Transactional(readOnly = true)
public class DepartmentQueryService {
    private final DepartmentReader reader;

    public DepartmentQueryService(DepartmentReader reader) {
        this.reader = reader;
    }

    public List<DepartmentOption> options() {
        return reader.findOptions();
    }

    public List<DepartmentView> listForAdmin() {
        return reader.findWithMemberCount();
    }
}
