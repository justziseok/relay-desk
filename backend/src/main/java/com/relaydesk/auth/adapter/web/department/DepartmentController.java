package com.relaydesk.auth.adapter.web.department;

import com.relaydesk.auth.adapter.web.department.dto.DepartmentOptionResponse;
import com.relaydesk.auth.application.department.service.DepartmentQueryService;
import com.relaydesk.common.web.dto.ItemsResponse;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** 가입 화면의 부서 선택 목록입니다. 로그인 없이 부를 수 있습니다. */
@RestController
@RequestMapping("/api/v1/auth/departments")
public class DepartmentController {
    private final DepartmentQueryService queries;

    public DepartmentController(DepartmentQueryService queries) {
        this.queries = queries;
    }

    @GetMapping
    public ItemsResponse<DepartmentOptionResponse> list() {
        return ItemsResponse.from(queries.options(), DepartmentOptionResponse::from);
    }
}
