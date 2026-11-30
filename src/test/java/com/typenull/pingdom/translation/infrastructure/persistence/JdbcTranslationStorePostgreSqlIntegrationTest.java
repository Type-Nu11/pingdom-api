package com.typenull.pingdom.translation.infrastructure.persistence;

import static org.assertj.core.api.Assertions.assertThat;

import com.typenull.pingdom.translation.application.TranslationStore.Claim;
import com.typenull.pingdom.translation.domain.TranslationContentType;
import com.typenull.pingdom.translation.domain.TranslationField;
import com.typenull.pingdom.translation.domain.TranslationKey;
import com.typenull.pingdom.translation.domain.TranslationLanguage;
import com.typenull.pingdom.translation.domain.TranslationTarget;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

/** 실제 PostgreSQL의 ON CONFLICT claim으로 동시 요청 중 한 요청만 공급자를 호출하는 계약을 검증한다. */
@Tag("postgres-integration")
@Tag("postgres-smoke")
@Testcontainers
class JdbcTranslationStorePostgreSqlIntegrationTest {

    @Container
    static final PostgreSQLContainer<?> POSTGRES = new PostgreSQLContainer<>("postgres:16-alpine");

    private static final TranslationTarget TARGET =
            new TranslationTarget(TranslationContentType.POST, 1L, TranslationField.CONTENT);

    private JdbcTemplate jdbc;
    private JdbcTranslationStore store;

    @BeforeEach
    void setUp() throws IOException {
        DriverManagerDataSource dataSource = new DriverManagerDataSource(
                POSTGRES.getJdbcUrl(), POSTGRES.getUsername(), POSTGRES.getPassword());
        jdbc = new JdbcTemplate(dataSource);
        jdbc.execute("DROP TABLE IF EXISTS content_translation");
        jdbc.execute(Files.readString(Path.of(
                "src/main/resources/db/migration/V178__create_content_translation.sql")));
        store = new JdbcTranslationStore(new NamedParameterJdbcTemplate(dataSource));
    }

    @Test
    void onlyOneConcurrentRequestClaimsSameTranslation() throws Exception {
        TranslationKey key = TranslationKey.of(TARGET, "같은 원문", TranslationLanguage.EN);
        int requests = 12;
        ExecutorService executor = Executors.newFixedThreadPool(requests);
        CountDownLatch start = new CountDownLatch(1);
        List<Future<Optional<Claim>>> futures = new ArrayList<>();
        try {
            for (int index = 0; index < requests; index++) {
                Callable<Optional<Claim>> task = () -> {
                    start.await();
                    return store.claim(key, Duration.ofSeconds(30));
                };
                futures.add(executor.submit(task));
            }
            start.countDown();
            long claimed = 0;
            for (Future<Optional<Claim>> future : futures) {
                claimed += future.get().isPresent() ? 1 : 0;
            }
            assertThat(claimed).isEqualTo(1);
        } finally {
            executor.shutdownNow();
        }
    }

    @Test
    void completedTranslationIsReusedAndNotClaimedAgain() {
        TranslationKey key = TranslationKey.of(TARGET, "원문", TranslationLanguage.EN);
        Claim claim = store.claim(key, Duration.ofSeconds(30)).orElseThrow();

        assertThat(store.complete(claim, "source text")).isTrue();

        assertThat(store.findCompleted(key)).contains("source text");
        assertThat(store.claim(key, Duration.ofSeconds(30))).isEmpty();
    }

    @Test
    void releasedClaimAfterProviderFailureCanBeRetried() {
        TranslationKey key = TranslationKey.of(TARGET, "원문", TranslationLanguage.EN);
        Claim failed = store.claim(key, Duration.ofSeconds(30)).orElseThrow();

        store.release(failed);

        assertThat(store.claim(key, Duration.ofSeconds(30))).isPresent();
    }

    @Test
    void expiredClaimIsTakenOverAndStaleOwnerCannotComplete() throws InterruptedException {
        TranslationKey key = TranslationKey.of(TARGET, "원문", TranslationLanguage.EN);
        Claim stale = store.claim(key, Duration.ofMillis(50)).orElseThrow();
        Thread.sleep(150);

        Claim current = store.claim(key, Duration.ofSeconds(30)).orElseThrow();

        assertThat(current.id()).isEqualTo(stale.id());
        assertThat(store.complete(stale, "stale")).isFalse();
        assertThat(store.complete(current, "current")).isTrue();
        assertThat(store.findCompleted(key)).contains("current");
    }

    @Test
    void editedSourceAndOtherLanguageAreSeparateVersions() {
        TranslationKey original = TranslationKey.of(TARGET, "원래 글", TranslationLanguage.EN);
        store.complete(store.claim(original, Duration.ofSeconds(30)).orElseThrow(), "Original post");

        TranslationKey edited = TranslationKey.of(TARGET, "수정한 글", TranslationLanguage.EN);
        TranslationKey japanese = TranslationKey.of(TARGET, "원래 글", TranslationLanguage.JA);

        assertThat(store.findCompleted(edited)).isEmpty();
        assertThat(store.findCompleted(japanese)).isEmpty();
        assertThat(store.claim(edited, Duration.ofSeconds(30))).isPresent();
        assertThat(store.findCompleted(original)).contains("Original post");
    }
}
