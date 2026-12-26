package com.personalfinance.service;

import com.personalfinance.enums.CategoryType;
import com.personalfinance.exception.BusinessConflictException;
import com.personalfinance.exception.InvalidFieldException;
import com.personalfinance.exception.ResourceNotFoundException;
import com.personalfinance.model.Category;
import com.personalfinance.pojo.request.CreateCategoryRequest;
import com.personalfinance.pojo.request.EditCategoryRequest;
import com.personalfinance.pojo.response.CategoryResponse;
import com.personalfinance.pojo.response.CategoryResponse.CategoryPage;
import com.personalfinance.repository.CategoryRepository;
import com.personalfinance.repository.UserPreferencesRepository;
import com.personalfinance.security.AuthenticatedUser;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Objects;

@Service
@Transactional
public class CategoryService {
    private final CategoryRepository categories;
    private final UserPreferencesRepository preferences;
    private final AuthenticatedUser owner;

    public CategoryService(CategoryRepository categories, UserPreferencesRepository preferences, AuthenticatedUser owner) {
        this.categories = categories;
        this.preferences = preferences;
        this.owner = owner;
    }

    @Transactional(readOnly = true)
    public CategoryPage list(CategoryType type, boolean archived, Long parentId, boolean rootOnly, Pageable page) {
        long userId = owner.id();
        if (parentId != null) {
            var root = owned(userId, parentId);
            if (root.getParent() != null || (type != null && type != root.getType())) {
                throw new InvalidFieldException("parentId");
            }
        }
        var result = categories.list(userId, type, archived, parentId, rootOnly, page);
        var items = result.stream().map(entry -> CategoryResponse.from(entry.getCategory(), entry.getHasChildren())).toList();
        return new CategoryPage(items, page.getPageNumber(), page.getPageSize(), result.getTotalElements());
    }

    // Serialize hierarchy decisions per owner, including when the prospective child does not exist yet.
    private long lockHierarchy() {
        long userId = owner.id();
        preferences.findByUserId(userId).orElseThrow(ResourceNotFoundException::new);
        return userId;
    }

    private Category owned(long userId, long id) {
        return categories.findByUserIdAndId(userId, id).orElseThrow(ResourceNotFoundException::new);
    }

    private Category current(long userId, long id, long version) {
        var category = categories.findLockedByUserIdAndId(userId, id).orElseThrow(ResourceNotFoundException::new);
        if (category.getVersion() != version) throw new BusinessConflictException();
        return category;
    }

    private Category parent(long userId, CategoryType type, Long parentId) {
        if (parentId == null) return null;
        var parent = owned(userId, parentId);
        if (parent.isArchived() || parent.getType() != type || parent.getParent() != null) {
            throw new BusinessConflictException();
        }
        return parent;
    }

    public CategoryResponse create(CreateCategoryRequest request) {
        long userId = lockHierarchy();
        var parent = parent(userId, request.type(), request.parentId());
        return save(new Category(userId, request.name().strip(), request.type(), parent, request.icon(), request.color()));
    }

    public CategoryResponse edit(long id, EditCategoryRequest request) {
        long userId = lockHierarchy();
        var category = current(userId, id, request.version());
        var parent = category.getParent();
        if (!Objects.equals(request.parentId(), parent == null ? null : parent.getId())) {
            if (request.parentId() != null && (id == request.parentId() || categories.existsByUserIdAndParentId(userId, id))) {
                throw new BusinessConflictException();
            }
            parent = parent(userId, category.getType(), request.parentId());
        }
        category.edit(request.name().strip(), parent, request.icon(), request.color());
        return save(category);
    }

    public CategoryResponse archive(long id, long version, boolean archived) {
        long userId = lockHierarchy();
        var category = current(userId, id, version);
        if (category.isArchived() == archived
                || archived && categories.existsByUserIdAndParentIdAndArchivedFalse(userId, id)
                || !archived && category.getParent() != null && category.getParent().isArchived()) {
            throw new BusinessConflictException();
        }
        category.setArchived(archived);
        return save(category);
    }

    private CategoryResponse save(Category category) {
        try {
            categories.save(category);
            categories.flush();
        } catch (DataIntegrityViolationException failure) {
            if (failure.getMostSpecificCause() instanceof java.sql.SQLException sql && "23505".equals(sql.getSQLState())) {
                throw new BusinessConflictException();
            }
            throw failure;
        }
        return CategoryResponse.from(category, categories.existsByUserIdAndParentId(category.getUserId(), category.getId()));
    }
}
