package com.typenull.pingdom.translation.api;

import com.typenull.pingdom.identity.domain.exception.AuthErrorCode;
import com.typenull.pingdom.identity.domain.exception.AuthException;
import com.typenull.pingdom.shared.api.dto.ErrorResponse;
import com.typenull.pingdom.shared.api.dto.ValidationErrorResponse;
import com.typenull.pingdom.shared.config.swagger.ApiAudience;
import com.typenull.pingdom.shared.config.swagger.SwaggerTagCatalog;
import com.typenull.pingdom.shared.security.annotation.AuthenticatedOnly;
import com.typenull.pingdom.shared.security.annotation.CurrentUser;
import com.typenull.pingdom.shared.security.jwt.JwtAuthenticatedUser;
import com.typenull.pingdom.translation.api.dto.ContentTranslationRequest;
import com.typenull.pingdom.translation.api.dto.ContentTranslationResponse;
import com.typenull.pingdom.translation.application.ContentTranslationService;
import com.typenull.pingdom.translation.application.TranslationResult;
import com.typenull.pingdom.translation.domain.TranslationLanguage;
import com.typenull.pingdom.translation.domain.TranslationTarget;
import com.typenull.pingdom.translation.domain.exception.TranslationErrorCode;
import com.typenull.pingdom.translation.domain.exception.TranslationException;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/translations")
@RequiredArgsConstructor
@AuthenticatedOnly
@ApiAudience(ApiAudience.Group.APP)
@Tag(name = SwaggerTagCatalog.TRANSLATION)
@SecurityRequirement(name = "bearerAuth")
public class ContentTranslationController {

    private final ContentTranslationService contentTranslationService;

    @PostMapping
    @Operation(summary = "게시글·댓글·장소·장소 리뷰 텍스트 일괄 번역", description = """
            피드 카드·지도 바텀 시트·장소 상세에 표시되는 자유 입력 텍스트를 대상 언어로 번역합니다.
            요청자가 조회할 수 있는 원문만 번역하며, 같은 원문 버전·대상 언어의 번역은 저장해 재사용합니다.
            주소는 화면에 표시한 필드(ADDRESS·ROAD_ADDRESS·JIBUN_ADDRESS)를 요청하며, 번지·건물 번호가 바뀐 번역은 FAILED입니다.
            일부 항목이 실패해도 200으로 응답하고 항목별 status로 구분합니다. 버튼·고정 카테고리·상태·단위는 앱 i18n 범위입니다.""")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "항목별 번역 결과", useReturnTypeSchema = true),
            @ApiResponse(responseCode = "400", description = """
                    필드 검증 실패: VALIDATION_FAILED / JSON·enum 형식 오류: INVALID_REQUEST_BODY /
                    지원하지 않는 언어: UNSUPPORTED_TRANSLATION_LANGUAGE /
                    콘텐츠 종류와 맞지 않는 필드: INVALID_TRANSLATION_FIELD""",
                    content = @Content(schema = @Schema(oneOf = {ErrorResponse.class, ValidationErrorResponse.class}))),
            @ApiResponse(responseCode = "401", description = "인증 없음·유효하지 않은 토큰: INVALID_TOKEN / 만료 토큰: EXPIRED_TOKEN",
                    content = @Content(schema = @Schema(implementation = ErrorResponse.class)))
    })
    public ResponseEntity<ContentTranslationResponse> translate(
            @Valid @RequestBody ContentTranslationRequest request,
            @CurrentUser JwtAuthenticatedUser user
    ) {
        JwtAuthenticatedUser authenticatedUser = JwtAuthenticatedUser.require(
                user, () -> new AuthException(AuthErrorCode.INVALID_TOKEN));
        TranslationLanguage language = TranslationLanguage.fromCode(request.targetLanguage())
                .orElseThrow(() -> new TranslationException(TranslationErrorCode.UNSUPPORTED_TRANSLATION_LANGUAGE));
        List<TranslationTarget> targets = request.items().stream()
                .map(item -> new TranslationTarget(item.contentType(), item.contentId(), item.field()))
                .toList();
        List<TranslationResult> results = contentTranslationService.translate(
                authenticatedUser.userId(), language.code(), targets);
        return ResponseEntity.ok(ContentTranslationResponse.of(language, results));
    }
}
