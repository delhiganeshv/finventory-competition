package com.personalfinance.repository;

import com.personalfinance.exception.ResourceNotFoundException;
import com.personalfinance.pojo.response.TagResponse;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

@Repository
public class TagRepository {
    private final JdbcClient jdbc;

    public TagRepository(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    public List<TagResponse> list(long userId) {
        return jdbc.sql("select id, name from tags where user_id = ? order by lower(name), id")
                .params(userId).query(TagResponse.class).list();
    }

    public TagResponse create(long userId, String name) {
        return jdbc.sql("insert into tags(user_id, name) values (?, ?) returning id, name")
                .params(userId, name).query(TagResponse.class).single();
    }

    public TagResponse rename(long userId, long id, String name) {
        return jdbc.sql("update tags set name = ? where user_id = ? and id = ? returning id, name")
                .params(name, userId, id).query(TagResponse.class).optional().orElseThrow(ResourceNotFoundException::new);
    }

    public void delete(long userId, long id) {
        if (jdbc.sql("delete from tags where user_id = ? and id = ?").params(userId, id).update() == 0) {
            throw new ResourceNotFoundException();
        }
    }

    public void replace(long userId, long eventId, List<Long> ids) {
        if (ids == null) return;
        jdbc.sql("delete from transaction_tags where user_id = ? and transaction_id = ?")
                .params(userId, eventId).update();
        if (ids.isEmpty()) return;
        int inserted = jdbc.sql("""
                insert into transaction_tags(user_id, transaction_id, tag_id)
                select user_id, :event, id from tags where user_id = :owner and id in (:ids) order by id for key share
                """).param("event", eventId).param("owner", userId).param("ids", ids).update();
        if (inserted != ids.size()) throw new ResourceNotFoundException();
    }

    public Map<Long, List<TagResponse>> forEvents(long userId, List<Long> ids) {
        var result = new HashMap<Long, List<TagResponse>>();
        if (ids.isEmpty()) return result;
        jdbc.sql("""
                select l.transaction_id, t.id, t.name from transaction_tags l
                join tags t on t.user_id = l.user_id and t.id = l.tag_id
                where l.user_id = :owner and l.transaction_id in (:ids) order by lower(t.name), t.id
                """).param("owner", userId).param("ids", ids).query(rs -> {
                    while (rs.next()) {
                        result.computeIfAbsent(rs.getLong(1), key -> new ArrayList<>())
                                .add(new TagResponse(rs.getLong(2), rs.getString(3)));
                    }
                    return result;
                });
        return result;
    }
}
