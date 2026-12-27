package com.personalfinance.service;

import com.personalfinance.exception.BusinessConflictException;
import com.personalfinance.pojo.response.TagResponse;
import com.personalfinance.repository.TagRepository;
import com.personalfinance.security.AuthenticatedUser;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.function.Supplier;

@Service
@Transactional
public class TagService {
    private final AuthenticatedUser owner;
    private final TagRepository tags;

    public TagService(AuthenticatedUser owner, TagRepository tags) {
        this.owner = owner;
        this.tags = tags;
    }

    @Transactional(readOnly = true)
    public List<TagResponse> list() {
        return tags.list(owner.id());
    }

    public TagResponse create(String name) {
        return unique(() -> tags.create(owner.id(), name));
    }

    public TagResponse rename(long id, String name) {
        return unique(() -> tags.rename(owner.id(), id, name));
    }

    public void delete(long id) {
        tags.delete(owner.id(), id);
    }

    private TagResponse unique(Supplier<TagResponse> write) {
        try {
            return write.get();
        } catch (DuplicateKeyException duplicate) {
            throw new BusinessConflictException();
        }
    }
}
