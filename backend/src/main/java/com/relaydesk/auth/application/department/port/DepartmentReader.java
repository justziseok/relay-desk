package com.relaydesk.auth.application.department.port;

import com.relaydesk.auth.application.department.dto.DepartmentOption;
import com.relaydesk.auth.application.department.dto.DepartmentView;
import java.util.List;

public interface DepartmentReader {
    /** id 오름차순입니다. */
    List<DepartmentOption> findOptions();

    /** id 오름차순이고, 회원 수는 ACTIVE 회원만 셉니다. */
    List<DepartmentView> findWithMemberCount();
}
