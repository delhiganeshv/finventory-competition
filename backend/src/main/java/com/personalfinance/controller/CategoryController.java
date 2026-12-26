package com.personalfinance.controller;

import com.personalfinance.enums.CategoryType;
import com.personalfinance.exception.InvalidFieldException;
import com.personalfinance.pojo.request.CategoryVersion;
import com.personalfinance.pojo.request.CreateCategoryRequest;
import com.personalfinance.pojo.request.EditCategoryRequest;
import com.personalfinance.pojo.response.CategoryResponse;
import com.personalfinance.service.CategoryService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import org.springframework.data.domain.PageRequest;
import org.springframework.http.ResponseEntity;
import org.springframework.util.MultiValueMap;
import org.springframework.web.bind.annotation.*;

import java.net.URI;
import java.util.Set;

@RestController
@RequestMapping("/api/v1/categories")
@ApiResponse(responseCode = "400", description = "Invalid fields, pagination or filters")
@ApiResponse(responseCode = "401", description = "Sign-in required")
@ApiResponse(responseCode = "403", description = "Invalid or missing CSRF token")
@ApiResponse(responseCode = "404", description = "Category or parent unavailable to this owner")
@ApiResponse(responseCode = "409", description = "Duplicate name, stale version or incompatible hierarchy or state")
public class CategoryController {
    private final CategoryService service;

    public CategoryController(CategoryService service) {
        this.service = service;
    }

    @GetMapping
    @Operation(summary = "List by name then ID. rootOnly=true excludes parentId. Archived records are listed separately.")
    public CategoryResponse.CategoryPage list(
            @RequestParam(required = false) CategoryType type,
            @RequestParam(defaultValue = "false") @Pattern(regexp = "true|false") String archived,
            @RequestParam(required = false) @Positive Long parentId,
            @RequestParam(defaultValue = "false") @Pattern(regexp = "true|false") String rootOnly,
            @RequestParam(defaultValue = "0") @Min(0) @Max(Integer.MAX_VALUE / 100) int page,
            @RequestParam(defaultValue = "20") @Min(1) @Max(100) int size,
            @Parameter(hidden = true) @RequestParam MultiValueMap<String, String> params) {
        var allowed = Set.of("type", "archived", "parentId", "rootOnly", "page", "size");
        params.forEach((field, values) -> {
            if (!allowed.contains(field) || values.size() != 1 || values.getFirst().isBlank()) {
                throw new InvalidFieldException("query");
            }
        });
        if (parentId != null && Boolean.parseBoolean(rootOnly)) throw new InvalidFieldException("rootOnly");
        return service.list(type, Boolean.parseBoolean(archived), parentId, Boolean.parseBoolean(rootOnly),
                PageRequest.of(page, size));
    }

    @PostMapping
    @ApiResponse(responseCode = "201", description = "Category created")
    public ResponseEntity<CategoryResponse> create(@Valid @RequestBody CreateCategoryRequest request) {
        var created = service.create(request);
        return ResponseEntity.created(URI.create("/api/v1/categories/" + created.id())).body(created);
    }

    @PutMapping("/{id}")
    public CategoryResponse edit(@PathVariable long id, @Valid @RequestBody EditCategoryRequest request) {
        return service.edit(id, request);
    }

    @PostMapping("/{id}/archive")
    public CategoryResponse archive(@PathVariable long id, @Valid @RequestBody CategoryVersion request) {
        return service.archive(id, request.version(), true);
    }

    @PostMapping("/{id}/restore")
    public CategoryResponse restore(@PathVariable long id, @Valid @RequestBody CategoryVersion request) {
        return service.archive(id, request.version(), false);
    }
}
