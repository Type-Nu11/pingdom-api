package com.typenull.pingdom.translation.application;

import com.typenull.pingdom.translation.domain.AddressNumberGuard;
import com.typenull.pingdom.translation.domain.SourceLanguageDetector;
import com.typenull.pingdom.translation.domain.TranslationItemStatus;
import com.typenull.pingdom.translation.domain.TranslationKey;
import com.typenull.pingdom.translation.domain.TranslationLanguage;
import com.typenull.pingdom.translation.domain.TranslationTarget;
import com.typenull.pingdom.translation.domain.exception.TranslationErrorCode;
import com.typenull.pingdom.translation.domain.exception.TranslationException;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.Executor;
import java.util.concurrent.RejectedExecutionException;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.stereotype.Service;

/**
 * 피드·바텀 시트의 여러 자유 입력 텍스트를 한 번에 번역.
 *
 * <p>조회 가능 여부 → 현지화 표기 → 같은 언어 → 저장된 번역 순으로 공급자 호출 없이 처리하고, 남은 항목만
 * claim을 획득한 요청 하나가 공급자를 호출. 항목 단위 실패는 원문과 FAILED로 응답하고 나머지 결과는 유지.
 * 외부 호출 동안 DB 트랜잭션을 열어 두지 않도록 서비스에는 트랜잭션을 두지 않음.</p>
 */
@Slf4j
@Service
public class ContentTranslationService {

    private final TranslationSourceResolver sourceResolver;
    private final TranslationStore store;
    private final TranslationProvider provider;
    private final TranslationProperties properties;
    private final Executor executor;

    public ContentTranslationService(
            TranslationSourceResolver sourceResolver,
            TranslationStore store,
            TranslationProvider provider,
            TranslationProperties properties,
            @Qualifier("translationExecutor") Executor executor
    ) {
        this.sourceResolver = sourceResolver;
        this.store = store;
        this.provider = provider;
        this.properties = properties;
        this.executor = executor;
    }

    public List<TranslationResult> translate(long requesterId, String targetLanguageCode, List<TranslationTarget> targets) {
        TranslationLanguage language = TranslationLanguage.fromCode(targetLanguageCode)
                .orElseThrow(() -> new TranslationException(TranslationErrorCode.UNSUPPORTED_TRANSLATION_LANGUAGE));
        for (TranslationTarget target : targets) {
            if (!target.contentType().supports(target.field())) {
                throw new TranslationException(TranslationErrorCode.INVALID_TRANSLATION_FIELD);
            }
        }

        List<TranslationTarget> distinctTargets = new ArrayList<>(new LinkedHashSet<>(targets));
        Map<TranslationTarget, TranslationSource> sources = sourceResolver.resolve(requesterId, distinctTargets);
        long startedAt = System.nanoTime();
        long deadline = startedAt + properties.requestTimeout().toNanos();

        Map<TranslationTarget, TranslationResult> results = new LinkedHashMap<>();
        Map<TranslationTarget, CompletableFuture<TranslationResult>> pending = new LinkedHashMap<>();
        for (TranslationTarget target : distinctTargets) {
            TranslationSource source = sources.get(target);
            Optional<TranslationResult> immediate = resolveWithoutProvider(target, source, language);
            if (immediate.isPresent()) {
                results.put(target, immediate.get());
            } else {
                pending.put(target, submit(target, source.text(), language, deadline));
            }
        }
        int providerItems = pending.size();
        pending.forEach((target, future) -> results.put(target,
                await(target, sources.get(target).text(), language, future, startedAt, deadline, providerItems)));

        return targets.stream().map(results::get).toList();
    }

    private Optional<TranslationResult> resolveWithoutProvider(
            TranslationTarget target, TranslationSource source, TranslationLanguage language) {
        if (source == null) {
            return Optional.of(new TranslationResult(target, TranslationItemStatus.NOT_FOUND, null));
        }
        if (source.text() == null || source.text().isBlank()) {
            return Optional.of(new TranslationResult(target, TranslationItemStatus.ORIGINAL, source.text()));
        }
        if (language == TranslationLanguage.EN && source.englishText() != null && !source.englishText().isBlank()) {
            return Optional.of(new TranslationResult(target, TranslationItemStatus.LOCALIZED, source.englishText()));
        }
        if (SourceLanguageDetector.detect(source.text()).filter(language::equals).isPresent()) {
            return Optional.of(new TranslationResult(target, TranslationItemStatus.ORIGINAL, source.text()));
        }
        return store.findCompleted(TranslationKey.of(target, source.text(), language))
                .map(text -> translated(target, source.text(), text));
    }

    private CompletableFuture<TranslationResult> submit(
            TranslationTarget target, String sourceText, TranslationLanguage language, long deadline) {
        if (!provider.isAvailable()) {
            log.warn("Content translation failed contentType={} field={} targetLanguage={} reason=provider_unavailable",
                    target.contentType(), target.field(), language.code());
            return CompletableFuture.completedFuture(failed(target, sourceText));
        }
        try {
            return CompletableFuture.supplyAsync(
                    () -> translateOnce(target, sourceText, language, deadline), executor);
        } catch (RejectedExecutionException exception) {
            log.warn("Content translation rejected reason=queue_full contentType={} field={}",
                    target.contentType(), target.field());
            return CompletableFuture.completedFuture(failed(target, sourceText));
        }
    }

    /** claim을 얻은 경우에만 공급자를 호출하고, 다른 요청이 번역 중이면 저장 결과를 기다림. */
    private TranslationResult translateOnce(
            TranslationTarget target, String sourceText, TranslationLanguage language, long deadline) {
        TranslationKey key = TranslationKey.of(target, sourceText, language);
        while (true) {
            Optional<String> completed = store.findCompleted(key);
            if (completed.isPresent()) {
                return translated(target, sourceText, completed.get());
            }
            Optional<TranslationStore.Claim> claim = store.claim(key, properties.claimLease());
            if (claim.isPresent()) {
                return callProvider(target, sourceText, language, claim.get());
            }
            long remaining = deadline - System.nanoTime();
            if (remaining <= 0) {
                log.warn("Content translation failed contentType={} field={} targetLanguage={} reason=claim_wait_timeout",
                        target.contentType(), target.field(), language.code());
                return failed(target, sourceText);
            }
            try {
                TimeUnit.NANOSECONDS.sleep(Math.min(remaining, properties.pollInterval().toNanos()));
            } catch (InterruptedException exception) {
                Thread.currentThread().interrupt();
                log.warn("Content translation failed contentType={} field={} targetLanguage={} reason=interrupted",
                        target.contentType(), target.field(), language.code());
                return failed(target, sourceText);
            }
        }
    }

    private TranslationResult callProvider(
            TranslationTarget target, String sourceText, TranslationLanguage language, TranslationStore.Claim claim) {
        String translatedText;
        try {
            translatedText = provider.translate(sourceText, language);
        } catch (RuntimeException exception) {
            store.release(claim);
            log.warn("Content translation failed contentType={} field={} targetLanguage={} exceptionType={}",
                    target.contentType(), target.field(), language.code(), exception.getClass().getSimpleName());
            return failed(target, sourceText);
        }
        if (translatedText == null || translatedText.isBlank()) {
            store.release(claim);
            log.warn("Content translation failed contentType={} field={} targetLanguage={} reason=empty_result",
                    target.contentType(), target.field(), language.code());
            return failed(target, sourceText);
        }
        if (target.field().isAddress() && !AddressNumberGuard.preserves(sourceText, translatedText)) {
            // 번지·건물 번호가 바뀐 주소는 길 찾기를 틀리게 하므로 저장하지 않고 원문을 보여 준다.
            store.release(claim);
            log.warn("Content translation failed contentType={} field={} targetLanguage={} reason=address_number_mismatch",
                    target.contentType(), target.field(), language.code());
            return failed(target, sourceText);
        }
        if (!store.complete(claim, translatedText)) {
            // lease가 만료돼 다른 요청이 claim을 가져간 경우에도 이미 받은 결과는 응답에 사용한다.
            log.info("Content translation claim lost contentType={} field={}", target.contentType(), target.field());
        }
        return translated(target, sourceText, translatedText);
    }

    private TranslationResult await(
            TranslationTarget target,
            String sourceText,
            TranslationLanguage language,
            CompletableFuture<TranslationResult> future,
            long startedAt,
            long deadline,
            int providerItems
    ) {
        try {
            long remaining = Math.max(0, deadline - System.nanoTime());
            return future.get(remaining, TimeUnit.NANOSECONDS);
        } catch (TimeoutException exception) {
            // 공급자 호출은 백그라운드에서 끝까지 진행해 결과를 저장하고, 다음 조회가 저장 결과를 재사용한다.
            // 공급자 오류와 구분하도록 요청 대기 시간과 공급자 대상 항목 수를 남긴다.
            log.warn("Content translation failed contentType={} field={} targetLanguage={} reason=request_timeout "
                            + "elapsedMs={} providerItems={}",
                    target.contentType(), target.field(), language.code(),
                    TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - startedAt), providerItems);
            return failed(target, sourceText);
        } catch (InterruptedException exception) {
            Thread.currentThread().interrupt();
            log.warn("Content translation failed contentType={} field={} targetLanguage={} reason=interrupted",
                    target.contentType(), target.field(), language.code());
            return failed(target, sourceText);
        } catch (ExecutionException exception) {
            log.warn("Content translation failed contentType={} field={} targetLanguage={} exceptionType={}",
                    target.contentType(), target.field(), language.code(),
                    exception.getCause().getClass().getSimpleName());
            return failed(target, sourceText);
        }
    }

    private TranslationResult translated(TranslationTarget target, String sourceText, String translatedText) {
        // 공급자가 원문을 그대로 돌려주면 원문 언어가 대상 언어와 같다고 본다.
        TranslationItemStatus status = translatedText.strip().equals(sourceText.strip())
                ? TranslationItemStatus.ORIGINAL : TranslationItemStatus.TRANSLATED;
        return new TranslationResult(target, status, status == TranslationItemStatus.ORIGINAL ? sourceText : translatedText);
    }

    private TranslationResult failed(TranslationTarget target, String sourceText) {
        return new TranslationResult(target, TranslationItemStatus.FAILED, sourceText);
    }
}
