package com.personalfinance.service;

import com.personalfinance.enums.CategoryType;
import com.personalfinance.exception.BusinessConflictException;
import com.personalfinance.exception.ResourceNotFoundException;
import com.personalfinance.model.Category;
import com.personalfinance.repository.CategoryRepository;
import com.personalfinance.security.AuthenticatedUser;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

@Service
public class CategoryWriteGuard {
    private final CategoryRepository categories;
    private final AuthenticatedUser owner;

    public CategoryWriteGuard(CategoryRepository categories, AuthenticatedUser owner) {
        this.categories = categories;
        this.owner = owner;
    }

    /** First category read after account locks in a posting transaction. Hold through commit. */
    @Transactional(propagation = Propagation.MANDATORY)
    public Category lockActive(long id, CategoryType type) {
        return lockActive(owner.id(), id, type);
    }

    @Transactional(propagation = Propagation.MANDATORY)
    public Category lockActive(long userId, long id, CategoryType type) {
        var category = categories.findLockedByUserIdAndId(userId, id).orElseThrow(ResourceNotFoundException::new);
        if (category.isArchived() || category.getType() != type) throw new BusinessConflictException();
        return category;
    }
}
