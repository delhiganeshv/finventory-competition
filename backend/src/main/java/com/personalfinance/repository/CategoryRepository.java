package com.personalfinance.repository;

import com.personalfinance.enums.CategoryType;
import com.personalfinance.model.Category;
import jakarta.persistence.LockModeType;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.Repository;

import java.util.Optional;

public interface CategoryRepository extends Repository<Category, Long> {
    Category save(Category category);
    void flush();

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    Optional<Category> findLockedByUserIdAndId(Long userId, Long id);

    boolean existsByUserIdAndParentId(long userId, long parentId);
    boolean existsByUserIdAndParentIdAndArchivedFalse(long userId, long parentId);

    interface Entry {
        Category getCategory();
        boolean getHasChildren();
    }

    String FILTERS = """
            where c.userId = :userId and c.archived = :archived
              and (:type is null or c.type = :type)
              and (:parentId is null or c.parent.id = :parentId)
              and (:rootOnly = false or c.parent is null)
            """;

    @Query(value = """
            select c as category, exists (select child.id from Category child
                where child.userId = :userId and child.parent = c) as hasChildren
            from Category c left join fetch c.parent
            """ + FILTERS + " order by lower(c.name), c.id",
            countQuery = "select count(c) from Category c " + FILTERS)
    Page<Entry> list(long userId, CategoryType type, boolean archived, Long parentId, boolean rootOnly, Pageable page);

    Optional<Category> findByUserIdAndId(Long userId, Long id);
}
