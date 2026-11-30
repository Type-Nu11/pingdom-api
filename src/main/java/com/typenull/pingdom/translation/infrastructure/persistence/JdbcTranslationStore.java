package com.typenull.pingdom.translation.infrastructure.persistence;

import com.typenull.pingdom.translation.application.TranslationStore;
import com.typenull.pingdom.translation.domain.TranslationKey;
import java.time.Duration;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Repository;

/**
 * content_translation 테이블 기반 번역 결과 저장소.
 * 유일 키 충돌을 INSERT ... ON CONFLICT로 처리해 여러 서버 인스턴스에서도 같은 키의 claim은 하나만 성공.
 * 각 쿼리는 자동 커밋으로 즉시 반영되어 공급자 호출 동안 트랜잭션·락을 유지하지 않음.
 */
@Repository
@RequiredArgsConstructor
public class JdbcTranslationStore implements TranslationStore {

    private static final String KEY_CONDITION = """
            content_type = :contentType AND content_id = :contentId AND field = :field
            AND source_hash = :sourceHash AND target_language = :targetLanguage
            """;

    private static final String FIND_COMPLETED = """
            SELECT translated_text FROM content_translation
            WHERE status = 'COMPLETED' AND
            """ + KEY_CONDITION;

    // 결과가 없으면 새 claim을 만들고, lease가 만료된 PENDING만 가져온다. COMPLETED·유효 PENDING이면 행을 반환하지 않는다.
    private static final String CLAIM = """
            INSERT INTO content_translation (
                content_type, content_id, field, source_hash, target_language,
                status, claim_token, lease_expires_at, created_at, updated_at
            ) VALUES (
                :contentType, :contentId, :field, :sourceHash, :targetLanguage,
                'PENDING', :token, now() + make_interval(secs => :leaseSeconds), now(), now()
            )
            ON CONFLICT (content_type, content_id, field, source_hash, target_language) DO UPDATE
            SET claim_token = EXCLUDED.claim_token,
                lease_expires_at = EXCLUDED.lease_expires_at,
                updated_at = now()
            WHERE content_translation.status = 'PENDING'
              AND content_translation.lease_expires_at < now()
            RETURNING content_translation_id
            """;

    private static final String COMPLETE = """
            UPDATE content_translation
            SET status = 'COMPLETED', translated_text = :translatedText,
                claim_token = NULL, lease_expires_at = NULL, updated_at = now()
            WHERE content_translation_id = :id AND claim_token = :token AND status = 'PENDING'
            """;

    private static final String RELEASE = """
            DELETE FROM content_translation
            WHERE content_translation_id = :id AND claim_token = :token AND status = 'PENDING'
            """;

    private final NamedParameterJdbcTemplate jdbcTemplate;

    @Override
    public Optional<String> findCompleted(TranslationKey key) {
        List<String> texts = jdbcTemplate.queryForList(FIND_COMPLETED, keyParameters(key), String.class);
        return texts.stream().findFirst();
    }

    @Override
    public Optional<Claim> claim(TranslationKey key, Duration lease) {
        UUID token = UUID.randomUUID();
        MapSqlParameterSource parameters = keyParameters(key)
                .addValue("token", token)
                .addValue("leaseSeconds", lease.toMillis() / 1000.0);
        List<Long> ids = jdbcTemplate.queryForList(CLAIM, parameters, Long.class);
        return ids.stream().findFirst().map(id -> new Claim(id, token));
    }

    @Override
    public boolean complete(Claim claim, String translatedText) {
        return jdbcTemplate.update(COMPLETE, claimParameters(claim).addValue("translatedText", translatedText)) == 1;
    }

    @Override
    public void release(Claim claim) {
        jdbcTemplate.update(RELEASE, claimParameters(claim));
    }

    private MapSqlParameterSource keyParameters(TranslationKey key) {
        return new MapSqlParameterSource()
                .addValue("contentType", key.target().contentType().name())
                .addValue("contentId", key.target().contentId())
                .addValue("field", key.target().field().name())
                .addValue("sourceHash", key.sourceHash())
                .addValue("targetLanguage", key.targetLanguage().code());
    }

    private MapSqlParameterSource claimParameters(Claim claim) {
        return new MapSqlParameterSource()
                .addValue("id", claim.id())
                .addValue("token", claim.token());
    }
}
