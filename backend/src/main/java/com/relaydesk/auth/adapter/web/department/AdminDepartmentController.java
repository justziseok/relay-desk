package com.relaydesk.auth.adapter.web.department;

import com.relaydesk.auth.adapter.web.department.dto.CreateDepartmentRequest;
import com.relaydesk.auth.adapter.web.department.dto.DepartmentResponse;
import com.relaydesk.auth.application.department.CreateDepartmentUseCase;
import com.relaydesk.auth.application.department.service.DepartmentQueryService;
import com.relaydesk.common.web.dto.ItemsResponse;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/admin/departments")
public class AdminDepartmentController {
    private final DepartmentQueryService queries;
    private final CreateDepartmentUseCase createDepartment;

    public AdminDepartmentController(DepartmentQueryService queries, CreateDepartmentUseCase createDepartment) {
        this.queries = queries;
        this.createDepartment = createDepartment;
    }

    @GetMapping
    public ItemsResponse<DepartmentResponse> list() {
        return ItemsResponse.from(queries.listForAdmin(), DepartmentResponse::from);
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public DepartmentResponse create(@RequestBody @Valid CreateDepartmentRequest request) {
        return DepartmentResponse.from(createDepartment.execute(request.toCommand()));
    }
}
