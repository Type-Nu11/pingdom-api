package com.typenull.pingdom.translation.api.dto;

import com.typenull.pingdom.translation.application.TranslationResult;
import com.typenull.pingdom.translation.domain.TranslationContentType;
import com.typenull.pingdom.translation.domain.TranslationField;
import com.typenull.pingdom.translation.domain.TranslationItemStatus;
import com.typenull.pingdom.translation.domain.TranslationLanguage;
import io.swagger.v3.oas.annotations.media.Schema;
import java.util.List;

@Schema(description = "콘텐츠 일괄 번역 응답")
public record ContentTranslationResponse(
        @Schema(description = "정규화된 대상 언어 코드", example = "en", requiredMode = Schema.RequiredMode.REQUIRED)
        String targetLanguage,
        @Schema(description = "요청 items와 같은 순서·개수의 항목별 결과", requiredMode = Schema.RequiredMode.REQUIRED)
        List<Item> items
) {

    public static ContentTranslationResponse of(TranslationLanguage language, List<TranslationResult> results) {
        return new ContentTranslationResponse(language.code(), results.stream()
                .map(result -> new Item(
                        result.target().contentType(),
                        result.target().contentId(),
                        result.target().field(),
                        result.status(),
                        result.text()))
                .toList());
    }

    @Schema(name = "ContentTranslationResponseItem", description = "항목별 번역 결과")
    public record Item(
            @Schema(example = "POST", requiredMode = Schema.RequiredMode.REQUIRED)
            TranslationContentType contentType,
            @Schema(example = "101", requiredMode = Schema.RequiredMode.REQUIRED)
            long contentId,
            @Schema(example = "CONTENT", requiredMode = Schema.RequiredMode.REQUIRED)
            TranslationField field,
            @Schema(description = """
                    TRANSLATED: 번역문, ORIGINAL: 원문과 대상 언어가 같거나 원문이 비어 원문 반환,
                    LOCALIZED: 기존 현지화 표기(장소 영문명), NOT_FOUND: 없거나 조회할 수 없는 콘텐츠,
                    FAILED: 번역 실패·시간 초과로 원문 반환(다시 요청 가능)""",
                    example = "TRANSLATED", requiredMode = Schema.RequiredMode.REQUIRED)
            TranslationItemStatus status,
            @Schema(description = "표시할 문자열. NOT_FOUND이거나 원문이 비어 있으면 null",
                    example = "The view from the rooftop was amazing.", nullable = true,
                    requiredMode = Schema.RequiredMode.REQUIRED)
            String text
    ) {
    }
}
