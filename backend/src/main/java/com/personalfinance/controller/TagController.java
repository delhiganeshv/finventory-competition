package com.personalfinance.controller;

import com.personalfinance.pojo.request.TagRequest;
import com.personalfinance.pojo.response.TagResponse;
import com.personalfinance.service.TagService;
import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.net.URI;
import java.util.List;

@RestController
@RequestMapping("/api/v1/tags")
public class TagController {
    private final TagService tags;

    public TagController(TagService tags) {
        this.tags = tags;
    }

    @GetMapping
    public List<TagResponse> list() {
        return tags.list();
    }

    @PostMapping
    public ResponseEntity<TagResponse> create(@Valid @RequestBody TagRequest request) {
        var tag = tags.create(request.normalized());
        return ResponseEntity.created(URI.create("/api/v1/tags/" + tag.id())).body(tag);
    }

    @PutMapping("/{id}")
    public TagResponse rename(@PathVariable long id, @Valid @RequestBody TagRequest request) {
        return tags.rename(id, request.normalized());
    }

    @DeleteMapping("/{id}")
    public ResponseEntity<Void> delete(@PathVariable long id) {
        tags.delete(id);
        return ResponseEntity.noContent().build();
    }
}
