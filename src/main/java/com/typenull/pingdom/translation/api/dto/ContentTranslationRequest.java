package com.typenull.pingdom.translation.api.dto;

import com.typenull.pingdom.translation.domain.TranslationContentType;
import com.typenull.pingdom.translation.domain.TranslationField;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;
import java.util.List;

@Schema(description = "콘텐츠 일괄 번역 요청")
public record ContentTranslationRequest(
        @Schema(description = "번역 대상 언어 코드. 지원: ko, en, ja, zh-CN, zh-TW, th, vi, id, es, fr, de, ru (대소문자 무관)",
                example = "en", requiredMode = Schema.RequiredMode.REQUIRED)
        @NotBlank @Size(max = 10) String targetLanguage,
        @Schema(description = "피드 카드·바텀 시트에 함께 표시되는 번역 항목. 최대 30개, 응답은 같은 순서",
                requiredMode = Schema.RequiredMode.REQUIRED)
        @NotEmpty @Size(max = 30) List<@NotNull @Valid Item> items
) {

    @Schema(name = "ContentTranslationRequestItem", description = "번역 항목")
    public record Item(
            @Schema(description = "콘텐츠 종류", example = "POST", requiredMode = Schema.RequiredMode.REQUIRED)
            @NotNull TranslationContentType contentType,
            @Schema(description = "게시글·댓글·장소·장소 리뷰 ID", example = "101", requiredMode = Schema.RequiredMode.REQUIRED)
            @NotNull @Positive Long contentId,
            @Schema(description = "필드. POST: TITLE·CONTENT, COMMENT: CONTENT, PLACE: NAME·ADDRESS·ROAD_ADDRESS·JIBUN_ADDRESS·DESCRIPTION·TOURIST_SUMMARY, PLACE_REVIEW: CONTENT",
                    example = "CONTENT", requiredMode = Schema.RequiredMode.REQUIRED)
            @NotNull TranslationField field
    ) {
    }
}
