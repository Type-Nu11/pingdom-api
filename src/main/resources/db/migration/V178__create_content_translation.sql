-- #1937 게시글·댓글·장소 자유 입력 텍스트의 번역 결과를 원문 버전(SHA-256)·대상 언어별로 재사용합니다.
-- PENDING 행은 번역 공급자 호출 1회를 보장하는 claim이며, lease가 만료되면 다른 요청이 다시 claim합니다.
CREATE TABLE content_translation (
    content_translation_id BIGSERIAL PRIMARY KEY,
    content_type VARCHAR(20) NOT NULL,
    content_id BIGINT NOT NULL,
    field VARCHAR(30) NOT NULL,
    source_hash CHAR(64) NOT NULL,
    target_language VARCHAR(10) NOT NULL,
    status VARCHAR(20) NOT NULL,
    translated_text TEXT,
    claim_token UUID,
    lease_expires_at TIMESTAMPTZ,
    created_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    CONSTRAINT uq_content_translation_version
        UNIQUE (content_type, content_id, field, source_hash, target_language),
    CONSTRAINT ck_content_translation_status
        CHECK (status IN ('PENDING', 'COMPLETED')),
    CONSTRAINT ck_content_translation_state
        CHECK (
            (status = 'PENDING' AND claim_token IS NOT NULL AND lease_expires_at IS NOT NULL AND translated_text IS NULL)
            OR (status = 'COMPLETED' AND claim_token IS NULL AND lease_expires_at IS NULL AND translated_text IS NOT NULL)
        )
);
