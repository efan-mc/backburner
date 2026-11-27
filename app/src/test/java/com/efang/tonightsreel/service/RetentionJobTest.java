package com.efang.tonightsreel.service;

import com.efang.tonightsreel.TestcontainersConfig;
import com.efang.tonightsreel.core.MemberFilm;
import com.efang.tonightsreel.repository.MemberRepository;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

@SpringBootTest
@Import(TestcontainersConfig.class)
@Transactional
class RetentionJobTest {

    @Autowired
    RetentionJob retention;

    @Autowired
    MemberRepository members;

    @Autowired
    JdbcClient db;

    // 30 days is the line: 31 idle goes with its films, 29 stays
    @Test
    void membersIdleOverThirtyDaysAreDeletedWithTheirFilms() {
        UUID stale = member(31);
        UUID recent = member(29);

        assertEquals(1, retention.purge());

        assertFalse(members.exists(stale));
        assertTrue(members.exists(recent));
        assertEquals(0, db.sql("SELECT count(*) FROM member_films WHERE member_id = :m").param("m", stale)
                .query(Integer.class).single());
    }

    private UUID member(int idleDays) {
        UUID id = members.create(new byte[32]);
        members.replaceFilms(id, List.of(new MemberFilm("Heat", 1995, LocalDate.of(2024, 1, 1), null, false)));
        db.sql("UPDATE members SET last_seen_at = now() - make_interval(days => :d) WHERE id = :id")
                .param("d", idleDays).param("id", id).update();
        return id;
    }
}
