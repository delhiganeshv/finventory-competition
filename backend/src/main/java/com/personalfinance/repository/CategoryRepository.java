package com.personalfinance.repository;

import com.personalfinance.model.Category;
import org.springframework.data.repository.Repository;

import java.util.Optional;

public interface CategoryRepository extends Repository<Category, Long> {
    Category save(Category category);

    Optional<Category> findByUserIdAndId(Long userId, Long id);
}
