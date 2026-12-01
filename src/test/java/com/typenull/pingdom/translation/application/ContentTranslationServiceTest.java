package com.typenull.pingdom.translation.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyCollection;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.timeout;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.typenull.pingdom.translation.domain.TranslationContentType;
import com.typenull.pingdom.translation.domain.TranslationField;
import com.typenull.pingdom.translation.domain.TranslationItemStatus;
import com.typenull.pingdom.translation.domain.TranslationKey;
import com.typenull.pingdom.translation.domain.TranslationLanguage;
import com.typenull.pingdom.translation.domain.TranslationTarget;
import com.typenull.pingdom.translation.domain.exception.TranslationErrorCode;
import com.typenull.pingdom.translation.domain.exception.TranslationException;
import java.time.Duration;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class ContentTranslationServiceTest {

    private static final long USER_ID = 7L;
    private static final TranslationTarget POST_CONTENT =
            new TranslationTarget(TranslationContentType.POST, 1L, TranslationField.CONTENT);
    private static final TranslationTarget COMMENT_CONTENT =
            new TranslationTarget(TranslationContentType.COMMENT, 2L, TranslationField.CONTENT);
    private static final TranslationTarget PLACE_NAME =
            new TranslationTarget(TranslationContentType.PLACE, 3L, TranslationField.NAME);

    private final TranslationSourceResolver resolver = mock(TranslationSourceResolver.class);
    private final TranslationStore store = mock(TranslationStore.class);
    private final TranslationProvider provider = mock(TranslationProvider.class);
    private final Map<TranslationTarget, TranslationSource> sources = new HashMap<>();
    private ExecutorService executor;
    private ContentTranslationService service;

    @BeforeEach
    void setUp() {
        executor = Executors.newFixedThreadPool(4);
        TranslationProperties properties = new TranslationProperties(
                Duration.ofMillis(500), Duration.ofSeconds(30), Duration.ofMillis(10), 4, 10);
        service = new ContentTranslationService(resolver, store, provider, properties, executor);
        when(resolver.resolve(anyLong(), anyCollection())).thenReturn(sources);
        when(provider.isAvailable()).thenReturn(true);
        when(store.findCompleted(any())).thenReturn(Optional.empty());
    }

    @AfterEach
    void tearDown() {
        executor.shutdownNow();
    }

    @Test
    void translatesMissingItemOnceAndStoresResultForClaimOwner() {
        sources.put(POST_CONTENT, TranslationSource.of("루프탑 전망이 좋아요"));
        TranslationStore.Claim claim = new TranslationStore.Claim(10L, UUID.randomUUID());
        when(store.claim(any(), any())).thenReturn(Optional.of(claim));
        when(store.complete(claim, "Great rooftop view")).thenReturn(true);
        when(provider.translate("루프탑 전망이 좋아요", TranslationLanguage.EN)).thenReturn("Great rooftop view");

        List<TranslationResult> results = service.translate(USER_ID, "en", List.of(POST_CONTENT));

        assertThat(results).containsExactly(
                new TranslationResult(POST_CONTENT, TranslationItemStatus.TRANSLATED, "Great rooftop view"));
        verify(store).complete(claim, "Great rooftop view");
    }

    @Test
    void reusesStoredTranslationWithoutCallingProvider() {
        sources.put(POST_CONTENT, TranslationSource.of("루프탑 전망이 좋아요"));
        TranslationKey key = TranslationKey.of(POST_CONTENT, "루프탑 전망이 좋아요", TranslationLanguage.EN);
        when(store.findCompleted(key)).thenReturn(Optional.of("Great rooftop view"));

        List<TranslationResult> results = service.translate(USER_ID, "EN", List.of(POST_CONTENT));

        assertThat(results.getFirst().status()).isEqualTo(TranslationItemStatus.TRANSLATED);
        verify(provider, never()).translate(anyString(), any());
        verify(store, never()).claim(any(), any());
    }

    @Test
    void editedSourceUsesNewVersionKey() {
        TranslationKey original = TranslationKey.of(POST_CONTENT, "원래 글", TranslationLanguage.EN);
        TranslationKey edited = TranslationKey.of(POST_CONTENT, "수정한 글", TranslationLanguage.EN);

        assertThat(edited).isNotEqualTo(original);
        assertThat(edited.sourceHash()).hasSize(64).isNotEqualTo(original.sourceHash());
    }

    @Test
    void waitsForConcurrentClaimOwnerInsteadOfCallingProviderAgain() {
        sources.put(POST_CONTENT, TranslationSource.of("루프탑 전망이 좋아요"));
        when(store.claim(any(), any())).thenReturn(Optional.empty());
        when(store.findCompleted(any()))
                .thenReturn(Optional.empty())
                .thenReturn(Optional.empty())
                .thenReturn(Optional.of("Great rooftop view"));

        List<TranslationResult> results = service.translate(USER_ID, "en", List.of(POST_CONTENT));

        assertThat(results.getFirst())
                .isEqualTo(new TranslationResult(POST_CONTENT, TranslationItemStatus.TRANSLATED, "Great rooftop view"));
        verify(provider, never()).translate(anyString(), any());
    }

    @Test
    void returnsOriginalWithFailedStatusWhenConcurrentOwnerDoesNotFinishInTime() {
        sources.put(POST_CONTENT, TranslationSource.of("루프탑 전망이 좋아요"));
        when(store.claim(any(), any())).thenReturn(Optional.empty());

        List<TranslationResult> results = service.translate(USER_ID, "en", List.of(POST_CONTENT));

        assertThat(results.getFirst())
                .isEqualTo(new TranslationResult(POST_CONTENT, TranslationItemStatus.FAILED, "루프탑 전망이 좋아요"));
    }

    @Test
    void returnsFailedAtRequestDeadlineAndStoresSlowProviderResultInBackground() {
        sources.put(POST_CONTENT, TranslationSource.of("루프탑 전망이 좋아요"));
        TranslationStore.Claim claim = new TranslationStore.Claim(11L, UUID.randomUUID());
        when(store.claim(any(), any())).thenReturn(Optional.of(claim));
        when(store.complete(claim, "Great rooftop view")).thenReturn(true);
        when(provider.translate("루프탑 전망이 좋아요", TranslationLanguage.EN)).thenAnswer(invocation -> {
            Thread.sleep(800);
            return "Great rooftop view";
        });

        long startedAt = System.nanoTime();
        List<TranslationResult> results = service.translate(USER_ID, "en", List.of(POST_CONTENT));

        assertThat(Duration.ofNanos(System.nanoTime() - startedAt)).isLessThan(Duration.ofMillis(800));
        assertThat(results.getFirst())
                .isEqualTo(new TranslationResult(POST_CONTENT, TranslationItemStatus.FAILED, "루프탑 전망이 좋아요"));
        verify(store, timeout(2000)).complete(claim, "Great rooftop view");
    }

    @Test
    void keepsSuccessfulItemsWhenOneProviderCallFails() {
        sources.put(POST_CONTENT, TranslationSource.of("게시글 본문"));
        sources.put(COMMENT_CONTENT, TranslationSource.of("댓글 본문"));
        TranslationStore.Claim postClaim = new TranslationStore.Claim(1L, UUID.randomUUID());
        TranslationStore.Claim commentClaim = new TranslationStore.Claim(2L, UUID.randomUUID());
        when(store.claim(eq(TranslationKey.of(POST_CONTENT, "게시글 본문", TranslationLanguage.EN)), any()))
                .thenReturn(Optional.of(postClaim));
        when(store.claim(eq(TranslationKey.of(COMMENT_CONTENT, "댓글 본문", TranslationLanguage.EN)), any()))
                .thenReturn(Optional.of(commentClaim));
        when(provider.translate("게시글 본문", TranslationLanguage.EN)).thenReturn("Post body");
        when(provider.translate("댓글 본문", TranslationLanguage.EN)).thenThrow(new IllegalStateException("quota"));

        List<TranslationResult> results = service.translate(USER_ID, "en", List.of(POST_CONTENT, COMMENT_CONTENT));

        assertThat(results).containsExactly(
                new TranslationResult(POST_CONTENT, TranslationItemStatus.TRANSLATED, "Post body"),
                new TranslationResult(COMMENT_CONTENT, TranslationItemStatus.FAILED, "댓글 본문"));
        verify(store).release(commentClaim);
        verify(store, never()).release(postClaim);
    }

    @Test
    void returnsOriginalWithoutProviderWhenSourceIsAlreadyTargetLanguage() {
        sources.put(POST_CONTENT, TranslationSource.of("이미 한국어 문장입니다"));

        List<TranslationResult> results = service.translate(USER_ID, "ko", List.of(POST_CONTENT));

        assertThat(results.getFirst())
                .isEqualTo(new TranslationResult(POST_CONTENT, TranslationItemStatus.ORIGINAL, "이미 한국어 문장입니다"));
        verify(provider, never()).translate(anyString(), any());
    }

    @Test
    void treatsProviderEchoAsOriginal() {
        sources.put(POST_CONTENT, TranslationSource.of("Hello there"));
        TranslationStore.Claim claim = new TranslationStore.Claim(1L, UUID.randomUUID());
        when(store.claim(any(), any())).thenReturn(Optional.of(claim));
        when(store.complete(any(), any())).thenReturn(true);
        when(provider.translate("Hello there", TranslationLanguage.EN)).thenReturn("Hello there");

        List<TranslationResult> results = service.translate(USER_ID, "en", List.of(POST_CONTENT));

        assertThat(results.getFirst().status()).isEqualTo(TranslationItemStatus.ORIGINAL);
    }

    @Test
    void prefersExistingEnglishPlaceNameOverProvider() {
        sources.put(PLACE_NAME, new TranslationSource("경복궁", "Gyeongbokgung Palace"));

        List<TranslationResult> results = service.translate(USER_ID, "en", List.of(PLACE_NAME));

        assertThat(results.getFirst())
                .isEqualTo(new TranslationResult(PLACE_NAME, TranslationItemStatus.LOCALIZED, "Gyeongbokgung Palace"));
        verify(provider, never()).translate(anyString(), any());
    }

    @Test
    void reportsNotFoundForMissingOrUnviewableContent() {
        List<TranslationResult> results = service.translate(USER_ID, "en", List.of(COMMENT_CONTENT));

        assertThat(results.getFirst())
                .isEqualTo(new TranslationResult(COMMENT_CONTENT, TranslationItemStatus.NOT_FOUND, null));
    }

    @Test
    void returnsFailedWithOriginalWhenProviderIsNotConfigured() {
        sources.put(POST_CONTENT, TranslationSource.of("게시글 본문"));
        when(provider.isAvailable()).thenReturn(false);

        List<TranslationResult> results = service.translate(USER_ID, "en", List.of(POST_CONTENT));

        assertThat(results.getFirst())
                .isEqualTo(new TranslationResult(POST_CONTENT, TranslationItemStatus.FAILED, "게시글 본문"));
        verify(store, never()).claim(any(), any());
    }

    @Test
    void translatesDuplicateItemsOnceAndKeepsRequestOrder() {
        sources.put(POST_CONTENT, TranslationSource.of("게시글 본문"));
        TranslationStore.Claim claim = new TranslationStore.Claim(1L, UUID.randomUUID());
        when(store.claim(any(), any())).thenReturn(Optional.of(claim));
        when(store.complete(any(), any())).thenReturn(true);
        when(provider.translate("게시글 본문", TranslationLanguage.JA)).thenReturn("投稿本文");

        List<TranslationResult> results = service.translate(
                USER_ID, "ja", List.of(POST_CONTENT, COMMENT_CONTENT, POST_CONTENT));

        assertThat(results).extracting(TranslationResult::target)
                .containsExactly(POST_CONTENT, COMMENT_CONTENT, POST_CONTENT);
        assertThat(results).extracting(TranslationResult::status).containsExactly(
                TranslationItemStatus.TRANSLATED, TranslationItemStatus.NOT_FOUND, TranslationItemStatus.TRANSLATED);
        verify(provider, times(1)).translate("게시글 본문", TranslationLanguage.JA);
    }

    @Test
    void rejectsUnsupportedLanguage() {
        assertThatThrownBy(() -> service.translate(USER_ID, "xx", List.of(POST_CONTENT)))
                .isInstanceOf(TranslationException.class)
                .extracting("errorCode")
                .isEqualTo(TranslationErrorCode.UNSUPPORTED_TRANSLATION_LANGUAGE);
    }

    @Test
    void rejectsFieldThatContentTypeDoesNotHave() {
        TranslationTarget commentTitle = new TranslationTarget(TranslationContentType.COMMENT, 2L, TranslationField.TITLE);

        assertThatThrownBy(() -> service.translate(USER_ID, "en", List.of(commentTitle)))
                .isInstanceOf(TranslationException.class)
                .extracting("errorCode")
                .isEqualTo(TranslationErrorCode.INVALID_TRANSLATION_FIELD);
    }

    @Test
    void rejectsAddressTranslationThatChangesLotOrBuildingNumbers() {
        TranslationTarget address = new TranslationTarget(TranslationContentType.PLACE, 17L, TranslationField.ROAD_ADDRESS);
        sources.put(address, TranslationSource.of("서울 성동구 연무장길 12-3"));
        TranslationStore.Claim claim = new TranslationStore.Claim(11L, UUID.randomUUID());
        when(store.claim(any(), any())).thenReturn(Optional.of(claim));
        when(provider.translate("서울 성동구 연무장길 12-3", TranslationLanguage.EN))
                .thenReturn("Yeonmujang-gil 12, Seongdong-gu, Seoul");

        List<TranslationResult> results = service.translate(USER_ID, "en", List.of(address));

        assertThat(results).containsExactly(
                new TranslationResult(address, TranslationItemStatus.FAILED, "서울 성동구 연무장길 12-3"));
        verify(store).release(claim);
        verify(store, never()).complete(any(), anyString());
    }

    @Test
    void storesAddressTranslationThatKeepsNumbers() {
        TranslationTarget address = new TranslationTarget(TranslationContentType.PLACE, 17L, TranslationField.ADDRESS);
        sources.put(address, TranslationSource.of("서울 성동구 성수동2가 273-13"));
        TranslationStore.Claim claim = new TranslationStore.Claim(12L, UUID.randomUUID());
        when(store.claim(any(), any())).thenReturn(Optional.of(claim));
        when(store.complete(claim, "273-13 Seongsu-dong 2-ga, Seongdong-gu, Seoul")).thenReturn(true);
        when(provider.translate("서울 성동구 성수동2가 273-13", TranslationLanguage.EN))
                .thenReturn("273-13 Seongsu-dong 2-ga, Seongdong-gu, Seoul");

        List<TranslationResult> results = service.translate(USER_ID, "en", List.of(address));

        assertThat(results).containsExactly(new TranslationResult(
                address, TranslationItemStatus.TRANSLATED, "273-13 Seongsu-dong 2-ga, Seongdong-gu, Seoul"));
    }

    @Test
    void rejectsFieldNotSupportedByPlaceReview() {
        TranslationTarget reviewTitle = new TranslationTarget(TranslationContentType.PLACE_REVIEW, 3L, TranslationField.TITLE);

        assertThatThrownBy(() -> service.translate(USER_ID, "en", List.of(reviewTitle)))
                .isInstanceOf(TranslationException.class);
    }
}
