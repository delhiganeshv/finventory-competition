package com.personalfinance.pojo.response;

import com.personalfinance.enums.CategoryType;
import com.personalfinance.model.Category;

import java.util.List;

public record CategoryResponse(long id, String name, CategoryType type, Long parentId, String parentName,
                               String icon, String color, boolean archived, long version, boolean hasChildren) {
    public static CategoryResponse from(Category category, boolean hasChildren) {
        var parent = category.getParent();
        return new CategoryResponse(category.getId(), category.getName(), category.getType(),
                parent == null ? null : parent.getId(), parent == null ? null : parent.getName(),
                category.getIcon(), category.getColor(), category.isArchived(), category.getVersion(), hasChildren);
    }

    public record CategoryPage(List<CategoryResponse> items, int page, int size, long totalElements) {}
}
